//! Shared `pojav_environ` ABI layout, cross-DSO environment pointer init and mutex helpers.
const std = @import("std");
const c = @import("c");
const common = @import("common");

pub const log = common.log;
const TAG: [*:0]const u8 = "pojavexec";

pub const EVENT_WINDOW_SIZE: usize = 8000;

pub const RENDERER_GL4ES: c_int = 1;
pub const RENDERER_VK_ZINK: c_int = 2;
pub const RENDERER_VIRGL: c_int = 3;
pub const RENDERER_VULKAN: c_int = 4;

pub const GLFWInputEvent = extern struct {
    type: c_int = 0,
    i1: c_int = 0,
    i2: c_int = 0,
    i3: c_int = 0,
    i4: c_int = 0,
};

pub const GLFWInvokeChar = ?*const fn (?*anyopaque, c_uint) callconv(.c) void;
pub const GLFWInvokeCharMods = ?*const fn (?*anyopaque, c_uint, c_int) callconv(.c) void;
pub const GLFWInvokeCursorEnter = ?*const fn (?*anyopaque, c_int) callconv(.c) void;
pub const GLFWInvokeCursorPos = ?*const fn (?*anyopaque, f64, f64) callconv(.c) void;
pub const GLFWInvokeFramebufferSize = ?*const fn (?*anyopaque, c_int, c_int) callconv(.c) void;
pub const GLFWInvokeKey = ?*const fn (?*anyopaque, c_int, c_int, c_int, c_int) callconv(.c) void;
pub const GLFWInvokeMouseButton = ?*const fn (?*anyopaque, c_int, c_int, c_int) callconv(.c) void;
pub const GLFWInvokeScroll = ?*const fn (?*anyopaque, f64, f64) callconv(.c) void;
pub const GLFWInvokeWindowSize = ?*const fn (?*anyopaque, c_int, c_int) callconv(.c) void;

/// Field-for-field match of `struct pojav_environ_s` in environ/environ.h.
pub const PojavEnviron = extern struct {
    pojavWindow: ?*c.ANativeWindow = null,
    mainWindowBundle: ?*anyopaque = null, // basic_render_window_t*
    config_renderer: c_int = 0,
    force_vsync: bool = false,
    eventCounter: usize = 0, // atomic_size_t
    events: [EVENT_WINDOW_SIZE]GLFWInputEvent = std.mem.zeroes([EVENT_WINDOW_SIZE]GLFWInputEvent),
    outEventIndex: usize = 0,
    outTargetIndex: usize = 0,
    inEventIndex: usize = 0,
    inEventCount: usize = 0,
    cursorX: f64 = 0,
    cursorY: f64 = 0,
    cLastX: f64 = 0,
    cLastY: f64 = 0,
    method_accessAndroidClipboard: c.jmethodID = null,
    method_onGrabStateChanged: c.jmethodID = null,
    method_glftSetWindowAttrib: c.jmethodID = null,
    method_internalWindowSizeChanged: c.jmethodID = null,
    bridgeClazz: c.jclass = null,
    vmGlfwClass: c.jclass = null,
    isGrabbing: c.jboolean = 0,
    keyDownBuffer: [*c]c.jbyte = null,
    mouseDownBuffer: [*c]c.jbyte = null,
    runtimeJavaVMPtr: [*c]c.JavaVM = null,
    runtimeJNIEnvPtr_JRE: [*c]c.JNIEnv = null,
    dalvikJavaVMPtr: [*c]c.JavaVM = null,
    dalvikJNIEnvPtr_ANDROID: [*c]c.JNIEnv = null,
    showingWindow: c_long = 0,
    isInputReady: bool = false,
    isCursorEntered: bool = false,
    isUseStackQueueCall: bool = false,
    shouldUpdateMouse: bool = false,
    savedWidth: c_int = 0,
    savedHeight: c_int = 0,
    GLFW_invoke_Char: GLFWInvokeChar = null,
    GLFW_invoke_CharMods: GLFWInvokeCharMods = null,
    GLFW_invoke_CursorEnter: GLFWInvokeCursorEnter = null,
    GLFW_invoke_CursorPos: GLFWInvokeCursorPos = null,
    GLFW_invoke_FramebufferSize: GLFWInvokeFramebufferSize = null,
    GLFW_invoke_Key: GLFWInvokeKey = null,
    GLFW_invoke_MouseButton: GLFWInvokeMouseButton = null,
    GLFW_invoke_Scroll: GLFWInvokeScroll = null,
    GLFW_invoke_WindowSize: GLFWInvokeWindowSize = null,
};

