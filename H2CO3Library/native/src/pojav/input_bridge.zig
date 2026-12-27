//! V3 input bridge: double-buffered mutex queue, GLFW callback slots, key/mouse buffers,
//! cross-VM clipboard/grab JNI, CriticalNative probing and RegisterNatives tables.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const environ = @import("environ.zig");

const log = common.log;
const jni = common.jni;
const TAG: [*:0]const u8 = "pojavexec-Input";

pub const EVENT_TYPE_CHAR: c_int = 1000;
pub const EVENT_TYPE_CHAR_MODS: c_int = 1001;
pub const EVENT_TYPE_CURSOR_ENTER: c_int = 1002;
pub const EVENT_TYPE_CURSOR_POS: c_int = 1003;
pub const EVENT_TYPE_FRAMEBUFFER_SIZE: c_int = 1004;
pub const EVENT_TYPE_KEY: c_int = 1005;
pub const EVENT_TYPE_MOUSE_BUTTON: c_int = 1006;
pub const EVENT_TYPE_SCROLL: c_int = 1007;
pub const EVENT_TYPE_WINDOW_SIZE: c_int = 1008;

pub const InputEvent = extern struct {
    type: c_int = 0,
    i1: c_int = 0,
    i2: c_int = 0,
    i3: c_int = 0,
    i4: c_int = 0,
    d1: f64 = 0,
    d2: f64 = 0,
};

const CAP = environ.EVENT_WINDOW_SIZE;
const BATCH: usize = 128;

pub var input_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

var ring_bufs: [2][CAP]InputEvent = std.mem.zeroes([2][CAP]InputEvent);
var prod_idx: usize = 0;
var pump_idx: usize = 1;
var prod_start: usize = 0;
var prod_len: usize = 0;
var pump_start: usize = 0;
var pump_len: usize = 0;

var key_down_capacity: usize = 0;
var mouse_down_capacity: usize = 0;

var is_critical_native: bool = false;
var critical_probed: bool = false;

fn lockInput() void {
    _ = c.pthread_mutex_lock(&input_mutex);
}

fn unlockInput() void {
    _ = c.pthread_mutex_unlock(&input_mutex);
}

pub fn setKeyDownCapacity(cap: c.jlong) void {
    key_down_capacity = if (cap > 0) @intCast(cap) else 0;
}

pub fn setMouseDownCapacity(cap: c.jlong) void {
    mouse_down_capacity = if (cap > 0) @intCast(cap) else 0;
}

fn intToJbyte(v: c_int) c.jbyte {
    const u: u8 = @truncate(@as(u32, @bitCast(v)));
    return @bitCast(u);
}

fn jlongToPtr(comptime T: type, v: c.jlong) T {
    if (v == 0) return null;
    return @ptrFromInt(@as(usize, @truncate(@as(u64, @bitCast(v)))));
}

fn ptrToJlong(p: anytype) c.jlong {
    return @bitCast(@as(u64, @intFromPtr(p)));
}

fn showingWindowOpaque(p: *environ.PojavEnviron) ?*anyopaque {
    if (p.showingWindow == 0) return null;
    return @ptrFromInt(@as(usize, @bitCast(p.showingWindow)));
}

/// Push into the producer ring; caller MUST hold input_mutex. Drops oldest when full.
fn pushEventLocked(ev: InputEvent) void {
    const buf = &ring_bufs[prod_idx];
    if (prod_len == CAP) {
        prod_start = (prod_start + 1) % CAP;
        prod_len -= 1;
    }
    const tail = (prod_start + prod_len) % CAP;
    buf[tail] = ev;
    prod_len += 1;
}

pub fn setStackQueueImpl(use_queue: c.jboolean) void {
    lockInput();
    defer unlockInput();
    const p = environ.pojav_environ orelse return;
    p.isUseStackQueueCall = (use_queue != 0);
}

pub fn setInputReadyImpl(input_ready: c.jboolean) c.jboolean {
    lockInput();
    defer unlockInput();
    const p = environ.pojav_environ orelse return 0;
    p.isInputReady = (input_ready != 0);
    return @intFromBool(p.isUseStackQueueCall);
}

pub fn setShowingWindowImpl(window: c.jlong) void {
    lockInput();
    defer unlockInput();
    const p = environ.pojav_environ orelse return;
    p.showingWindow = @intCast(window);
}

fn setCallbackSlot(comptime field_name: []const u8, cb: c.jlong) c.jlong {
    lockInput();
    defer unlockInput();
    const p = environ.pojav_environ orelse return 0;
    const old = @field(p, field_name);
    const F = @TypeOf(old);
    @field(p, field_name) = jlongToPtr(F, cb);
    return if (old) |o| ptrToJlong(o) else 0;
}

pub fn setCharCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_Char", cb); }
pub fn setCharModsCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_CharMods", cb); }
pub fn setCursorEnterCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_CursorEnter", cb); }
pub fn setCursorPosCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_CursorPos", cb); }
pub fn setFramebufferSizeCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_FramebufferSize", cb); }
pub fn setKeyCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_Key", cb); }
pub fn setMouseButtonCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_MouseButton", cb); }
pub fn setScrollCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_Scroll", cb); }
pub fn setWindowSizeCallbackImpl(cb: c.jlong) c.jlong { return setCallbackSlot("GLFW_invoke_WindowSize", cb); }

