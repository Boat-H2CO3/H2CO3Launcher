//! Window, monitor, cursor, input-mode and hint management for libglfw.so.
const std = @import("std");
const st = @import("state.zig");
const c = st.c;
const K = st.K;
const gt = st.gt;
const common = st.common;
const egl = @import("egl.zig");
const osmesa = @import("osmesa.zig");
const ctxmod = @import("context.zig");
const keys = @import("keys.zig");

pub var init_hints: st.InitConfig = .{};
pub var init_allocator: gt.GLFWallocator = .{};

pub fn setInitHint(hint: c_int, value: c_int) void {
    switch (hint) {
        K.GLFW_JOYSTICK_HAT_BUTTONS => init_hints.hatButtons = if (value != 0) K.GLFW_TRUE else K.GLFW_FALSE,
        K.GLFW_COCOA_CHDIR_RESOURCES => init_hints.chdir = if (value != 0) K.GLFW_TRUE else K.GLFW_FALSE,
        K.GLFW_COCOA_MENUBAR => init_hints.menubar = if (value != 0) K.GLFW_TRUE else K.GLFW_FALSE,
        st.GLFW_PLATFORM_HINT => {
            if (value < st.GLFW_PLATFORM_ANY or value > st.GLFW_PLATFORM_NULL) {
                st.setErrorFmt(K.GLFW_INVALID_ENUM, "Invalid platform ID 0x{x}", .{@as(u32, @bitCast(value))});
                return;
            }
            init_hints.platform = value;
        },
        else => st.setError(K.GLFW_INVALID_ENUM, "Invalid init hint"),
    }
}

pub fn setInitAllocator(allocator: [*c]const gt.GLFWallocator) void {
    if (allocator == null) {
        init_allocator = .{};
        return;
    }
    const a = allocator.*;
    if (a.allocate == null or a.reallocate == null or a.deallocate == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Missing function in allocator");
        return;
    }
    init_allocator = a;
}

fn fillDefaultHints() void {
    G_hintsInitKeep();
    st.G.hints_context = .{};
    st.G.hints_context.client = K.GLFW_OPENGL_API;
    st.G.hints_context.source = if (st.envPrefix("LIBGL_NAME", "libOSMesa")) K.GLFW_OSMESA_CONTEXT_API else K.GLFW_NATIVE_CONTEXT_API;
    st.G.hints_context.major = 1;
    st.G.hints_context.minor = 0;

    st.G.hints_window = .{};
    st.G.hints_window.width = 0;
    st.G.hints_window.height = 0;
    st.G.hints_window.title = null;
    st.G.hints_window.resizable = K.GLFW_TRUE;
    st.G.hints_window.visible = K.GLFW_TRUE;
    st.G.hints_window.decorated = K.GLFW_TRUE;
    st.G.hints_window.focused = K.GLFW_TRUE;
    st.G.hints_window.autoIconify = K.GLFW_TRUE;
    st.G.hints_window.floating = K.GLFW_FALSE;
    st.G.hints_window.maximized = K.GLFW_FALSE;
    st.G.hints_window.centerCursor = K.GLFW_TRUE;
    st.G.hints_window.focusOnShow = K.GLFW_TRUE;
    st.G.hints_window.scaleToMonitor = K.GLFW_FALSE;
    st.G.hints_window.retina = K.GLFW_FALSE;

    st.G.hints_fb = .{};
    st.G.hints_fb.redBits = 8;
    st.G.hints_fb.greenBits = 8;
    st.G.hints_fb.blueBits = 8;
    st.G.hints_fb.alphaBits = 8;
    st.G.hints_fb.depthBits = 24;
    st.G.hints_fb.stencilBits = 8;
    st.G.hints_fb.doublebuffer = K.GLFW_TRUE;

    st.G.refreshRate = K.GLFW_DONT_CARE;
}

fn G_hintsInitKeep() void {
    st.G.hints_init = init_hints;
}

pub fn defaultWindowHintsImpl() void {
    if (!st.requireInit()) return;
    fillDefaultHints();
}

pub fn initDefaultHintsInternal() void {
    fillDefaultHints();
}

pub fn windowHintImpl(hint: c_int, value: c_int) void {
    if (!st.requireInit()) return;
    const b = if (value != 0) K.GLFW_TRUE else K.GLFW_FALSE;
    switch (hint) {
        K.GLFW_RED_BITS => st.G.hints_fb.redBits = value,
        K.GLFW_GREEN_BITS => st.G.hints_fb.greenBits = value,
        K.GLFW_BLUE_BITS => st.G.hints_fb.blueBits = value,
        K.GLFW_ALPHA_BITS => st.G.hints_fb.alphaBits = value,
        K.GLFW_DEPTH_BITS => st.G.hints_fb.depthBits = value,
        K.GLFW_STENCIL_BITS => st.G.hints_fb.stencilBits = value,
        K.GLFW_ACCUM_RED_BITS => st.G.hints_fb.accumRedBits = value,
        K.GLFW_ACCUM_GREEN_BITS => st.G.hints_fb.accumGreenBits = value,
        K.GLFW_ACCUM_BLUE_BITS => st.G.hints_fb.accumBlueBits = value,
        K.GLFW_ACCUM_ALPHA_BITS => st.G.hints_fb.accumAlphaBits = value,
        K.GLFW_AUX_BUFFERS => st.G.hints_fb.auxBuffers = value,
        K.GLFW_STEREO => st.G.hints_fb.stereo = b,
        K.GLFW_DOUBLEBUFFER => st.G.hints_fb.doublebuffer = b,
        K.GLFW_TRANSPARENT_FRAMEBUFFER => st.G.hints_fb.transparent = b,
        K.GLFW_SAMPLES => st.G.hints_fb.samples = value,
        K.GLFW_SRGB_CAPABLE => st.G.hints_fb.sRGB = b,
        K.GLFW_REFRESH_RATE => st.G.refreshRate = value,
        K.GLFW_RESIZABLE => st.G.hints_window.resizable = b,
        K.GLFW_DECORATED => st.G.hints_window.decorated = b,
        K.GLFW_FOCUSED => st.G.hints_window.focused = b,
        K.GLFW_AUTO_ICONIFY => st.G.hints_window.autoIconify = b,
        K.GLFW_FLOATING => st.G.hints_window.floating = b,
        K.GLFW_MAXIMIZED => st.G.hints_window.maximized = b,
        K.GLFW_VISIBLE => st.G.hints_window.visible = b,
        K.GLFW_COCOA_RETINA_FRAMEBUFFER => st.G.hints_window.retina = b,
        K.GLFW_COCOA_GRAPHICS_SWITCHING => st.G.hints_context.nsgl_offline = b,
        K.GLFW_SCALE_TO_MONITOR => st.G.hints_window.scaleToMonitor = b,
        K.GLFW_CENTER_CURSOR => st.G.hints_window.centerCursor = b,
        K.GLFW_FOCUS_ON_SHOW => st.G.hints_window.focusOnShow = b,
        K.GLFW_CLIENT_API => st.G.hints_context.client = value,
        K.GLFW_CONTEXT_CREATION_API => {
            st.G.hints_context.source = if (st.envPrefix("LIBGL_NAME", "libOSMesa")) K.GLFW_OSMESA_CONTEXT_API else value;
        },
        K.GLFW_CONTEXT_VERSION_MAJOR => st.G.hints_context.major = value,
        K.GLFW_CONTEXT_VERSION_MINOR => st.G.hints_context.minor = value,
        K.GLFW_CONTEXT_ROBUSTNESS => st.G.hints_context.robustness = value,
        K.GLFW_OPENGL_FORWARD_COMPAT => st.G.hints_context.forward = b,
        K.GLFW_OPENGL_DEBUG_CONTEXT => st.G.hints_context.debug = b,
        K.GLFW_OPENGL_PROFILE => st.G.hints_context.profile = value,
        K.GLFW_CONTEXT_RELEASE_BEHAVIOR => st.G.hints_context.release = value,
        K.GLFW_CONTEXT_NO_ERROR => st.G.hints_context.noerror = b,
        st.GLFW_PLATFORM_HINT => {
            if (value < st.GLFW_PLATFORM_ANY or value > st.GLFW_PLATFORM_NULL) {
                st.setError(K.GLFW_INVALID_ENUM, "Invalid platform ID");
                return;
            }
            st.G.hints_init.platform = value;
        },
        else => st.setError(K.GLFW_INVALID_ENUM, "Invalid window hint"),
    }
}