pub export var pojav_environ: ?*PojavEnviron = null;

/// Mutex protecting pojavWindow handoff and render-bridge bundle lists/surfaces.
/// Never hold this mutex while making JNI calls or invoking GLFW callbacks.
pub var bridge_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

var init_once: c.pthread_once_t = 0;

fn parseHexAddr(raw: [*:0]const u8) usize {
    const s0 = std.mem.span(raw);
    var s = std.mem.trim(u8, s0, " \t\r\n");
    if (s.len >= 2 and s[0] == '0' and (s[1] == 'x' or s[1] == 'X')) s = s[2..];
    if (s.len == 0) return 0;
    return std.fmt.parseInt(usize, s, 16) catch 0;
}

fn initOnceImpl() callconv(.c) void {
    var addr: usize = 0;
    const env_s = c.getenv("POJAV_ENVIRON");
    if (env_s != null) addr = parseHexAddr(env_s);

    if (addr != 0) {
        // Reuse existing cross-DSO struct pointer without zeroing its contents.
        pojav_environ = @ptrFromInt(addr);
        return;
    }

    const raw = c.calloc(1, @sizeOf(PojavEnviron)) orelse {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "pojav_environ calloc failed", .{});
        return;
    };
    const p: *PojavEnviron = @ptrCast(@alignCast(raw));
    pojav_environ = p;
    addr = @intFromPtr(p);

    var hex_buf: [32]u8 = undefined;
    const hex_slice = std.fmt.bufPrintSentinel(&hex_buf, "{x}", .{addr}, 0) catch {
        return;
    };
    _ = c.setenv("POJAV_ENVIRON", hex_slice.ptr, 1);
}

fn envInitCtor() callconv(.c) void {
    _ = ensureEnviron();
}

// Private (non-exported) function pointer placed in .init_array.
// Must be a `var` referenced by address so the section symbol survives const-folding and --gc-sections.
var init_entry: *const fn () callconv(.c) void linksection(".init_array") = &envInitCtor;

fn touchCtor() void {
    std.mem.doNotOptimizeAway(&init_entry);
}

/// Idempotent, thread-safe initialization. Returns non-null pointer or null on OOM.
pub fn ensureEnviron() ?*PojavEnviron {
    touchCtor();
    _ = c.pthread_once(&init_once, &initOnceImpl);
    return pojav_environ;
}

pub fn lockBridge() void {
    _ = c.pthread_mutex_lock(&bridge_mutex);
}

pub fn unlockBridge() void {
    _ = c.pthread_mutex_unlock(&bridge_mutex);
}

pub fn getSavedWidth() c_int {
    const p = pojav_environ orelse return 0;
    return @atomicLoad(c_int, &p.savedWidth, .monotonic);
}

pub fn getSavedHeight() c_int {
    const p = pojav_environ orelse return 0;
    return @atomicLoad(c_int, &p.savedHeight, .monotonic);
}

pub fn getConfigRenderer() c_int {
    const p = pojav_environ orelse return 0;
    return @atomicLoad(c_int, &p.config_renderer, .monotonic);
}

pub fn setConfigRenderer(r: c_int) void {
    const p = pojav_environ orelse return;
    @atomicStore(c_int, &p.config_renderer, r, .monotonic);
}

/// Acquire a temporary +1 reference to pojavWindow (caller must release), or null.
pub fn acquirePojavWindowRef() ?*c.ANativeWindow {
    lockBridge();
    defer unlockBridge();
    if (pojav_environ) |p| {
        if (p.pojavWindow) |w| {
            c.ANativeWindow_acquire(w);
            return w;
        }
    }
    return null;
}

/// Replace pojavWindow under lock; releases the previous reference once (unlocked callers only).
pub fn swapPojavWindow(new_win: ?*c.ANativeWindow) void {
    var old: ?*c.ANativeWindow = null;
    lockBridge();
    if (pojav_environ) |p| {
        old = p.pojavWindow;
        p.pojavWindow = new_win;
    }
    unlockBridge();
    if (old) |o| c.ANativeWindow_release(o);
}

/// Move `new_win` (already owning 1 ref) into bundle.newNativeSurface, releasing any replaced ptr.
/// Caller must hold bridge_mutex.
pub fn handWindowRefLocked(slot: *?*c.ANativeWindow, new_win: ?*c.ANativeWindow) void {
    if (new_win) |w| {
        c.ANativeWindow_acquire(w);
    }
    const old = slot.*;
    slot.* = new_win;
    if (old) |o| {
        c.ANativeWindow_release(o);
    }
}