pub fn sendCharCodepoint(codepoint: c.jint) c.jboolean {
    const p = environ.pojav_environ orelse return 0;
    var direct_cb: environ.GLFWInvokeChar = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const ready = p.isInputReady;
    const cb = p.GLFW_invoke_Char;
    const use_q = p.isUseStackQueueCall;
    if (ready and cb != null) {
        if (use_q) {
            pushEventLocked(.{ .type = EVENT_TYPE_CHAR, .i1 = codepoint });
        } else {
            direct_cb = cb;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();

    if (direct_cb) |f| f(direct_win, @bitCast(codepoint));
    return if (ready and cb != null) 1 else 0;
}

pub fn sendCharImpl(codepoint: c.jchar) c.jboolean {
    return sendCharCodepoint(@intCast(codepoint));
}

pub fn sendCharModsCodepoint(codepoint: c.jint, mods: c.jint) c.jboolean {
    const p = environ.pojav_environ orelse return 0;
    var direct_cb: environ.GLFWInvokeCharMods = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const ready = p.isInputReady;
    const cb = p.GLFW_invoke_CharMods;
    const use_q = p.isUseStackQueueCall;
    if (ready and cb != null) {
        if (use_q) {
            pushEventLocked(.{ .type = EVENT_TYPE_CHAR_MODS, .i1 = codepoint, .i2 = mods });
        } else {
            direct_cb = cb;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();

    if (direct_cb) |f| f(direct_win, @bitCast(codepoint), mods);
    return if (ready and cb != null) 1 else 0;
}

pub fn sendCharModsImpl(codepoint: c.jchar, mods: c.jint) c.jboolean {
    return sendCharModsCodepoint(@intCast(codepoint), mods);
}

pub fn sendCursorEnterImpl(entered: c.jint) void {
    const p = environ.pojav_environ orelse return;
    var direct_cb: environ.GLFWInvokeCursorEnter = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const use_q = p.isUseStackQueueCall;
    if (p.isInputReady and p.GLFW_invoke_CursorEnter != null) {
        if (use_q) {
            pushEventLocked(.{ .type = EVENT_TYPE_CURSOR_ENTER, .i1 = entered });
        } else {
            direct_cb = p.GLFW_invoke_CursorEnter;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();
    if (direct_cb) |f| f(direct_win, entered);
}

pub fn sendKeyImpl(key: c.jint, scancode: c.jint, action: c.jint, mods: c.jint) void {
    const p = environ.pojav_environ orelse return;
    var direct_cb: environ.GLFWInvokeKey = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const ready = p.isInputReady;
    // Key state buffer updates whenever input is ready and buffer exists, regardless of callback/queue mode.
    if (ready and p.keyDownBuffer != null) {
        const idx64: i64 = @as(i64, key) - 31;
        if (idx64 >= 0) {
            const idx: usize = @intCast(idx64);
            if (idx < key_down_capacity) p.keyDownBuffer[idx] = intToJbyte(action);
        }
    }
    if (ready and p.GLFW_invoke_Key != null) {
        if (p.isUseStackQueueCall) {
            pushEventLocked(.{ .type = EVENT_TYPE_KEY, .i1 = key, .i2 = scancode, .i3 = action, .i4 = mods });
        } else {
            direct_cb = p.GLFW_invoke_Key;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();
    if (direct_cb) |f| f(direct_win, key, scancode, action, mods);
}

pub fn sendMouseButtonImpl(button: c.jint, action: c.jint, mods: c.jint) void {
    const p = environ.pojav_environ orelse return;
    var direct_cb: environ.GLFWInvokeMouseButton = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const ready = p.isInputReady;
    if (ready and p.mouseDownBuffer != null and button >= 0) {
        const idx: usize = @intCast(button);
        if (idx < mouse_down_capacity) p.mouseDownBuffer[idx] = intToJbyte(action);
    }
    if (ready and p.GLFW_invoke_MouseButton != null) {
        if (p.isUseStackQueueCall) {
            pushEventLocked(.{ .type = EVENT_TYPE_MOUSE_BUTTON, .i1 = button, .i2 = action, .i3 = mods });
        } else {
            direct_cb = p.GLFW_invoke_MouseButton;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();
    if (direct_cb) |f| f(direct_win, button, action, mods);
}

pub fn sendCursorPosF64(x: f64, y: f64) void {
    const p = environ.pojav_environ orelse return;
    var direct_cursor: environ.GLFWInvokeCursorPos = null;
    var direct_enter: environ.GLFWInvokeCursorEnter = null;
    var direct_win: ?*anyopaque = null;
    var fire_enter = false;

    lockInput();
    p.cursorX = x;
    p.cursorY = y;

    const ready = p.isInputReady;
    const pos_cb = p.GLFW_invoke_CursorPos;
    const use_q = p.isUseStackQueueCall;
    if (ready and pos_cb != null) {
        if (!p.isCursorEntered) {
            if (p.GLFW_invoke_CursorEnter != null) {
                p.isCursorEntered = true;
                if (use_q) {
                    pushEventLocked(.{ .type = EVENT_TYPE_CURSOR_ENTER, .i1 = 1 });
                } else {
                    direct_enter = p.GLFW_invoke_CursorEnter;
                    fire_enter = true;
                }
            } else if (@atomicLoad(u8, &p.isGrabbing, .monotonic) != 0) {
                p.isCursorEntered = true;
            }
        }
        if (!use_q) {
            direct_cursor = pos_cb;
            direct_win = showingWindowOpaque(p);
        }
        // Queue mode coalesces cursor position via cursorX/cursorY + shouldUpdateMouse
        // (computed in startPumpingImpl) instead of flooding the ring with per-move events.
    }
    unlockInput();

    if (fire_enter) {
        if (direct_enter) |f| f(direct_win, 1);
    }
    if (direct_cursor) |f| f(direct_win, x, y);
}

pub fn sendCursorPosImpl(x: c.jfloat, y: c.jfloat) void {
    sendCursorPosF64(@floatCast(x), @floatCast(y));
}

pub fn sendScrollImpl(xoffset: c.jdouble, yoffset: c.jdouble) void {
    const p = environ.pojav_environ orelse return;
    var direct_cb: environ.GLFWInvokeScroll = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const use_q = p.isUseStackQueueCall;
    if (p.isInputReady and p.GLFW_invoke_Scroll != null) {
        if (use_q) {
            pushEventLocked(.{ .type = EVENT_TYPE_SCROLL, .d1 = xoffset, .d2 = yoffset });
        } else {
            direct_cb = p.GLFW_invoke_Scroll;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();
    if (direct_cb) |f| f(direct_win, xoffset, yoffset);
}

fn queueSizeEvents(p: *environ.PojavEnviron, width: c.jint, height: c.jint, send_fb: bool, send_win: bool) void {
    if (!p.isInputReady) return;
    const use_q = p.isUseStackQueueCall;
    if (send_fb and p.GLFW_invoke_FramebufferSize != null) {
        if (use_q) pushEventLocked(.{ .type = EVENT_TYPE_FRAMEBUFFER_SIZE, .i1 = width, .i2 = height });
    }
    if (send_win and p.GLFW_invoke_WindowSize != null) {
        if (use_q) pushEventLocked(.{ .type = EVENT_TYPE_WINDOW_SIZE, .i1 = width, .i2 = height });
    }
}

pub fn sendFramebufferSizeOnlyImpl(width: c.jint, height: c.jint) void {
    const p = environ.pojav_environ orelse return;
    var direct_cb: environ.GLFWInvokeFramebufferSize = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const use_q = p.isUseStackQueueCall;
    if (p.isInputReady and p.GLFW_invoke_FramebufferSize != null) {
        if (use_q) {
            pushEventLocked(.{ .type = EVENT_TYPE_FRAMEBUFFER_SIZE, .i1 = width, .i2 = height });
        } else {
            direct_cb = p.GLFW_invoke_FramebufferSize;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();
    if (direct_cb) |f| f(direct_win, width, height);
}

pub fn sendWindowSizeOnlyImpl(width: c.jint, height: c.jint) void {
    const p = environ.pojav_environ orelse return;
    var direct_cb: environ.GLFWInvokeWindowSize = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    const use_q = p.isUseStackQueueCall;
    if (p.isInputReady and p.GLFW_invoke_WindowSize != null) {
        if (use_q) {
            pushEventLocked(.{ .type = EVENT_TYPE_WINDOW_SIZE, .i1 = width, .i2 = height });
        } else {
            direct_cb = p.GLFW_invoke_WindowSize;
            direct_win = showingWindowOpaque(p);
        }
    }
    unlockInput();
    if (direct_cb) |f| f(direct_win, width, height);
}

pub fn sendScreenSizeImpl(width: c.jint, height: c.jint) void {
    const p = environ.pojav_environ orelse return;
    var fb_cb: environ.GLFWInvokeFramebufferSize = null;
    var win_cb: environ.GLFWInvokeWindowSize = null;
    var direct_win: ?*anyopaque = null;

    lockInput();
    @atomicStore(c_int, &p.savedWidth, width, .monotonic);
    @atomicStore(c_int, &p.savedHeight, height, .monotonic);

    const use_q = p.isUseStackQueueCall;
    queueSizeEvents(p, width, height, true, true);
    if (!use_q and p.isInputReady) {
        fb_cb = p.GLFW_invoke_FramebufferSize;
        win_cb = p.GLFW_invoke_WindowSize;
        direct_win = showingWindowOpaque(p);
    }
    unlockInput();

    if (fb_cb) |f| f(direct_win, width, height);
    if (win_cb) |f| f(direct_win, width, height);
}

pub fn glfwSetCursorPosImpl(x: f64, y: f64) void {
    const p = environ.pojav_environ orelse return;
    lockInput();
    p.cursorX = x;
    p.cursorY = y;
    p.cLastX = x;
    p.cLastY = y;
    unlockInput();
}

fn readCursorXY() [2]f64 {
    var out = [2]f64{ 0, 0 };
    lockInput();
    if (environ.pojav_environ) |p| {
        out[0] = p.cursorX;
        out[1] = p.cursorY;
    }
    unlockInput();
    return out;
}

pub fn nglfwGetCursorPosImpl(env: [*c]c.JNIEnv, xpos: c.jobject, ypos: c.jobject) void {
    if (env == null) return;
    const xy = readCursorXY();
    if (xpos != null and jni.t(env).GetDirectBufferAddress != null) {
        if (jni.t(env).GetDirectBufferAddress.?(env, xpos)) |addr| {
            const dp: [*]f64 = @ptrCast(@alignCast(addr));
            dp[0] = xy[0];
        }
    }
    if (ypos != null and jni.t(env).GetDirectBufferAddress != null) {
        if (jni.t(env).GetDirectBufferAddress.?(env, ypos)) |addr| {
            const dp: [*]f64 = @ptrCast(@alignCast(addr));
            dp[0] = xy[1];
        }
    }
}

pub fn nglfwGetCursorPosAImpl(env: [*c]c.JNIEnv, xpos: c.jdoubleArray, ypos: c.jdoubleArray) void {
    if (env == null) return;
    const xy = readCursorXY();
    if (xpos != null and jni.arrayLength(env, xpos) >= 1) {
        var v = [1]c.jdouble{xy[0]};
        if (jni.t(env).SetDoubleArrayRegion) |f| f(env, xpos, 0, 1, &v);
    }
    if (ypos != null and jni.arrayLength(env, ypos) >= 1) {
        var v = [1]c.jdouble{xy[1]};
        if (jni.t(env).SetDoubleArrayRegion) |f| f(env, ypos, 0, 1, &v);
    }
}

pub fn nglfwGetCursorPosACriticalImpl(window: c.jlong, lengthx: c.jint, xpos: [*c]f64, lengthy: c.jint, ypos: [*c]f64) void {
    _ = window;
    const xy = readCursorXY();
    if (xpos != null and lengthx >= 1) xpos[0] = xy[0];
    if (ypos != null and lengthy >= 1) ypos[0] = xy[1];
}

fn handleFramebufferSizeJava(wj: c.jlong, w: c_int, h: c_int) void {
    const p = environ.pojav_environ orelse return;
    if (p.runtimeJavaVMPtr == null or p.vmGlfwClass == null or p.method_internalWindowSizeChanged == null) return;

    var scope = jni.AttachScope.init(p.runtimeJavaVMPtr);
    defer scope.deinit();
    if (!scope.ok or scope.env == null) return;
    const env = scope.env;

    var args = [_]c.jvalue{
        .{ .j = wj },
        .{ .i = w },
        .{ .i = h },
    };
    if (jni.t(env).CallStaticVoidMethodA) |call| {
        call(env, p.vmGlfwClass, p.method_internalWindowSizeChanged, &args);
    }
    jni.clearExc(env);
}

const CallbackSnapshot = struct {
    char_cb: environ.GLFWInvokeChar = null,
    char_mods_cb: environ.GLFWInvokeCharMods = null,
    cursor_enter_cb: environ.GLFWInvokeCursorEnter = null,
    cursor_pos_cb: environ.GLFWInvokeCursorPos = null,
    fb_size_cb: environ.GLFWInvokeFramebufferSize = null,
    key_cb: environ.GLFWInvokeKey = null,
    mouse_btn_cb: environ.GLFWInvokeMouseButton = null,
    scroll_cb: environ.GLFWInvokeScroll = null,
    win_size_cb: environ.GLFWInvokeWindowSize = null,
};

pub fn startPumpingImpl() void {
    const p = environ.pojav_environ orelse return;
    lockInput();
    // Swap producer and pump buffers to atomically snapshot all pending events.
    const old_prod_idx = prod_idx;
    prod_idx = pump_idx;
    pump_idx = old_prod_idx;
    pump_start = prod_start;
    pump_len = prod_len;
    prod_start = 0;
    prod_len = 0;

    p.shouldUpdateMouse = false;
    if ((p.cLastX != p.cursorX or p.cLastY != p.cursorY) and p.GLFW_invoke_CursorPos != null) {
        p.cLastX = p.cursorX;
        p.cLastY = p.cursorY;
        p.shouldUpdateMouse = true;
    }
    unlockInput();
}

pub fn pumpEventsImpl(window: ?*anyopaque) void {
    const p = environ.pojav_environ orelse return;
    const win_jlong: c.jlong = if (window) |w| @as(c.jlong, @bitCast(@as(u64, @intFromPtr(w)))) else 0;

    var cbs: CallbackSnapshot = .{};
    var do_mouse = false;
    var mx: f64 = 0;
    var my: f64 = 0;
    var total: usize = 0;
    var snap_head: usize = 0;

    lockInput();
    cbs = .{
        .char_cb = p.GLFW_invoke_Char,
        .char_mods_cb = p.GLFW_invoke_CharMods,
        .cursor_enter_cb = p.GLFW_invoke_CursorEnter,
        .cursor_pos_cb = p.GLFW_invoke_CursorPos,
        .fb_size_cb = p.GLFW_invoke_FramebufferSize,
        .key_cb = p.GLFW_invoke_Key,
        .mouse_btn_cb = p.GLFW_invoke_MouseButton,
        .scroll_cb = p.GLFW_invoke_Scroll,
        .win_size_cb = p.GLFW_invoke_WindowSize,
    };
    do_mouse = p.shouldUpdateMouse;
    mx = @floor(p.cursorX);
    my = @floor(p.cursorY);
    total = pump_len;
    snap_head = pump_start;
    unlockInput();

    if (do_mouse and cbs.cursor_pos_cb != null) {
        cbs.cursor_pos_cb.?(window, mx, my);
    }

    var offset: usize = 0;
    while (offset < total) {
        var chunk: [BATCH]InputEvent = undefined;
        var n: usize = @min(BATCH, total - offset);

        lockInput();
        n = @min(n, if (total > offset) total - offset else 0);
        if (n > pump_len or offset >= pump_len) {
            unlockInput();
            break;
        }
        n = @min(n, pump_len - offset);
        for (0..n) |k| {
            const idx = (snap_head + offset + k) % CAP;
            chunk[k] = ring_bufs[pump_idx][idx];
        }
        unlockInput();

        for (chunk[0..n]) |ev| {
            switch (ev.type) {
                EVENT_TYPE_CHAR => {
                    if (cbs.char_cb) |cb| cb(window, @bitCast(ev.i1));
                },
                EVENT_TYPE_CHAR_MODS => {
                    if (cbs.char_mods_cb) |cb| cb(window, @bitCast(ev.i1), ev.i2);
                },
                EVENT_TYPE_CURSOR_ENTER => {
                    if (cbs.cursor_enter_cb) |cb| cb(window, ev.i1);
                },
                EVENT_TYPE_CURSOR_POS => {
                    if (cbs.cursor_pos_cb) |cb| cb(window, ev.d1, ev.d2);
                },
                EVENT_TYPE_FRAMEBUFFER_SIZE => {
                    handleFramebufferSizeJava(win_jlong, ev.i1, ev.i2);
                    if (cbs.fb_size_cb) |cb| cb(window, ev.i1, ev.i2);
                },
                EVENT_TYPE_KEY => {
                    if (cbs.key_cb) |cb| cb(window, ev.i1, ev.i2, ev.i3, ev.i4);
                },
                EVENT_TYPE_MOUSE_BUTTON => {
                    if (cbs.mouse_btn_cb) |cb| cb(window, ev.i1, ev.i2, ev.i3);
                },
                EVENT_TYPE_SCROLL => {
                    if (cbs.scroll_cb) |cb| cb(window, ev.d1, ev.d2);
                },
                EVENT_TYPE_WINDOW_SIZE => {
                    handleFramebufferSizeJava(win_jlong, ev.i1, ev.i2);
                    if (cbs.win_size_cb) |cb| cb(window, ev.i1, ev.i2);
                },
                else => {},
            }
        }
        offset += n;
    }
}

pub fn stopPumpingImpl() void {
    const p = environ.pojav_environ orelse return;
    lockInput();
    pump_start = 0;
    pump_len = 0;
    p.shouldUpdateMouse = false;
    unlockInput();
}

pub fn notifyGrabState(grabbing: c.jboolean) void {
    const p = environ.ensureEnviron() orelse return;
    @atomicStore(u8, &p.isGrabbing, grabbing, .monotonic);

    if (p.dalvikJavaVMPtr == null or p.bridgeClazz == null or p.method_onGrabStateChanged == null) return;

    var scope = jni.AttachScope.init(p.dalvikJavaVMPtr);
    defer scope.deinit();
    if (!scope.ok or scope.env == null) return;
    const env = scope.env;

    var args = [_]c.jvalue{.{ .z = grabbing }};
    if (jni.t(env).CallStaticVoidMethodA) |call| {
        call(env, p.bridgeClazz, p.method_onGrabStateChanged, &args);
    }
    jni.clearExc(env);
}

pub fn nativeSetGrabbingImpl(grabbing: c.jboolean) void {
    notifyGrabState(grabbing);
}

pub fn nativeSetWindowAttribImpl(env_unused: [*c]c.JNIEnv, cls_unused: c.jclass, attrib: c.jint, value: c.jint) void {
    _ = env_unused;
    _ = cls_unused;
    const p = environ.pojav_environ orelse return;
    if (p.showingWindow == 0) return;
    if (p.runtimeJavaVMPtr == null or p.vmGlfwClass == null or p.method_glftSetWindowAttrib == null) return;

    var scope = jni.AttachScope.init(p.runtimeJavaVMPtr);
    defer scope.deinit();
    if (!scope.ok or scope.env == null) return;
    const jenv = scope.env;

    var args = [_]c.jvalue{
        .{ .j = p.showingWindow },
        .{ .i = attrib },
        .{ .i = value },
    };
    if (jni.t(jenv).CallStaticVoidMethodA) |call| {
        call(jenv, p.vmGlfwClass, p.method_glftSetWindowAttrib, &args);
    }
    jni.clearExc(jenv);
}

pub fn nativeClipboardImpl(env: [*c]c.JNIEnv, action: c.jint, copySrc: c.jbyteArray) c.jstring {
    if (env == null) return null;
    const p = environ.ensureEnviron() orelse return null;
    if (p.dalvikJavaVMPtr == null or p.bridgeClazz == null or p.method_accessAndroidClipboard == null) return null;

    var raw_copy: ?*anyopaque = null;
    var slice: []const u8 = &[_]u8{};
    defer if (raw_copy) |r| c.free(r);

    if (copySrc != null) {
        const len = jni.arrayLength(env, copySrc);
        if (len > 0) {
            raw_copy = c.malloc(@intCast(len)) orelse return null;
            if (jni.t(env).GetByteArrayRegion) |get_region| {
                get_region(env, copySrc, 0, len, @ptrCast(raw_copy));
            }
            if (jni.hasExc(env)) {
                jni.clearExc(env);
                return null;
            }
            const bytes_ptr: [*]const u8 = @ptrCast(raw_copy.?);
            slice = bytes_ptr[0..@intCast(len)];
        }
    }

    var scope = jni.AttachScope.init(p.dalvikJavaVMPtr);
    defer scope.deinit();
    if (!scope.ok or scope.env == null) return null;
    const denv = scope.env;

    var copy_jstr: c.jstring = null;
    if (copySrc != null) {
        copy_jstr = jni.utf8BytesToJavaString(denv, slice);
    }
    defer jni.deleteLocal(denv, copy_jstr);

    var args = [_]c.jvalue{
        .{ .i = action },
        .{ .l = copy_jstr },
    };
    if (jni.t(denv).CallStaticObjectMethodA == null) return null;
    const ret_obj = jni.t(denv).CallStaticObjectMethodA.?(denv, p.bridgeClazz, p.method_accessAndroidClipboard, &args);
    const ret_str: c.jstring = @ptrCast(ret_obj);
    defer jni.deleteLocal(denv, ret_str);

    if (jni.hasExc(denv)) {
        jni.clearExc(denv);
        return null;
    }
    if (ret_str == null) return null;

    return jni.crossVmString(denv, ret_str, env);
}

fn tokenAt(toks: []const []const u8, idx: usize, default: []const u8) []const u8 {
    if (idx >= toks.len) return default;
    return toks[idx];
}

fn parseI32Or(tok: []const u8, def: c.jint) c.jint {
    return std.fmt.parseInt(c.jint, tok, 10) catch (std.fmt.parseInt(c.jint, tok, 0) catch def);
}

fn parseF64Or(tok: []const u8, def: f64) f64 {
    return std.fmt.parseFloat(f64, tok) catch def;
}

pub fn nativeSendDataImpl(isAndroid: c.jboolean, event_type: c.jint, data: c.jstring, env: [*c]c.JNIEnv) void {
    if (env == null or data == null) return;
    var len: usize = 0;
    const cstr = jni.javaStringToUtf8Alloc(env, data, &len);
    if (cstr == null) {
        jni.clearExc(env);
        return;
    }
    defer c.free(cstr);
    const s = cstr[0..len];

    if (isAndroid != 0 or event_type == 0) {
        const t = std.mem.trim(u8, s, " \t\r\n");
        const grab: bool = std.ascii.eqlIgnoreCase(t, "true") or
            std.mem.eql(u8, t, "1") or
            (parseI32Or(t, 0) != 0 and !std.ascii.eqlIgnoreCase(t, "false"));
        notifyGrabState(@intFromBool(grab));
        return;
    }

    var tok_buf: [8][]const u8 = undefined;
    var ntok: usize = 0;
    var it = std.mem.tokenizeAny(u8, s, " \t\r\n,;");
    while (ntok < tok_buf.len) {
        const tk = it.next() orelse break;
        tok_buf[ntok] = tk;
        ntok += 1;
    }
    const toks = tok_buf[0..ntok];

    switch (event_type) {
        EVENT_TYPE_CHAR => {
            _ = sendCharCodepoint(parseI32Or(tokenAt(toks, 0, "0"), 0));
        },
        EVENT_TYPE_CHAR_MODS => {
            _ = sendCharModsCodepoint(parseI32Or(tokenAt(toks, 0, "0"), 0), parseI32Or(tokenAt(toks, 1, "0"), 0));
        },
        EVENT_TYPE_CURSOR_ENTER => {
            sendCursorEnterImpl(parseI32Or(tokenAt(toks, 0, "1"), 1));
        },
        EVENT_TYPE_CURSOR_POS => {
            const x = parseF64Or(tokenAt(toks, 0, "0"), 0);
            const y = parseF64Or(tokenAt(toks, 1, "0"), 0);
            sendCursorPosF64(x, y);
        },
        EVENT_TYPE_FRAMEBUFFER_SIZE => {
            sendFramebufferSizeOnlyImpl(parseI32Or(tokenAt(toks, 0, "0"), 0), parseI32Or(tokenAt(toks, 1, "0"), 0));
        },
        EVENT_TYPE_KEY => {
            sendKeyImpl(
                parseI32Or(tokenAt(toks, 0, "0"), 0),
                parseI32Or(tokenAt(toks, 1, "0"), 0),
                parseI32Or(tokenAt(toks, 2, "0"), 0),
                parseI32Or(tokenAt(toks, 3, "0"), 0),
            );
        },
        EVENT_TYPE_MOUSE_BUTTON => {
            sendMouseButtonImpl(
                parseI32Or(tokenAt(toks, 0, "0"), 0),
                parseI32Or(tokenAt(toks, 1, "0"), 0),
                parseI32Or(tokenAt(toks, 2, "0"), 0),
            );
        },
        EVENT_TYPE_SCROLL => {
            sendScrollImpl(parseF64Or(tokenAt(toks, 0, "0"), 0), parseF64Or(tokenAt(toks, 1, "0"), 0));
        },
        EVENT_TYPE_WINDOW_SIZE => {
            sendWindowSizeOnlyImpl(parseI32Or(tokenAt(toks, 0, "0"), 0), parseI32Or(tokenAt(toks, 1, "0"), 0));
        },
        else => {
            log.logcat(log.ANDROID_LOG_WARN, TAG, "nativeSendData: unknown type {d} ignored", .{event_type});
        },
    }
}

// ---------------------------------------------------------------------------
// CriticalNative / non-critical JNI entry points and tables
// ---------------------------------------------------------------------------

fn criticalSetStackQueue(use_q: c.jboolean) callconv(.c) void {
    setStackQueueImpl(use_q);
}
fn criticalSendChar(codepoint: c.jchar) callconv(.c) c.jboolean {
    return sendCharImpl(codepoint);
}
fn criticalSendCharMods(codepoint: c.jchar, mods: c.jint) callconv(.c) c.jboolean {
    return sendCharModsImpl(codepoint, mods);
}
fn criticalSendKey(key: c.jint, scancode: c.jint, action: c.jint, mods: c.jint) callconv(.c) void {
    sendKeyImpl(key, scancode, action, mods);
}
fn criticalSendCursorPos(x: c.jfloat, y: c.jfloat) callconv(.c) void {
    sendCursorPosImpl(x, y);
}
fn criticalSendMouseButton(button: c.jint, action: c.jint, mods: c.jint) callconv(.c) void {
    sendMouseButtonImpl(button, action, mods);
}
fn criticalSendScroll(xoffset: c.jdouble, yoffset: c.jdouble) callconv(.c) void {
    sendScrollImpl(xoffset, yoffset);
}
fn criticalSendScreenSize(width: c.jint, height: c.jint) callconv(.c) void {
    sendScreenSizeImpl(width, height);
}

fn noncriticalSetStackQueue(env: [*c]c.JNIEnv, cls: c.jclass, use_q: c.jboolean) callconv(.c) void {
    _ = env;
    _ = cls;
    criticalSetStackQueue(use_q);
}
fn noncriticalSendChar(env: [*c]c.JNIEnv, cls: c.jclass, codepoint: c.jchar) callconv(.c) c.jboolean {
    _ = env;
    _ = cls;
    return criticalSendChar(codepoint);
}
fn noncriticalSendCharMods(env: [*c]c.JNIEnv, cls: c.jclass, codepoint: c.jchar, mods: c.jint) callconv(.c) c.jboolean {
    _ = env;
    _ = cls;
    return criticalSendCharMods(codepoint, mods);
}
fn noncriticalSendKey(env: [*c]c.JNIEnv, cls: c.jclass, key: c.jint, scancode: c.jint, action: c.jint, mods: c.jint) callconv(.c) void {
    _ = env;
    _ = cls;
    criticalSendKey(key, scancode, action, mods);
}
fn noncriticalSendCursorPos(env: [*c]c.JNIEnv, cls: c.jclass, x: c.jfloat, y: c.jfloat) callconv(.c) void {
    _ = env;
    _ = cls;
    criticalSendCursorPos(x, y);
}
fn noncriticalSendMouseButton(env: [*c]c.JNIEnv, cls: c.jclass, button: c.jint, action: c.jint, mods: c.jint) callconv(.c) void {
    _ = env;
    _ = cls;
    criticalSendMouseButton(button, action, mods);
}
fn noncriticalSendScroll(env: [*c]c.JNIEnv, cls: c.jclass, xoffset: c.jdouble, yoffset: c.jdouble) callconv(.c) void {
    _ = env;
    _ = cls;
    criticalSendScroll(xoffset, yoffset);
}
fn noncriticalSendScreenSize(env: [*c]c.JNIEnv, cls: c.jclass, width: c.jint, height: c.jint) callconv(.c) void {
    _ = env;
    _ = cls;
    criticalSendScreenSize(width, height);
}

fn fnSlot(f: anytype) ?*anyopaque {
    return @ptrCast(@constCast(f));
}

const critical_fcns = [8]c.JNINativeMethod{
    .{ .name = "nativeSetUseInputStackQueue", .signature = "(Z)V", .fnPtr = fnSlot(&criticalSetStackQueue) },
    .{ .name = "nativeSendChar", .signature = "(C)Z", .fnPtr = fnSlot(&criticalSendChar) },
    .{ .name = "nativeSendCharMods", .signature = "(CI)Z", .fnPtr = fnSlot(&criticalSendCharMods) },
    .{ .name = "nativeSendKey", .signature = "(IIII)V", .fnPtr = fnSlot(&criticalSendKey) },
    .{ .name = "nativeSendCursorPos", .signature = "(FF)V", .fnPtr = fnSlot(&criticalSendCursorPos) },
    .{ .name = "nativeSendMouseButton", .signature = "(III)V", .fnPtr = fnSlot(&criticalSendMouseButton) },
    .{ .name = "nativeSendScroll", .signature = "(DD)V", .fnPtr = fnSlot(&criticalSendScroll) },
    .{ .name = "nativeSendScreenSize", .signature = "(II)V", .fnPtr = fnSlot(&criticalSendScreenSize) },
};

const noncritical_fcns = [8]c.JNINativeMethod{
    .{ .name = "nativeSetUseInputStackQueue", .signature = "(Z)V", .fnPtr = fnSlot(&noncriticalSetStackQueue) },
    .{ .name = "nativeSendChar", .signature = "(C)Z", .fnPtr = fnSlot(&noncriticalSendChar) },
    .{ .name = "nativeSendCharMods", .signature = "(CI)Z", .fnPtr = fnSlot(&noncriticalSendCharMods) },
    .{ .name = "nativeSendKey", .signature = "(IIII)V", .fnPtr = fnSlot(&noncriticalSendKey) },
    .{ .name = "nativeSendCursorPos", .signature = "(FF)V", .fnPtr = fnSlot(&noncriticalSendCursorPos) },
    .{ .name = "nativeSendMouseButton", .signature = "(III)V", .fnPtr = fnSlot(&noncriticalSendMouseButton) },
    .{ .name = "nativeSendScroll", .signature = "(DD)V", .fnPtr = fnSlot(&noncriticalSendScroll) },
    .{ .name = "nativeSendScreenSize", .signature = "(II)V", .fnPtr = fnSlot(&noncriticalSendScreenSize) },
};

comptime {
    @export(&critical_fcns, .{ .name = "critical_fcns", .visibility = .hidden });
    @export(&noncritical_fcns, .{ .name = "noncritical_fcns", .visibility = .hidden });
}

fn dvmTestCriticalNative(arg0: usize, arg1: usize, arg2: usize, arg3: usize) callconv(.c) void {
    if (arg0 != 0 and arg2 == 0 and arg3 == 0) {
        is_critical_native = false;
    } else if (arg0 == 0 and arg1 == 0) {
        is_critical_native = true;
    } else {
        is_critical_native = false;
    }
}

fn tryCriticalNative(env: [*c]c.JNIEnv) bool {
    is_critical_native = false;
    const cls = jni.findClass(env, "org/koishi/launcher/h2co3launcher/CriticalNativeTest") orelse return false;
    defer jni.deleteLocal(env, cls);

    const mid = jni.getStaticMethod(env, cls, "invokeTest", "()V") orelse return false;
    var methods = [_]c.JNINativeMethod{.{
        .name = "testCriticalNative",
        .signature = "(II)V",
        .fnPtr = fnSlot(&dvmTestCriticalNative),
    }};
    if (!jni.registerNatives(env, cls, &methods)) return false;

    if (jni.t(env).CallStaticVoidMethodA) |call| {
        call(env, cls, mid, null);
    }
    if (jni.t(env).UnregisterNatives) |unreg| {
        _ = unreg(env, cls);
    }
    jni.clearExc(env);
    return is_critical_native;
}

/// Called on every Dalvik JNI_OnLoad: probes CriticalNative once, re-registers on Dalvik re-entry.
pub fn registerDalvikInputNatives(env: [*c]c.JNIEnv) void {
    if (env == null) return;

    var probed_now = false;
    lockInput();
    probed_now = critical_probed;
    unlockInput();

    if (!probed_now) {
        const avail = tryCriticalNative(env);
        lockInput();
        is_critical_native = avail;
        critical_probed = true;
        unlockInput();
    }

    lockInput();
    const use_crit = is_critical_native;
    unlockInput();

    const p = environ.pojav_environ orelse return;
    var tmp_cls: c.jclass = null;
    var target_cls: c.jclass = p.bridgeClazz;
    if (target_cls == null) {
        tmp_cls = jni.findClass(env, "org/lwjgl/glfw/CallbackBridge");
        target_cls = tmp_cls;
    }
    defer if (tmp_cls != null) jni.deleteLocal(env, tmp_cls);

    if (target_cls == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "CallbackBridge class not found; cannot register input natives", .{});
        return;
    }

    const methods: []const c.JNINativeMethod = if (use_crit) &critical_fcns else &noncritical_fcns;
    const ok = jni.registerNatives(env, target_cls, methods);
    log.logcat(if (ok) log.ANDROID_LOG_INFO else log.ANDROID_LOG_WARN, TAG, "Registered CallbackBridge input natives (critical={s}, ok={s})", .{
        if (use_crit) "true" else "false",
        if (ok) "true" else "false",
    });
}