pub fn windowHintStringImpl(hint: c_int, value: [*c]const u8) void {
    if (!st.requireInit()) return;
    if (value == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Window hint string value must not be NULL");
        return;
    }
    switch (hint) {
        K.GLFW_COCOA_FRAME_NAME => st.copyIntoZBuf(&st.G.hints_window.frameName, value),
        K.GLFW_X11_CLASS_NAME => st.copyIntoZBuf(&st.G.hints_window.className, value),
        K.GLFW_X11_INSTANCE_NAME => st.copyIntoZBuf(&st.G.hints_window.instanceName, value),
        st.GLFW_WAYLAND_APP_ID => {},
        else => st.setError(K.GLFW_INVALID_ENUM, "Invalid window hint string"),
    }
}

// ---------------------------------------------------------------------------
// Monitor management & gamma ramps
// ---------------------------------------------------------------------------

fn initRampPointers(m: *st.Monitor) void {
    m.ramp = .{
        .red = &m.curR,
        .green = &m.curG,
        .blue = &m.curB,
        .size = 256,
    };
    m.original_ramp = .{
        .red = &m.origR,
        .green = &m.origG,
        .blue = &m.origB,
        .size = 256,
    };
}

pub fn createMonitorInternal() bool {
    if (st.G.monitor != null) return true;
    const raw = c.calloc(1, @sizeOf(st.Monitor)) orelse {
        st.setError(K.GLFW_OUT_OF_MEMORY, "Out of memory creating monitor");
        return false;
    };
    const m: *st.Monitor = @ptrCast(@alignCast(raw));

    const name = "H2CO3Launcher Monitor 0";
    @memcpy(m.name[0..name.len], name);
    m.name[name.len] = 0;

    var w: c_int = 1280;
    var h: c_int = 720;
    if (common.abi.h2co3LauncherGetNativeWindow()) |nw| {
        const nw_w = c.ANativeWindow_getWidth(nw);
        const nw_h = c.ANativeWindow_getHeight(nw);
        if (nw_w > 0) w = nw_w;
        if (nw_h > 0) h = nw_h;
    }

    m.widthMM = @divTrunc(w * 25, 96);
    m.heightMM = @divTrunc(h * 25, 96);
    if (m.widthMM <= 0) m.widthMM = 338;
    if (m.heightMM <= 0) m.heightMM = 190;

    const mode = gt.GLFWvidmode{
        .width = w,
        .height = h,
        .redBits = 8,
        .greenBits = 8,
        .blueBits = 8,
        .refreshRate = 60,
    };
    m.modes[0] = mode;
    m.modeCount = 1;
    m.currentMode = mode;

    for (0..256) |i| {
        const v: u16 = @intCast(i * 257);
        m.origR[i] = v;
        m.origG[i] = v;
        m.origB[i] = v;
        m.curR[i] = v;
        m.curG[i] = v;
        m.curB[i] = v;
    }
    initRampPointers(m);

    st.G.monitor = m;
    st.G.monitors_cache = .{st.monitorToGlfw(m)};
    return true;
}

pub fn getMonitorsImpl(count: [*c]c_int) [*c]?*gt.GLFWmonitor {
    if (!st.requireInit()) return null;
    if (count != null) count.* = 1;
    if (st.G.monitor == null) return null;
    return &st.G.monitors_cache;
}

pub fn getPrimaryMonitorImpl() ?*gt.GLFWmonitor {
    if (!st.requireInit()) return null;
    return st.monitorToGlfw(st.G.monitor);
}

fn validMonitor(mh: ?*gt.GLFWmonitor) ?*st.Monitor {
    const m = st.monitorFromGlfw(mh) orelse return null;
    if (!st.containsMonitor(m)) return null;
    return m;
}

pub fn getMonitorPosImpl(mh: ?*gt.GLFWmonitor, xpos: [*c]c_int, ypos: [*c]c_int) void {
    if (!st.requireInit()) return;
    if (validMonitor(mh) == null) return;
    if (xpos != null) xpos.* = 0;
    if (ypos != null) ypos.* = 0;
}

pub fn getMonitorWorkareaImpl(mh: ?*gt.GLFWmonitor, xpos: [*c]c_int, ypos: [*c]c_int, width: [*c]c_int, height: [*c]c_int) void {
    if (!st.requireInit()) return;
    const m = validMonitor(mh) orelse return;
    if (xpos != null) xpos.* = 0;
    if (ypos != null) ypos.* = 0;
    if (width != null) width.* = m.currentMode.width;
    if (height != null) height.* = m.currentMode.height;
}

pub fn getMonitorPhysicalSizeImpl(mh: ?*gt.GLFWmonitor, widthMM: [*c]c_int, heightMM: [*c]c_int) void {
    if (!st.requireInit()) return;
    const m = validMonitor(mh) orelse return;
    if (widthMM != null) widthMM.* = m.widthMM;
    if (heightMM != null) heightMM.* = m.heightMM;
}

pub fn getMonitorContentScaleImpl(mh: ?*gt.GLFWmonitor, xscale: [*c]f32, yscale: [*c]f32) void {
    if (!st.requireInit()) return;
    if (validMonitor(mh) == null) return;
    if (xscale != null) xscale.* = 1.0;
    if (yscale != null) yscale.* = 1.0;
}

pub fn getMonitorNameImpl(mh: ?*gt.GLFWmonitor) [*c]const u8 {
    if (!st.requireInit()) return null;
    const m = validMonitor(mh) orelse return null;
    return @ptrCast(&m.name);
}

pub fn setMonitorCallbackImpl(cb: gt.GLFWmonitorfun) gt.GLFWmonitorfun {
    if (!st.requireInit()) return null;
    const old = st.G.monitor_callback;
    st.G.monitor_callback = cb;
    return old;
}

pub fn getMonitorUserPointerImpl(mh: ?*gt.GLFWmonitor) ?*anyopaque {
    if (!st.requireInit()) return null;
    const m = validMonitor(mh) orelse return null;
    return m.userPointer;
}

pub fn setMonitorUserPointerImpl(mh: ?*gt.GLFWmonitor, ptr: ?*anyopaque) void {
    if (!st.requireInit()) return;
    const m = validMonitor(mh) orelse return;
    m.userPointer = ptr;
}

pub fn getVideoModeImpl(mh: ?*gt.GLFWmonitor) [*c]const gt.GLFWvidmode {
    if (!st.requireInit()) return null;
    const m = validMonitor(mh) orelse return null;
    if (m.currentMode.refreshRate <= 0) m.currentMode.refreshRate = 60;
    return &m.currentMode;
}

pub fn getVideoModesImpl(mh: ?*gt.GLFWmonitor, count: [*c]c_int) [*c]const gt.GLFWvidmode {
    if (!st.requireInit()) return null;
    const m = validMonitor(mh) orelse return null;
    if (count != null) count.* = 1;
    m.modes[0] = m.currentMode;
    return &m.modes;
}

pub fn setGammaRampImpl(mh: ?*gt.GLFWmonitor, ramp: [*c]const gt.GLFWgammaramp) void {
    if (!st.requireInit()) return;
    const m = validMonitor(mh) orelse return;
    if (ramp == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Gamma ramp must not be NULL");
        return;
    }
    const r = ramp.*;
    const size: usize = r.size;
    if (size == 0 or r.red == null or r.green == null or r.blue == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid gamma ramp");
        return;
    }

    for (0..256) |i| {
        const src_idx: usize = if (size == 256) i else @intCast(@divTrunc(@as(u64, i) * @as(u64, @intCast(size - 1)), @as(u64, 255)));
        m.curR[i] = r.red[src_idx];
        m.curG[i] = r.green[src_idx];
        m.curB[i] = r.blue[src_idx];
    }
    initRampPointers(m);
}

pub fn getGammaRampImpl(mh: ?*gt.GLFWmonitor) [*c]gt.GLFWgammaramp {
    if (!st.requireInit()) return null;
    const m = validMonitor(mh) orelse return null;
    initRampPointers(m);
    return &m.ramp;
}

pub fn setGammaImpl(mh: ?*gt.GLFWmonitor, gamma: f32) void {
    if (!st.requireInit()) return;
    if (validMonitor(mh) == null) return;
    if (std.math.isNan(gamma) or !std.math.isFinite(gamma) or gamma <= 0.0) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid gamma value");
        return;
    }

    var values: [256]u16 = undefined;
    const inv_gamma: f64 = 1.0 / @as(f64, gamma);
    for (0..256) |i| {
        const x: f64 = @as(f64, @floatFromInt(i)) / 255.0;
        var v = std.math.pow(f64, x, inv_gamma) * 65535.0 + 0.5;
        if (v > 65535.0) v = 65535.0;
        if (v < 0.0) v = 0.0;
        values[i] = @intFromFloat(v);
    }

    const ramp = gt.GLFWgammaramp{
        .red = &values,
        .green = &values,
        .blue = &values,
        .size = 256,
    };
    setGammaRampImpl(mh, &ramp);
}

// ---------------------------------------------------------------------------
// Window lifecycle
// ---------------------------------------------------------------------------

fn createNativeWindow(w: *st.Window, wcfg: *const st.WindowConfig) bool {
    const nw = common.abi.h2co3LauncherGetNativeWindow() orelse {
        st.setError(K.GLFW_PLATFORM_ERROR, "H2CO3Launcher: Failed to get window");
        return false;
    };
    _ = c.ANativeWindow_acquire(nw);
    w.native = nw;
    st.G.event_current = w;

    w.decorated = if (wcfg.decorated != 0) K.GLFW_TRUE else K.GLFW_FALSE;
    w.resizable = wcfg.resizable;
    w.autoIconify = wcfg.autoIconify;
    w.floating = wcfg.floating;
    w.focusOnShow = wcfg.focusOnShow;
    w.maximized = K.GLFW_TRUE;
    w.focused = wcfg.focused;
    w.visible = wcfg.visible;
    w.transparent = st.G.hints_fb.transparent;
    w.doublebuffer = st.G.hints_fb.doublebuffer;
    w.minwidth = K.GLFW_DONT_CARE;
    w.minheight = K.GLFW_DONT_CARE;
    w.maxwidth = K.GLFW_DONT_CARE;
    w.maxheight = K.GLFW_DONT_CARE;
    w.numer = K.GLFW_DONT_CARE;
    w.denom = K.GLFW_DONT_CARE;
    w.cursorMode = K.GLFW_CURSOR_NORMAL;
    w.opacity = 1.0;
    w.contentScaleX = 1.0;
    w.contentScaleY = 1.0;

    w.width = st.getWindowWidth(w);
    w.height = st.getWindowHeight(w);
    w.xpos = 0;
    w.ypos = 0;
    w.cursorPosX = @floatFromInt(@divTrunc(w.width, 2));
    w.cursorPosY = @floatFromInt(@divTrunc(w.height, 2));
    w.virtualCursorPosX = w.cursorPosX;
    w.virtualCursorPosY = w.cursorPosY;
    w.lastCursorPosX = w.cursorPosX;
    w.lastCursorPosY = w.cursorPosY;
    w.warpCursorPosX = -1;
    w.warpCursorPosY = -1;

    if (w.title) |t| c.free(t);
    w.title = st.dupCStr(wcfg.title);

    w.videoMode = .{
        .width = w.width,
        .height = w.height,
        .redBits = st.G.hints_fb.redBits,
        .greenBits = st.G.hints_fb.greenBits,
        .blueBits = st.G.hints_fb.blueBits,
        .refreshRate = if (st.G.refreshRate == K.GLFW_DONT_CARE) 60 else st.G.refreshRate,
    };
    return true;
}

fn createPlatformWindow(w: *st.Window, wcfg: *const st.WindowConfig, cfg: *const st.ContextConfig, fb: *const st.FramebufferConfig) bool {
    if (!createNativeWindow(w, wcfg)) return false;

    if (cfg.client != K.GLFW_NO_API) {
        if (cfg.source == K.GLFW_EGL_CONTEXT_API or cfg.source == K.GLFW_NATIVE_CONTEXT_API) {
            if (!egl.initEGL()) return false;
            if (!egl.createContextEGL(w, cfg, fb)) return false;
        } else if (cfg.source == K.GLFW_OSMESA_CONTEXT_API) {
            if (st.envEq("LIBGL_STRING", "Zink") or
                st.envEq("LIBGL_STRING", "Freedreno") or
                st.envEq("LIBGL_STRING", "VirGLRenderer") or
                st.envEq("LIBGL_STRING", "custom_gallium"))
            {
                if (!egl.initEGL()) return false;
            }
            if (!osmesa.initOSMesa()) return false;
            if (!osmesa.createContextOSMesa(w, cfg, fb)) return false;
        }
    }

    if (w.monitor != null) {
        w.visible = K.GLFW_TRUE;
        if (st.G.monitor) |m| m.window = w;
    }
    return true;
}

pub fn createWindowImpl(width: c_int, height: c_int, title: [*c]const u8, monitor_h: ?*gt.GLFWmonitor, share_h: ?*gt.GLFWwindow) ?*gt.GLFWwindow {
    if (!st.requireInit()) return null;
    if (width <= 0 or height <= 0) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid window size");
        return null;
    }

    var wcfg = st.G.hints_window;
    wcfg.width = width;
    wcfg.height = height;
    wcfg.title = if (title != null) title else "";

    var cfg = st.G.hints_context;
    cfg.share = st.fromGlfw(share_h);

    if (!ctxmod.isValidContextConfig(&cfg)) return null;

    const raw = c.calloc(1, @sizeOf(st.Window)) orelse {
        st.setError(K.GLFW_OUT_OF_MEMORY, "Out of memory creating window");
        return null;
    };
    const w: *st.Window = @ptrCast(@alignCast(raw));

    w.width = width;
    w.height = height;
    w.monitor = monitorFromHandleChecked(monitor_h);
    w.ctx.client = cfg.client;
    w.ctx.source = cfg.source;

    if (!createPlatformWindow(w, &wcfg, &cfg, &st.G.hints_fb)) {
        destroyWindowInternal(w);
        return null;
    }

    if (cfg.client != K.GLFW_NO_API) {
        if (!ctxmod.refreshContextAttribs(w, &cfg)) {
            destroyWindowInternal(w);
            return null;
        }
    }

    w.next = st.G.windows_head;
    w.prev = null;
    if (w.next) |head| head.prev = w;
    st.G.windows_head = w;
    st.G.event_current = w;

    if (w.monitor) |m| {
        m.window = w;
        m.currentMode.width = w.width;
        m.currentMode.height = w.height;
        m.modes[0] = m.currentMode;
    }

    if (w.visible != 0 and w.monitor == null) showWindowImpl(st.toGlfw(w));
    if (w.focused != 0 and w.monitor == null) focusWindowImpl(st.toGlfw(w));

    return st.toGlfw(w);
}

fn monitorFromHandleChecked(mh: ?*gt.GLFWmonitor) ?*st.Monitor {
    return validMonitor(mh);
}

pub fn destroyWindowInternal(w: *st.Window) void {
    // Unlink from doubly-linked list.
    if (w.prev) |p| {
        p.next = w.next;
    } else if (st.G.windows_head == w) {
        st.G.windows_head = w.next;
    }
    if (w.next) |n| n.prev = w.prev;
    w.next = null;
    w.prev = null;

    if (st.G.event_current == w) st.G.event_current = st.G.windows_head;
    if (st.G.disabled_cursor_window == w) st.G.disabled_cursor_window = null;
    if (w.monitor) |m| {
        if (m.window == w) m.window = null;
        w.monitor = null;
    }

    if (st.getCurrentWindow() == w) {
        if (w.ctx.makeCurrent) |mc| mc(null);
        st.setCurrentWindow(null);
    }

    w.callbacks = .{};

    if (w.ctx.destroy) |destroy_fn| {
        destroy_fn(w);
        w.ctx.destroy = null;
    }

    if (w.native) |nw| {
        c.ANativeWindow_release(nw);
        w.native = null;
    }

    if (w.title) |t| {
        c.free(t);
        w.title = null;
    }

    c.free(w);
}

pub fn destroyWindowImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    const w = st.fromGlfw(wh) orelse return;
    destroyWindowInternal(w);
}

fn validWindow(wh: ?*gt.GLFWwindow) ?*st.Window {
    const w = st.fromGlfw(wh) orelse return null;
    if (!st.containsWindow(w)) return null;
    return w;
}

pub fn windowShouldCloseImpl(wh: ?*gt.GLFWwindow) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    const w = validWindow(wh) orelse return K.GLFW_FALSE;
    return w.shouldClose;
}

pub fn setWindowShouldCloseImpl(wh: ?*gt.GLFWwindow, value: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    w.shouldClose = if (value != 0) K.GLFW_TRUE else K.GLFW_FALSE;
}

pub fn setWindowTitleImpl(wh: ?*gt.GLFWwindow, title: [*c]const u8) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (title == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Window title must not be NULL");
        return;
    }
    const copy = st.dupCStr(title);
    if (copy == null) {
        st.setError(K.GLFW_OUT_OF_MEMORY, "Out of memory");
        return;
    }
    if (w.title) |old| c.free(old);
    w.title = copy;
}

pub fn setWindowIconImpl(wh: ?*gt.GLFWwindow, count: c_int, images: [*c]const gt.GLFWimage) void {
    _ = images;
    if (!st.requireInit()) return;
    _ = validWindow(wh) orelse return;
    if (count < 0) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid image count");
        return;
    }
}

pub fn getWindowPosImpl(wh: ?*gt.GLFWwindow, xpos: [*c]c_int, ypos: [*c]c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (xpos != null) xpos.* = w.xpos;
    if (ypos != null) ypos.* = w.ypos;
}

pub fn setWindowPosImpl(wh: ?*gt.GLFWwindow, xpos: c_int, ypos: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    w.xpos = xpos;
    w.ypos = ypos;
}

pub fn getWindowSizeImpl(wh: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (width != null) width.* = st.getWindowWidth(w);
    if (height != null) height.* = st.getWindowHeight(w);
}

fn updateMonitorModeSize(m: *st.Monitor, width: c_int, height: c_int) void {
    m.currentMode.width = width;
    m.currentMode.height = height;
    m.modes[0] = m.currentMode;
}

pub fn setWindowSizeImpl(wh: ?*gt.GLFWwindow, width: c_int, height: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (width <= 0 or height <= 0) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid window size");
        return;
    }
    w.width = width;
    w.height = height;
    w.videoMode.width = width;
    w.videoMode.height = height;
    if (w.monitor) |m| {
        updateMonitorModeSize(m, width, height);
    } else if (st.G.monitor) |m| {
        updateMonitorModeSize(m, width, height);
    }
}

pub fn setWindowSizeLimitsImpl(wh: ?*gt.GLFWwindow, minwidth: c_int, minheight: c_int, maxwidth: c_int, maxheight: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;

    if (minwidth != K.GLFW_DONT_CARE and minheight != K.GLFW_DONT_CARE and (minwidth < 0 or minheight < 0)) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid window minimum size");
        return;
    }
    if (maxwidth != K.GLFW_DONT_CARE and maxheight != K.GLFW_DONT_CARE and (maxwidth < 0 or maxheight < 0)) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid window maximum size");
        return;
    }
    if (maxwidth != K.GLFW_DONT_CARE and minwidth != K.GLFW_DONT_CARE and maxwidth < minwidth) {
        st.setError(K.GLFW_INVALID_VALUE, "Maximum window width smaller than minimum");
        return;
    }
    if (maxheight != K.GLFW_DONT_CARE and minheight != K.GLFW_DONT_CARE and maxheight < minheight) {
        st.setError(K.GLFW_INVALID_VALUE, "Maximum window height smaller than minimum");
        return;
    }

    w.minwidth = minwidth;
    w.minheight = minheight;
    w.maxwidth = maxwidth;
    w.maxheight = maxheight;
}

pub fn setWindowAspectRatioImpl(wh: ?*gt.GLFWwindow, numer: c_int, denom: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if ((numer != K.GLFW_DONT_CARE and numer <= 0) or (denom != K.GLFW_DONT_CARE and denom <= 0)) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid window aspect ratio");
        return;
    }
    w.numer = numer;
    w.denom = denom;
}

pub fn getFramebufferSizeImpl(wh: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    const ww = st.getWindowWidth(w);
    const whh = st.getWindowHeight(w);
    w.width = ww;
    w.height = whh;
    if (width != null) width.* = ww;
    if (height != null) height.* = whh;
}

pub fn getWindowFrameSizeImpl(wh: ?*gt.GLFWwindow, left: [*c]c_int, top: [*c]c_int, right: [*c]c_int, bottom: [*c]c_int) void {
    if (!st.requireInit()) return;
    _ = validWindow(wh) orelse return;
    if (left != null) left.* = 0;
    if (top != null) top.* = 0;
    if (right != null) right.* = 0;
    if (bottom != null) bottom.* = 0;
}

pub fn getWindowContentScaleImpl(wh: ?*gt.GLFWwindow, xscale: [*c]f32, yscale: [*c]f32) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (xscale != null) xscale.* = w.contentScaleX;
    if (yscale != null) yscale.* = w.contentScaleY;
}

pub fn getWindowOpacityImpl(wh: ?*gt.GLFWwindow) f32 {
    if (!st.requireInit()) return 1.0;
    const w = validWindow(wh) orelse return 1.0;
    return w.opacity;
}

pub fn setWindowOpacityImpl(wh: ?*gt.GLFWwindow, opacity: f32) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (std.math.isNan(opacity) or opacity < 0.0 or opacity > 1.0) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid window opacity");
        return;
    }
    w.opacity = opacity;
}

pub fn iconifyWindowImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (w.iconified != 0) return;
    w.iconified = K.GLFW_TRUE;
    w.focused = K.GLFW_FALSE;
    if (w.callbacks.iconify) |cb| cb(st.toGlfw(w), K.GLFW_TRUE);
}

pub fn restoreWindowImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    const was_iconified = w.iconified != 0;
    const was_maximized = w.maximized != 0;
    w.iconified = K.GLFW_FALSE;
    w.maximized = K.GLFW_FALSE;
    if (was_iconified) {
        if (w.callbacks.iconify) |cb| cb(st.toGlfw(w), K.GLFW_FALSE);
    }
    if (was_maximized) {
        if (w.callbacks.maximize) |cb| cb(st.toGlfw(w), K.GLFW_FALSE);
    }
}

pub fn maximizeWindowImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (w.maximized != 0) return;
    w.maximized = K.GLFW_TRUE;
    w.iconified = K.GLFW_FALSE;
    if (w.callbacks.maximize) |cb| cb(st.toGlfw(w), K.GLFW_TRUE);
}

pub fn showWindowImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    w.visible = K.GLFW_TRUE;
    w.iconified = K.GLFW_FALSE;
    if (w.focusOnShow != 0) w.focused = K.GLFW_TRUE;
}

pub fn hideWindowImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    w.visible = K.GLFW_FALSE;
    w.focused = K.GLFW_FALSE;
}

pub fn focusWindowImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    w.focused = K.GLFW_TRUE;
    w.iconified = K.GLFW_FALSE;
}

pub fn requestWindowAttentionImpl(wh: ?*gt.GLFWwindow) void {
    if (!st.requireInit()) return;
    _ = validWindow(wh) orelse return;
}

pub fn getWindowMonitorImpl(wh: ?*gt.GLFWwindow) ?*gt.GLFWmonitor {
    if (!st.requireInit()) return null;
    const w = validWindow(wh) orelse return null;
    return st.monitorToGlfw(w.monitor);
}

pub fn setWindowMonitorImpl(wh: ?*gt.GLFWwindow, mh: ?*gt.GLFWmonitor, xpos: c_int, ypos: c_int, width: c_int, height: c_int, refresh_rate: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (width <= 0 or height <= 0) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid window size");
        return;
    }
    if (refresh_rate < 0 and refresh_rate != K.GLFW_DONT_CARE) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid refresh rate");
        return;
    }

    const new_mon = monitorFromHandleChecked(mh);
    if (mh != null and new_mon == null) return;

    if (w.monitor) |old_m| {
        if (old_m.window == w) old_m.window = null;
    }
    w.monitor = new_mon;
    w.xpos = xpos;
    w.ypos = ypos;
    w.width = width;
    w.height = height;
    w.videoMode.width = width;
    w.videoMode.height = height;
    if (refresh_rate != K.GLFW_DONT_CARE) w.videoMode.refreshRate = refresh_rate;

    if (new_mon) |m| {
        m.window = w;
        m.currentMode.width = width;
        m.currentMode.height = height;
        if (refresh_rate != K.GLFW_DONT_CARE) m.currentMode.refreshRate = refresh_rate;
        if (m.currentMode.refreshRate <= 0) m.currentMode.refreshRate = 60;
        m.modes[0] = m.currentMode;
    }
}

pub fn getWindowAttribImpl(wh: ?*gt.GLFWwindow, attrib: c_int) c_int {
    if (!st.requireInit()) return 0;
    const w = validWindow(wh) orelse return 0;
    switch (attrib) {
        K.GLFW_FOCUSED => return w.focused,
        K.GLFW_ICONIFIED => return w.iconified,
        K.GLFW_RESIZABLE => return w.resizable,
        K.GLFW_VISIBLE => return w.visible,
        K.GLFW_DECORATED => return w.decorated,
        K.GLFW_AUTO_ICONIFY => return w.autoIconify,
        K.GLFW_FLOATING => return w.floating,
        K.GLFW_MAXIMIZED => return w.maximized,
        K.GLFW_CENTER_CURSOR => return K.GLFW_TRUE,
        K.GLFW_TRANSPARENT_FRAMEBUFFER => return w.transparent,
        K.GLFW_HOVERED => return w.hovered,
        K.GLFW_FOCUS_ON_SHOW => return w.focusOnShow,
        K.GLFW_DOUBLEBUFFER => return w.doublebuffer,
        K.GLFW_CLIENT_API => return w.ctx.client,
        K.GLFW_CONTEXT_VERSION_MAJOR => return w.ctx.major,
        K.GLFW_CONTEXT_VERSION_MINOR => return w.ctx.minor,
        K.GLFW_CONTEXT_REVISION => return w.ctx.revision,
        K.GLFW_CONTEXT_ROBUSTNESS => return w.ctx.robustness,
        K.GLFW_OPENGL_FORWARD_COMPAT => return w.ctx.forward,
        K.GLFW_OPENGL_DEBUG_CONTEXT => return w.ctx.debug,
        K.GLFW_OPENGL_PROFILE => return w.ctx.profile,
        K.GLFW_CONTEXT_RELEASE_BEHAVIOR => return w.ctx.release,
        K.GLFW_CONTEXT_NO_ERROR => return w.ctx.noerror,
        K.GLFW_CONTEXT_CREATION_API => return w.ctx.source,
        else => {
            st.setError(K.GLFW_INVALID_ENUM, "Invalid window attribute");
            return 0;
        },
    }
}

pub fn setWindowAttribImpl(wh: ?*gt.GLFWwindow, attrib: c_int, value: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    const b = if (value != 0) K.GLFW_TRUE else K.GLFW_FALSE;
    switch (attrib) {
        K.GLFW_FOCUSED => w.focused = b,
        K.GLFW_RESIZABLE => w.resizable = b,
        K.GLFW_DECORATED => w.decorated = b,
        K.GLFW_FLOATING => w.floating = b,
        K.GLFW_AUTO_ICONIFY => w.autoIconify = b,
        K.GLFW_FOCUS_ON_SHOW => w.focusOnShow = b,
        else => st.setError(K.GLFW_INVALID_ENUM, "Invalid window attribute"),
    }
}

pub fn getWindowUserPointerImpl(wh: ?*gt.GLFWwindow) ?*anyopaque {
    if (!st.requireInit()) return null;
    const w = validWindow(wh) orelse return null;
    return w.userPointer;
}

pub fn setWindowUserPointerImpl(wh: ?*gt.GLFWwindow, ptr: ?*anyopaque) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    w.userPointer = ptr;
}

pub fn setCallback(comptime field: []const u8, wh: ?*gt.GLFWwindow, cb: anytype) @TypeOf(cb) {
    if (!st.requireInit()) return null;
    const w = validWindow(wh) orelse return null;
    const old = @field(w.callbacks, field);
    @field(w.callbacks, field) = cb;
    return old;
}

// ---------------------------------------------------------------------------
// Cursors
// ---------------------------------------------------------------------------

fn destroyCursorInternal(cr: *st.Cursor) void {
    var w = st.G.windows_head;
    while (w) |win| : (w = win.next) {
        if (win.cursor == cr) win.cursor = null;
    }

    if (cr.prev) |p| {
        p.next = cr.next;
    } else if (st.G.cursors_head == cr) {
        st.G.cursors_head = cr.next;
    }
    if (cr.next) |n| n.prev = cr.prev;
    cr.next = null;
    cr.prev = null;

    if (cr.pixels) |px| {
        c.free(@ptrCast(px));
        cr.pixels = null;
    }
    c.free(cr);
}

pub fn createCursorImpl(image: [*c]const gt.GLFWimage, xhot: c_int, yhot: c_int) ?*gt.GLFWcursor {
    if (!st.requireInit()) return null;
    if (image == null or image.*.pixels == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid cursor image");
        return null;
    }
    const img = image.*;
    if (img.width <= 0 or img.height <= 0 or xhot < 0 or yhot < 0 or xhot >= img.width or yhot >= img.height) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid cursor dimensions or hotspot");
        return null;
    }

    const raw = c.calloc(1, @sizeOf(st.Cursor)) orelse {
        st.setError(K.GLFW_OUT_OF_MEMORY, "Out of memory");
        return null;
    };
    const cr: *st.Cursor = @ptrCast(@alignCast(raw));
    cr.width = img.width;
    cr.height = img.height;
    cr.xhot = xhot;
    cr.yhot = yhot;

    const wu: usize = @intCast(img.width);
    const hu: usize = @intCast(img.height);
    const m1 = @mulWithOverflow(wu, hu);
    const m2 = @mulWithOverflow(m1[0], @as(usize, 4));
    if (m1[1] != 0 or m2[1] != 0) {
        c.free(cr);
        st.setError(K.GLFW_INVALID_VALUE, "Cursor image size overflow");
        return null;
    }

    const px = c.malloc(m2[0]) orelse {
        c.free(cr);
        st.setError(K.GLFW_OUT_OF_MEMORY, "Out of memory");
        return null;
    };
    const dst: [*]u8 = @ptrCast(px);
    const src: [*]const u8 = @ptrCast(img.pixels);
    @memcpy(dst[0..m2[0]], src[0..m2[0]]);
    cr.pixels = dst;

    cr.next = st.G.cursors_head;
    cr.prev = null;
    if (cr.next) |head| head.prev = cr;
    st.G.cursors_head = cr;
    return st.cursorToGlfw(cr);
}

pub fn createStandardCursorImpl(shape: c_int) ?*gt.GLFWcursor {
    if (!st.requireInit()) return null;
    if (shape < K.GLFW_ARROW_CURSOR or shape > K.GLFW_VRESIZE_CURSOR) {
        st.setError(K.GLFW_INVALID_ENUM, "Invalid standard cursor shape");
        return null;
    }
    const raw = c.calloc(1, @sizeOf(st.Cursor)) orelse {
        st.setError(K.GLFW_OUT_OF_MEMORY, "Out of memory");
        return null;
    };
    const cr: *st.Cursor = @ptrCast(@alignCast(raw));
    cr.shape = shape;

    cr.next = st.G.cursors_head;
    cr.prev = null;
    if (cr.next) |head| head.prev = cr;
    st.G.cursors_head = cr;
    return st.cursorToGlfw(cr);
}

pub fn destroyCursorImpl(ch: ?*gt.GLFWcursor) void {
    if (!st.requireInit()) return;
    const cr = st.cursorFromGlfw(ch) orelse return;
    // Verify membership in the live cursor list before unlinking.
    var it = st.G.cursors_head;
    var found = false;
    while (it) |node| : (it = node.next) {
        if (node == cr) {
            found = true;
            break;
        }
    }
    if (!found) return;
    destroyCursorInternal(cr);
}

pub fn destroyAllCursorsInternal() void {
    while (st.G.cursors_head) |head| {
        destroyCursorInternal(head);
    }
}

pub fn setCursorImpl(wh: ?*gt.GLFWwindow, ch: ?*gt.GLFWcursor) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    w.cursor = if (ch != null) st.cursorFromGlfw(ch) else null;
}

// ---------------------------------------------------------------------------
// Input modes, key/mouse queries, cursor position
// ---------------------------------------------------------------------------

pub fn getInputModeImpl(wh: ?*gt.GLFWwindow, mode: c_int) c_int {
    if (!st.requireInit()) return 0;
    const w = validWindow(wh) orelse return 0;
    switch (mode) {
        K.GLFW_CURSOR => return w.cursorMode,
        K.GLFW_STICKY_KEYS => return w.stickyKeys,
        K.GLFW_STICKY_MOUSE_BUTTONS => return w.stickyMouseButtons,
        K.GLFW_LOCK_KEY_MODS => return w.lockKeyMods,
        K.GLFW_RAW_MOUSE_MOTION => return w.rawMouseMotion,
        else => {
            st.setError(K.GLFW_INVALID_ENUM, "Invalid input mode");
            return 0;
        },
    }
}

pub fn setInputModeImpl(wh: ?*gt.GLFWwindow, mode: c_int, value: c_int) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    switch (mode) {
        K.GLFW_CURSOR => {
            if (value != K.GLFW_CURSOR_NORMAL and value != K.GLFW_CURSOR_HIDDEN and value != K.GLFW_CURSOR_DISABLED) {
                st.setError(K.GLFW_INVALID_ENUM, "Invalid cursor mode");
                return;
            }
            if (w.cursorMode == value) return;

            if (value == K.GLFW_CURSOR_DISABLED) {
                st.G.disabled_cursor_window = w;
                st.G.restore_cursor_x = w.cursorPosX;
                st.G.restore_cursor_y = w.cursorPosY;
                w.cursorMode = K.GLFW_CURSOR_DISABLED;
                common.abi.h2co3LauncherSetCursorMode(common.abi.CursorDisabled);
            } else {
                if (st.G.disabled_cursor_window == w) {
                    st.G.disabled_cursor_window = null;
                    w.virtualCursorPosX = st.G.restore_cursor_x;
                    w.virtualCursorPosY = st.G.restore_cursor_y;
                    w.cursorPosX = st.G.restore_cursor_x;
                    w.cursorPosY = st.G.restore_cursor_y;
                }
                w.cursorMode = value;
                common.abi.h2co3LauncherSetCursorMode(common.abi.CursorEnabled);
            }
        },
        K.GLFW_STICKY_KEYS => {
            if (value != K.GLFW_TRUE and value != K.GLFW_FALSE) {
                st.setError(K.GLFW_INVALID_VALUE, "Invalid sticky keys value");
                return;
            }
            if (value == K.GLFW_FALSE) {
                for (&w.keys) |*k| {
                    if (k.* == st._GLFW_STICK) k.* = @intCast(K.GLFW_RELEASE);
                }
            }
            w.stickyKeys = value;
        },
        K.GLFW_STICKY_MOUSE_BUTTONS => {
            if (value != K.GLFW_TRUE and value != K.GLFW_FALSE) {
                st.setError(K.GLFW_INVALID_VALUE, "Invalid sticky mouse buttons value");
                return;
            }
            if (value == K.GLFW_FALSE) {
                for (&w.mouseButtons) |*b| {
                    if (b.* == st._GLFW_STICK) b.* = @intCast(K.GLFW_RELEASE);
                }
            }
            w.stickyMouseButtons = value;
        },
        K.GLFW_LOCK_KEY_MODS => {
            if (value != K.GLFW_TRUE and value != K.GLFW_FALSE) {
                st.setError(K.GLFW_INVALID_VALUE, "Invalid lock key mods value");
                return;
            }
            w.lockKeyMods = value;
        },
        K.GLFW_RAW_MOUSE_MOTION => {
            if (value == K.GLFW_TRUE) {
                st.setError(K.GLFW_PLATFORM_ERROR, "Raw mouse motion is not supported on this platform");
            }
        },
        else => st.setError(K.GLFW_INVALID_ENUM, "Invalid input mode"),
    }
}

pub fn rawMouseMotionSupportedImpl() c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    return K.GLFW_FALSE;
}

pub fn getKeyImpl(wh: ?*gt.GLFWwindow, key: c_int) c_int {
    if (!st.requireInit()) return K.GLFW_RELEASE;
    const w = validWindow(wh) orelse return K.GLFW_RELEASE;
    if (key < K.GLFW_KEY_SPACE or key > st.GLFW_KEY_LAST) {
        st.setErrorFmt(K.GLFW_INVALID_ENUM, "Invalid key {d}", .{key});
        return K.GLFW_RELEASE;
    }
    const idx: usize = @intCast(key);
    if (w.keys[idx] == st._GLFW_STICK) {
        w.keys[idx] = @intCast(K.GLFW_RELEASE);
        return K.GLFW_PRESS;
    }
    return w.keys[idx];
}

pub fn getMouseButtonImpl(wh: ?*gt.GLFWwindow, button: c_int) c_int {
    if (!st.requireInit()) return K.GLFW_RELEASE;
    const w = validWindow(wh) orelse return K.GLFW_RELEASE;
    if (button < 0 or button > st.GLFW_MOUSE_BUTTON_LAST) {
        st.setErrorFmt(K.GLFW_INVALID_ENUM, "Invalid mouse button {d}", .{button});
        return K.GLFW_RELEASE;
    }
    const idx: usize = @intCast(button);
    if (w.mouseButtons[idx] == st._GLFW_STICK) {
        w.mouseButtons[idx] = @intCast(K.GLFW_RELEASE);
        return K.GLFW_PRESS;
    }
    return w.mouseButtons[idx];
}

pub fn getCursorPosImpl(wh: ?*gt.GLFWwindow, xpos: [*c]f64, ypos: [*c]f64) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (w.cursorMode == K.GLFW_CURSOR_DISABLED) {
        if (xpos != null) xpos.* = w.virtualCursorPosX;
        if (ypos != null) ypos.* = w.virtualCursorPosY;
    } else {
        if (xpos != null) xpos.* = w.cursorPosX;
        if (ypos != null) ypos.* = w.cursorPosY;
    }
}

pub fn setCursorPosImpl(wh: ?*gt.GLFWwindow, xpos: f64, ypos: f64) void {
    if (!st.requireInit()) return;
    const w = validWindow(wh) orelse return;
    if (std.math.isNan(xpos) or std.math.isNan(ypos) or !std.math.isFinite(xpos) or !std.math.isFinite(ypos)) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid cursor position");
        return;
    }
    w.virtualCursorPosX = xpos;
    w.virtualCursorPosY = ypos;
    w.cursorPosX = xpos;
    w.cursorPosY = ypos;
    if (w.cursorMode != K.GLFW_CURSOR_DISABLED) {
        const cx = std.math.clamp(xpos, -1000000.0, 1000000.0);
        const cy = std.math.clamp(ypos, -1000000.0, 1000000.0);
        w.warpCursorPosX = @intFromFloat(cx);
        w.warpCursorPosY = @intFromFloat(cy);
    }
}

pub fn getClipboardStringImpl(wh: ?*gt.GLFWwindow) [*c]const u8 {
    if (!st.requireInit()) return null;
    _ = wh;
    return common.abi.h2co3LauncherGetPrimaryClipString();
}

pub fn setClipboardStringImpl(wh: ?*gt.GLFWwindow, str: [*c]const u8) void {
    if (!st.requireInit()) return;
    _ = wh;
    if (str == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Clipboard string must not be NULL");
        return;
    }
    common.abi.h2co3LauncherSetPrimaryClipString(str);
}

// ---------------------------------------------------------------------------
// Joysticks & gamepads (no hardware present on this backend)
// ---------------------------------------------------------------------------

var joystick_user_pointers: [16]?*anyopaque = @splat(null);

fn validJoystick(jid: c_int) bool {
    if (jid < 0 or jid > st.GLFW_JOYSTICK_LAST) {
        st.setErrorFmt(K.GLFW_INVALID_ENUM, "Invalid joystick ID {d}", .{jid});
        return false;
    }
    return true;
}

pub fn joystickPresentImpl(jid: c_int) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    if (!validJoystick(jid)) return K.GLFW_FALSE;
    return K.GLFW_FALSE;
}

pub fn getJoystickAxesImpl(jid: c_int, count: [*c]c_int) [*c]const f32 {
    if (!st.requireInit()) return null;
    if (!validJoystick(jid)) return null;
    if (count != null) count.* = 0;
    return null;
}

pub fn getJoystickButtonsImpl(jid: c_int, count: [*c]c_int) [*c]const u8 {
    if (!st.requireInit()) return null;
    if (!validJoystick(jid)) return null;
    if (count != null) count.* = 0;
    return null;
}

pub fn getJoystickHatsImpl(jid: c_int, count: [*c]c_int) [*c]const u8 {
    if (!st.requireInit()) return null;
    if (!validJoystick(jid)) return null;
    if (count != null) count.* = 0;
    return null;
}

pub fn getJoystickNameImpl(jid: c_int) [*c]const u8 {
    if (!st.requireInit()) return null;
    if (!validJoystick(jid)) return null;
    return null;
}

pub fn getJoystickGUIDImpl(jid: c_int) [*c]const u8 {
    if (!st.requireInit()) return null;
    if (!validJoystick(jid)) return null;
    return null;
}

pub fn getJoystickUserPointerImpl(jid: c_int) ?*anyopaque {
    if (!st.requireInit()) return null;
    if (!validJoystick(jid)) return null;
    return joystick_user_pointers[@intCast(jid)];
}

pub fn setJoystickUserPointerImpl(jid: c_int, ptr: ?*anyopaque) void {
    if (!st.requireInit()) return;
    if (!validJoystick(jid)) return;
    joystick_user_pointers[@intCast(jid)] = ptr;
}

pub fn joystickIsGamepadImpl(jid: c_int) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    if (!validJoystick(jid)) return K.GLFW_FALSE;
    return K.GLFW_FALSE;
}

pub fn getGamepadNameImpl(jid: c_int) [*c]const u8 {
    if (!st.requireInit()) return null;
    if (!validJoystick(jid)) return null;
    return null;
}

pub fn getGamepadStateImpl(jid: c_int, state: [*c]gt.GLFWgamepadstate) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    if (!validJoystick(jid)) return K.GLFW_FALSE;
    if (state != null) state.* = std.mem.zeroes(gt.GLFWgamepadstate);
    return K.GLFW_FALSE;
}

pub fn setJoystickCallbackImpl(cb: gt.GLFWjoystickfun) gt.GLFWjoystickfun {
    if (!st.requireInit()) return null;
    const old = st.G.joystick_callback;
    st.G.joystick_callback = cb;
    return old;
}

pub fn updateGamepadMappingsImpl(str: [*c]const u8) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    if (str == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Gamepad mapping string must not be NULL");
        return K.GLFW_FALSE;
    }
    return K.GLFW_TRUE;
}
