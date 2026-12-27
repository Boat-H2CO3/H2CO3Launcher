//! H2CO3Launcher GLFW 3.3 backend in pure Zig 0.17.1.
//! Exports the exact 146-symbol C ABI surface expected by H2CO3Launcher / LWJGL.
const std = @import("std");
const st = @import("state.zig");
const c = st.c;
const K = st.K;
const gt = st.gt;
const common = st.common;
const vk = @import("vk");

const keys = @import("keys.zig");
const egl = @import("egl.zig");
const osmesa = @import("osmesa.zig");
const ctxmod = @import("context.zig");
const vulkan = @import("vulkan.zig");
const window = @import("window.zig");

const version_string: [:0]const u8 = "3.3.5 H2CO3Launcher EGL OSMesa clock_gettime evdev";

// ---------------------------------------------------------------------------
// Init, terminate, version, error, timer, hints, allocator
// ---------------------------------------------------------------------------

export fn glfwInit() callconv(.c) c_int {
    if (st.G.initialized) return K.GLFW_TRUE;
    st.ensureSync();

    st.G.initialized = true;
    st.G.timer_freq = 1_000_000_000;
    st.G.timer_offset = st.timerNowTicks();
    window.initDefaultHintsInternal();

    if (!window.createMonitorInternal()) {
        st.G = .{};
        return K.GLFW_FALSE;
    }

    st.setCurrentWindow(null);
    return K.GLFW_TRUE;
}

export fn glfwTerminate() callconv(.c) void {
    if (!st.G.initialized) return;

    var it = st.G.windows_head;
    while (it) |w| : (it = w.next) {
        w.callbacks = .{};
    }
    st.G.monitor_callback = null;
    st.G.joystick_callback = null;

    while (st.G.windows_head) |head| {
        window.destroyWindowInternal(head);
    }
    window.destroyAllCursorsInternal();

    if (st.G.monitor) |m| {
        st.G.monitor = null;
        st.G.monitors_cache = .{null};
        c.free(m);
    }

    vulkan.terminateVulkan();
    osmesa.terminateOSMesa();
    egl.terminateEGL();

    // Preserve process-lifetime init hints (window.init_hints) and TLS/mutex primitives.
    st.G = .{};
    st.setCurrentWindow(null);
}

export fn glfwGetVersion(major: [*c]c_int, minor: [*c]c_int, rev: [*c]c_int) callconv(.c) void {
    if (major != null) major.* = K.GLFW_VERSION_MAJOR;
    if (minor != null) minor.* = K.GLFW_VERSION_MINOR;
    if (rev != null) rev.* = K.GLFW_VERSION_REVISION;
}

export fn glfwGetVersionString() callconv(.c) [*c]const u8 {
    return version_string.ptr;
}

export fn glfwGetError(description: [*c][*c]const u8) callconv(.c) c_int {
    return st.consumeError(description);
}

export fn glfwSetErrorCallback(cb: gt.GLFWerrorfun) callconv(.c) gt.GLFWerrorfun {
    const old = st.error_cb;
    st.error_cb = cb;
    return old;
}

export fn glfwGetTime() callconv(.c) f64 {
    const val = st.timerNowTicks();
    const off = st.G.timer_offset;
    const diff: i64 = @as(i64, @intCast(val)) -% @as(i64, @intCast(off));
    return @as(f64, @floatFromInt(diff)) / @as(f64, @floatFromInt(st.G.timer_freq));
}

export fn glfwSetTime(time: f64) callconv(.c) void {
    if (std.math.isNan(time) or !std.math.isFinite(time)) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid time value");
        return;
    }
    const scaled = time * @as(f64, @floatFromInt(st.G.timer_freq));
    if (scaled > 9.0e18 or scaled < -9.0e18) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid time value");
        return;
    }
    const offset_ticks: i64 = @intFromFloat(scaled);
    st.G.timer_offset = st.timerNowTicks() -% @as(u64, @bitCast(offset_ticks));
}

export fn glfwGetTimerValue() callconv(.c) u64 {
    return st.timerNowTicks();
}

export fn glfwGetTimerFrequency() callconv(.c) u64 {
    return st.G.timer_freq;
}

export fn glfwInitHint(hint: c_int, value: c_int) callconv(.c) void {
    window.setInitHint(hint, value);
}

export fn glfwInitAllocator(allocator: [*c]const gt.GLFWallocator) callconv(.c) void {
    window.setInitAllocator(allocator);
}

// ---------------------------------------------------------------------------
// Platform
// ---------------------------------------------------------------------------

export fn glfwGetPlatform() callconv(.c) c_int {
    return st.GLFW_PLATFORM_X11;
}

export fn glfwPlatformSupported(platform: c_int) callconv(.c) c_int {
    _ = platform;
    return K.GLFW_TRUE;
}

// ---------------------------------------------------------------------------
// Monitor & video mode & gamma
// ---------------------------------------------------------------------------

export fn glfwGetMonitors(count: [*c]c_int) callconv(.c) [*c]?*gt.GLFWmonitor {
    return window.getMonitorsImpl(count);
}

export fn glfwGetPrimaryMonitor() callconv(.c) ?*gt.GLFWmonitor {
    return window.getPrimaryMonitorImpl();
}

export fn glfwGetMonitorPos(monitor: ?*gt.GLFWmonitor, xpos: [*c]c_int, ypos: [*c]c_int) callconv(.c) void {
    window.getMonitorPosImpl(monitor, xpos, ypos);
}

export fn glfwGetMonitorWorkarea(monitor: ?*gt.GLFWmonitor, xpos: [*c]c_int, ypos: [*c]c_int, width: [*c]c_int, height: [*c]c_int) callconv(.c) void {
    window.getMonitorWorkareaImpl(monitor, xpos, ypos, width, height);
}

export fn glfwGetMonitorPhysicalSize(monitor: ?*gt.GLFWmonitor, widthMM: [*c]c_int, heightMM: [*c]c_int) callconv(.c) void {
    window.getMonitorPhysicalSizeImpl(monitor, widthMM, heightMM);
}

export fn glfwGetMonitorContentScale(monitor: ?*gt.GLFWmonitor, xscale: [*c]f32, yscale: [*c]f32) callconv(.c) void {
    window.getMonitorContentScaleImpl(monitor, xscale, yscale);
}

export fn glfwGetMonitorName(monitor: ?*gt.GLFWmonitor) callconv(.c) [*c]const u8 {
    return window.getMonitorNameImpl(monitor);
}

export fn glfwSetMonitorCallback(cb: gt.GLFWmonitorfun) callconv(.c) gt.GLFWmonitorfun {
    return window.setMonitorCallbackImpl(cb);
}

export fn glfwGetVideoMode(monitor: ?*gt.GLFWmonitor) callconv(.c) [*c]const gt.GLFWvidmode {
    return window.getVideoModeImpl(monitor);
}

export fn glfwGetVideoModes(monitor: ?*gt.GLFWmonitor, count: [*c]c_int) callconv(.c) [*c]const gt.GLFWvidmode {
    return window.getVideoModesImpl(monitor, count);
}

export fn glfwGetMonitorUserPointer(monitor: ?*gt.GLFWmonitor) callconv(.c) ?*anyopaque {
    return window.getMonitorUserPointerImpl(monitor);
}

export fn glfwSetMonitorUserPointer(monitor: ?*gt.GLFWmonitor, ptr: ?*anyopaque) callconv(.c) void {
    window.setMonitorUserPointerImpl(monitor, ptr);
}

export fn glfwSetGammaRamp(monitor: ?*gt.GLFWmonitor, ramp: [*c]const gt.GLFWgammaramp) callconv(.c) void {
    window.setGammaRampImpl(monitor, ramp);
}

export fn glfwGetGammaRamp(monitor: ?*gt.GLFWmonitor) callconv(.c) [*c]gt.GLFWgammaramp {
    return window.getGammaRampImpl(monitor);
}

export fn glfwSetGamma(monitor: ?*gt.GLFWmonitor, gamma: f32) callconv(.c) void {
    window.setGammaImpl(monitor, gamma);
}

// ---------------------------------------------------------------------------
// Window lifecycle, attributes, size/pos, monitor attachment
// ---------------------------------------------------------------------------

export fn glfwDefaultWindowHints() callconv(.c) void {
    window.defaultWindowHintsImpl();
}

export fn glfwWindowHint(hint: c_int, value: c_int) callconv(.c) void {
    window.windowHintImpl(hint, value);
}

export fn glfwWindowHintString(hint: c_int, value: [*c]const u8) callconv(.c) void {
    window.windowHintStringImpl(hint, value);
}

export fn glfwCreateWindow(width: c_int, height: c_int, title: [*c]const u8, monitor: ?*gt.GLFWmonitor, share: ?*gt.GLFWwindow) callconv(.c) ?*gt.GLFWwindow {
    return window.createWindowImpl(width, height, title, monitor, share);
}

export fn glfwDestroyWindow(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.destroyWindowImpl(window_h);
}

export fn glfwWindowShouldClose(window_h: ?*gt.GLFWwindow) callconv(.c) c_int {
    return window.windowShouldCloseImpl(window_h);
}

export fn glfwSetWindowShouldClose(window_h: ?*gt.GLFWwindow, value: c_int) callconv(.c) void {
    window.setWindowShouldCloseImpl(window_h, value);
}

export fn glfwSetWindowTitle(window_h: ?*gt.GLFWwindow, title: [*c]const u8) callconv(.c) void {
    window.setWindowTitleImpl(window_h, title);
}

export fn glfwSetWindowIcon(window_h: ?*gt.GLFWwindow, count: c_int, images: [*c]const gt.GLFWimage) callconv(.c) void {
    window.setWindowIconImpl(window_h, count, images);
}

export fn glfwGetWindowPos(window_h: ?*gt.GLFWwindow, xpos: [*c]c_int, ypos: [*c]c_int) callconv(.c) void {
    window.getWindowPosImpl(window_h, xpos, ypos);
}

export fn glfwSetWindowPos(window_h: ?*gt.GLFWwindow, xpos: c_int, ypos: c_int) callconv(.c) void {
    window.setWindowPosImpl(window_h, xpos, ypos);
}

export fn glfwGetWindowSize(window_h: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int) callconv(.c) void {
    window.getWindowSizeImpl(window_h, width, height);
}

export fn glfwSetWindowSize(window_h: ?*gt.GLFWwindow, width: c_int, height: c_int) callconv(.c) void {
    window.setWindowSizeImpl(window_h, width, height);
}

export fn glfwSetWindowSizeLimits(window_h: ?*gt.GLFWwindow, minwidth: c_int, minheight: c_int, maxwidth: c_int, maxheight: c_int) callconv(.c) void {
    window.setWindowSizeLimitsImpl(window_h, minwidth, minheight, maxwidth, maxheight);
}

export fn glfwSetWindowAspectRatio(window_h: ?*gt.GLFWwindow, numer: c_int, denom: c_int) callconv(.c) void {
    window.setWindowAspectRatioImpl(window_h, numer, denom);
}

export fn glfwGetFramebufferSize(window_h: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int) callconv(.c) void {
    window.getFramebufferSizeImpl(window_h, width, height);
}

export fn glfwGetWindowFrameSize(window_h: ?*gt.GLFWwindow, left: [*c]c_int, top: [*c]c_int, right: [*c]c_int, bottom: [*c]c_int) callconv(.c) void {
    window.getWindowFrameSizeImpl(window_h, left, top, right, bottom);
}

export fn glfwGetWindowContentScale(window_h: ?*gt.GLFWwindow, xscale: [*c]f32, yscale: [*c]f32) callconv(.c) void {
    window.getWindowContentScaleImpl(window_h, xscale, yscale);
}

export fn glfwGetWindowOpacity(window_h: ?*gt.GLFWwindow) callconv(.c) f32 {
    return window.getWindowOpacityImpl(window_h);
}

export fn glfwSetWindowOpacity(window_h: ?*gt.GLFWwindow, opacity: f32) callconv(.c) void {
    window.setWindowOpacityImpl(window_h, opacity);
}

export fn glfwIconifyWindow(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.iconifyWindowImpl(window_h);
}

export fn glfwRestoreWindow(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.restoreWindowImpl(window_h);
}

export fn glfwMaximizeWindow(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.maximizeWindowImpl(window_h);
}

export fn glfwShowWindow(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.showWindowImpl(window_h);
}

export fn glfwHideWindow(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.hideWindowImpl(window_h);
}

export fn glfwFocusWindow(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.focusWindowImpl(window_h);
}

export fn glfwRequestWindowAttention(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    window.requestWindowAttentionImpl(window_h);
}

export fn glfwGetWindowMonitor(window_h: ?*gt.GLFWwindow) callconv(.c) ?*gt.GLFWmonitor {
    return window.getWindowMonitorImpl(window_h);
}

export fn glfwSetWindowMonitor(window_h: ?*gt.GLFWwindow, monitor: ?*gt.GLFWmonitor, xpos: c_int, ypos: c_int, width: c_int, height: c_int, refreshRate: c_int) callconv(.c) void {
    window.setWindowMonitorImpl(window_h, monitor, xpos, ypos, width, height, refreshRate);
}

export fn glfwGetWindowAttrib(window_h: ?*gt.GLFWwindow, attrib: c_int) callconv(.c) c_int {
    return window.getWindowAttribImpl(window_h, attrib);
}

export fn glfwSetWindowAttrib(window_h: ?*gt.GLFWwindow, attrib: c_int, value: c_int) callconv(.c) void {
    window.setWindowAttribImpl(window_h, attrib, value);
}

export fn glfwGetWindowUserPointer(window_h: ?*gt.GLFWwindow) callconv(.c) ?*anyopaque {
    return window.getWindowUserPointerImpl(window_h);
}

export fn glfwSetWindowUserPointer(window_h: ?*gt.GLFWwindow, ptr: ?*anyopaque) callconv(.c) void {
    window.setWindowUserPointerImpl(window_h, ptr);
}

export fn glfwSetWindowPosCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowposfun) callconv(.c) gt.GLFWwindowposfun {
    return window.setCallback("pos", window_h, cb);
}

export fn glfwSetWindowSizeCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowsizefun) callconv(.c) gt.GLFWwindowsizefun {
    return window.setCallback("size", window_h, cb);
}

export fn glfwSetWindowCloseCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowclosefun) callconv(.c) gt.GLFWwindowclosefun {
    return window.setCallback("close", window_h, cb);
}

export fn glfwSetWindowRefreshCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowrefreshfun) callconv(.c) gt.GLFWwindowrefreshfun {
    return window.setCallback("refresh", window_h, cb);
}

export fn glfwSetWindowFocusCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowfocusfun) callconv(.c) gt.GLFWwindowfocusfun {
    return window.setCallback("focus", window_h, cb);
}

export fn glfwSetWindowIconifyCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowiconifyfun) callconv(.c) gt.GLFWwindowiconifyfun {
    return window.setCallback("iconify", window_h, cb);
}

export fn glfwSetWindowMaximizeCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowmaximizefun) callconv(.c) gt.GLFWwindowmaximizefun {
    return window.setCallback("maximize", window_h, cb);
}

export fn glfwSetFramebufferSizeCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWframebuffersizefun) callconv(.c) gt.GLFWframebuffersizefun {
    return window.setCallback("fbsize", window_h, cb);
}

export fn glfwSetWindowContentScaleCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWwindowcontentscalefun) callconv(.c) gt.GLFWwindowcontentscalefun {
    return window.setCallback("scale", window_h, cb);
}

export fn glfwSetKeyCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWkeyfun) callconv(.c) gt.GLFWkeyfun {
    return window.setCallback("key", window_h, cb);
}

export fn glfwSetCharCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWcharfun) callconv(.c) gt.GLFWcharfun {
    return window.setCallback("character", window_h, cb);
}

export fn glfwSetCharModsCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWcharmodsfun) callconv(.c) gt.GLFWcharmodsfun {
    return window.setCallback("charmods", window_h, cb);
}

export fn glfwSetMouseButtonCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWmousebuttonfun) callconv(.c) gt.GLFWmousebuttonfun {
    return window.setCallback("mouseButton", window_h, cb);
}

export fn glfwSetCursorPosCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWcursorposfun) callconv(.c) gt.GLFWcursorposfun {
    return window.setCallback("cursorPos", window_h, cb);
}

export fn glfwSetCursorEnterCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWcursorenterfun) callconv(.c) gt.GLFWcursorenterfun {
    return window.setCallback("cursorEnter", window_h, cb);
}

export fn glfwSetScrollCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWscrollfun) callconv(.c) gt.GLFWscrollfun {
    return window.setCallback("scroll", window_h, cb);
}

export fn glfwSetDropCallback(window_h: ?*gt.GLFWwindow, cb: gt.GLFWdropfun) callconv(.c) gt.GLFWdropfun {
    return window.setCallback("drop", window_h, cb);
}

// ---------------------------------------------------------------------------
// Input, cursor, clipboard, events
// ---------------------------------------------------------------------------

export fn glfwPollEvents() callconv(.c) void {
    if (!st.requireInit()) return;
    keys.handleEvents(0);
}

export fn glfwWaitEvents() callconv(.c) void {
    if (!st.requireInit()) return;
    keys.handleEvents(-1);
}

export fn glfwWaitEventsTimeout(timeout: f64) callconv(.c) void {
    if (!st.requireInit()) return;
    if (!(timeout > 0.0) or !std.math.isFinite(timeout)) {
        st.setError(K.GLFW_INVALID_VALUE, "Invalid timeout value");
        return;
    }
    var ms_f = timeout * 1000.0;
    if (ms_f > 2147483647.0) ms_f = 2147483647.0;
    const ms: c_int = @intFromFloat(ms_f);
    keys.handleEvents(ms);
}

export fn glfwPostEmptyEvent() callconv(.c) void {
    if (!st.requireInit()) return;
    common.abi.h2co3LauncherPostEmptyEvent();
}

export fn glfwGetInputMode(window_h: ?*gt.GLFWwindow, mode: c_int) callconv(.c) c_int {
    return window.getInputModeImpl(window_h, mode);
}

export fn glfwSetInputMode(window_h: ?*gt.GLFWwindow, mode: c_int, value: c_int) callconv(.c) void {
    window.setInputModeImpl(window_h, mode, value);
}

export fn glfwRawMouseMotionSupported() callconv(.c) c_int {
    return window.rawMouseMotionSupportedImpl();
}

export fn glfwGetKeyName(key: c_int, scancode: c_int) callconv(.c) [*c]const u8 {
    if (!st.requireInit()) return null;
    return keys.getKeyNameImpl(key, scancode);
}

export fn glfwGetKeyScancode(key: c_int) callconv(.c) c_int {
    if (!st.requireInit()) return K.GLFW_RELEASE;
    return keys.getKeyScancodeImpl(key);
}

export fn glfwGetKey(window_h: ?*gt.GLFWwindow, key: c_int) callconv(.c) c_int {
    return window.getKeyImpl(window_h, key);
}

export fn glfwGetMouseButton(window_h: ?*gt.GLFWwindow, button: c_int) callconv(.c) c_int {
    return window.getMouseButtonImpl(window_h, button);
}

export fn glfwGetCursorPos(window_h: ?*gt.GLFWwindow, xpos: [*c]f64, ypos: [*c]f64) callconv(.c) void {
    window.getCursorPosImpl(window_h, xpos, ypos);
}

export fn glfwSetCursorPos(window_h: ?*gt.GLFWwindow, xpos: f64, ypos: f64) callconv(.c) void {
    window.setCursorPosImpl(window_h, xpos, ypos);
}

export fn glfwCreateCursor(image: [*c]const gt.GLFWimage, xhot: c_int, yhot: c_int) callconv(.c) ?*gt.GLFWcursor {
    return window.createCursorImpl(image, xhot, yhot);
}

export fn glfwCreateStandardCursor(shape: c_int) callconv(.c) ?*gt.GLFWcursor {
    return window.createStandardCursorImpl(shape);
}

export fn glfwDestroyCursor(cursor: ?*gt.GLFWcursor) callconv(.c) void {
    window.destroyCursorImpl(cursor);
}

export fn glfwSetCursor(window_h: ?*gt.GLFWwindow, cursor: ?*gt.GLFWcursor) callconv(.c) void {
    window.setCursorImpl(window_h, cursor);
}

export fn glfwSetClipboardString(window_h: ?*gt.GLFWwindow, str: [*c]const u8) callconv(.c) void {
    window.setClipboardStringImpl(window_h, str);
}

export fn glfwGetClipboardString(window_h: ?*gt.GLFWwindow) callconv(.c) [*c]const u8 {
    return window.getClipboardStringImpl(window_h);
}

// ---------------------------------------------------------------------------
// Joysticks & gamepads (13 functions)
// ---------------------------------------------------------------------------

export fn glfwJoystickPresent(jid: c_int) callconv(.c) c_int {
    return window.joystickPresentImpl(jid);
}

export fn glfwGetJoystickAxes(jid: c_int, count: [*c]c_int) callconv(.c) [*c]const f32 {
    return window.getJoystickAxesImpl(jid, count);
}

export fn glfwGetJoystickButtons(jid: c_int, count: [*c]c_int) callconv(.c) [*c]const u8 {
    return window.getJoystickButtonsImpl(jid, count);
}

export fn glfwGetJoystickHats(jid: c_int, count: [*c]c_int) callconv(.c) [*c]const u8 {
    return window.getJoystickHatsImpl(jid, count);
}

export fn glfwGetJoystickName(jid: c_int) callconv(.c) [*c]const u8 {
    return window.getJoystickNameImpl(jid);
}

export fn glfwGetJoystickGUID(jid: c_int) callconv(.c) [*c]const u8 {
    return window.getJoystickGUIDImpl(jid);
}

export fn glfwGetJoystickUserPointer(jid: c_int) callconv(.c) ?*anyopaque {
    return window.getJoystickUserPointerImpl(jid);
}

export fn glfwSetJoystickUserPointer(jid: c_int, ptr: ?*anyopaque) callconv(.c) void {
    window.setJoystickUserPointerImpl(jid, ptr);
}

export fn glfwJoystickIsGamepad(jid: c_int) callconv(.c) c_int {
    return window.joystickIsGamepadImpl(jid);
}

export fn glfwSetJoystickCallback(cb: gt.GLFWjoystickfun) callconv(.c) gt.GLFWjoystickfun {
    return window.setJoystickCallbackImpl(cb);
}

export fn glfwGetGamepadName(jid: c_int) callconv(.c) [*c]const u8 {
    return window.getGamepadNameImpl(jid);
}

export fn glfwGetGamepadState(jid: c_int, state: [*c]gt.GLFWgamepadstate) callconv(.c) c_int {
    return window.getGamepadStateImpl(jid, state);
}

export fn glfwUpdateGamepadMappings(str: [*c]const u8) callconv(.c) c_int {
    return window.updateGamepadMappingsImpl(str);
}

// ---------------------------------------------------------------------------
// Context & GL / EGL / OSMesa
// ---------------------------------------------------------------------------

export fn glfwMakeContextCurrent(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    if (!st.requireInit()) return;
    ctxmod.makeContextCurrentInternal(st.fromGlfw(window_h));
}

export fn glfwGetCurrentContext() callconv(.c) ?*gt.GLFWwindow {
    if (!st.requireInit()) return null;
    return st.toGlfw(st.getCurrentWindow());
}

export fn glfwSwapBuffers(window_h: ?*gt.GLFWwindow) callconv(.c) void {
    if (common.abi.h2co3Launcher != null) common.abi.h2co3LauncherIncrFps();
    if (!st.requireInit()) return;
    const win = st.fromGlfw(window_h) orelse return;
    if (win.ctx.client == K.GLFW_NO_API) {
        st.setError(K.GLFW_NO_WINDOW_CONTEXT, "Cannot swap buffers of a window that has no OpenGL or OpenGL ES context");
        return;
    }
    if (win.ctx.swapBuffers) |f| f(win);
}

export fn glfwSwapInterval(interval: c_int) callconv(.c) void {
    if (!st.requireInit()) return;
    const cur = st.getCurrentWindow() orelse {
        st.setError(K.GLFW_NO_CURRENT_CONTEXT, "Cannot set swap interval without a current OpenGL or OpenGL ES context");
        return;
    };
    if (cur.ctx.swapInterval) |f| f(interval);
}

export fn glfwExtensionSupported(extension: [*c]const u8) callconv(.c) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    if (extension == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Extension name must not be NULL");
        return K.GLFW_FALSE;
    }
    const cur = st.getCurrentWindow() orelse {
        st.setError(K.GLFW_NO_CURRENT_CONTEXT, "Cannot query extension without a current OpenGL or OpenGL ES context");
        return K.GLFW_FALSE;
    };
    if (cur.ctx.extensionSupported) |f| return f(extension);
    return ctxmod.queryGLExtension(extension);
}

export fn glfwGetProcAddress(procname: [*c]const u8) callconv(.c) gt.GLFWglproc {
    if (!st.requireInit()) return null;
    if (procname == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Entry point name must not be NULL");
        return null;
    }
    const cur = st.getCurrentWindow() orelse {
        st.setError(K.GLFW_NO_CURRENT_CONTEXT, "Cannot query entry point without a current OpenGL or OpenGL ES context");
        return null;
    };
    if (cur.ctx.getProcAddress) |f| return f(procname);
    return null;
}

export fn glfwGetEGLDisplay() callconv(.c) c.EGLDisplay {
    if (!st.requireInit()) return null;
    return egl.E.display;
}

export fn glfwGetEGLContext(window_h: ?*gt.GLFWwindow) callconv(.c) c.EGLContext {
    if (!st.requireInit()) return null;
    const win = st.fromGlfw(window_h) orelse return null;
    if (win.ctx.client == K.GLFW_NO_API) {
        st.setError(K.GLFW_NO_WINDOW_CONTEXT, "Cannot retrieve EGL context of a window with no context");
        return null;
    }
    return win.ctx.egl_handle;
}

export fn glfwGetEGLSurface(window_h: ?*gt.GLFWwindow) callconv(.c) c.EGLSurface {
    if (!st.requireInit()) return null;
    const win = st.fromGlfw(window_h) orelse return null;
    if (win.ctx.client == K.GLFW_NO_API) {
        st.setError(K.GLFW_NO_WINDOW_CONTEXT, "Cannot retrieve EGL surface of a window with no context");
        return null;
    }
    return win.ctx.egl_surface;
}

export fn glfwGetEGLConfig(window_h: ?*gt.GLFWwindow) callconv(.c) c.EGLConfig {
    if (!st.requireInit()) return null;
    const win = st.fromGlfw(window_h) orelse return null;
    if (win.ctx.client == K.GLFW_NO_API) {
        st.setError(K.GLFW_NO_WINDOW_CONTEXT, "Cannot retrieve EGL config of a window with no context");
        return null;
    }
    return win.ctx.egl_config;
}

export fn glfwGetOSMesaContext(window_h: ?*gt.GLFWwindow) callconv(.c) ?*anyopaque {
    if (!st.requireInit()) return null;
    const win = st.fromGlfw(window_h) orelse return null;
    if (win.ctx.client == K.GLFW_NO_API) {
        st.setError(K.GLFW_NO_WINDOW_CONTEXT, "Cannot retrieve OSMesa context of a window with no context");
        return null;
    }
    return win.ctx.osmesa_handle;
}

export fn glfwGetOSMesaColorBuffer(window_h: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int, format: [*c]c_int, buffer: [*c]?*anyopaque) callconv(.c) c_int {
    return osmesa.getColorBufferImpl(window_h, width, height, format, buffer);
}

export fn glfwGetOSMesaDepthBuffer(window_h: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int, bytes_per_value: [*c]c_int, buffer: [*c]?*anyopaque) callconv(.c) c_int {
    return osmesa.getDepthBufferImpl(window_h, width, height, bytes_per_value, buffer);
}

export fn glfwGetOSMesaWidth() callconv(.c) c_int {
    if (common.abi.h2co3LauncherGetNativeWindow()) |nw| {
        const w = c.ANativeWindow_getWidth(nw);
        if (w > 0) return w;
    }
    return 1280;
}

export fn glfwGetOSMesaHeight() callconv(.c) c_int {
    if (common.abi.h2co3LauncherGetNativeWindow()) |nw| {
        const h = c.ANativeWindow_getHeight(nw);
        if (h > 0) return h;
    }
    return 720;
}

export fn glfwGetOSMesaCurrentContext() callconv(.c) ?*anyopaque {
    if (osmesa.OS.GetCurrentContext) |f| return f();
    return null;
}

export fn glfwGetGraphicBuffersAddr(window_h: ?*gt.GLFWwindow) callconv(.c) c_long {
    if (!st.requireInit()) return 0;
    const win = st.fromGlfw(window_h) orelse return 0;
    const addr: usize = @intFromPtr(&win.ctx.osmesa_buffer);
    return @intCast(addr);
}

export fn glfwGetH2CO3LauncherWindow(window_h: ?*gt.GLFWwindow) callconv(.c) ?*c.ANativeWindow {
    if (!st.requireInit()) return null;
    const win = st.fromGlfw(window_h) orelse return null;
    return win.native;
}

// ---------------------------------------------------------------------------
// H2CO3Launcher extensions & X11 native stubs
// ---------------------------------------------------------------------------

export fn glfwSetInjectorCallback(cb: common.abi.H2CO3LauncherInjectorfun) callconv(.c) common.abi.H2CO3LauncherInjectorfun {
    common.abi.h2co3LauncherSetInjectorCallback(cb);
    return cb;
}

export fn glfwSetHitResultType(t: c_int) callconv(.c) void {
    common.abi.h2co3LauncherSetHitResultType(t);
}

export fn glfwGetX11Display() callconv(.c) usize {
    return 0;
}

export fn glfwGetX11Adapter(monitor: ?*gt.GLFWmonitor) callconv(.c) usize {
    _ = monitor;
    return 0;
}

export fn glfwGetX11Monitor(monitor: ?*gt.GLFWmonitor) callconv(.c) usize {
    _ = monitor;
    return 0;
}

export fn glfwGetX11Window(window_h: ?*gt.GLFWwindow) callconv(.c) usize {
    _ = window_h;
    return 0;
}

export fn glfwGetX11SelectionString() callconv(.c) [*c]const u8 {
    return null;
}

export fn glfwSetX11SelectionString(str: [*c]const u8) callconv(.c) void {
    _ = str;
}

// ---------------------------------------------------------------------------
// Vulkan (6 public API functions + loader functions + JNI hook)
// ---------------------------------------------------------------------------

export fn glfwVulkanSupported() callconv(.c) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    return if (vulkan.initVulkan()) K.GLFW_TRUE else K.GLFW_FALSE;
}

export fn glfwGetRequiredInstanceExtensions(count: [*c]c_uint) callconv(.c) [*c][*c]const u8 {
    return vulkan.getRequiredInstanceExtensions(count);
}

export fn glfwGetInstanceProcAddress(instance: vk.VkInstance, procname: [*c]const u8) callconv(.c) gt.GLFWvkproc {
    return vulkan.getInstanceProcAddress(instance, procname);
}

export fn glfwGetPhysicalDevicePresentationSupport(instance: vk.VkInstance, device: vk.VkPhysicalDevice, queuefamily: u32) callconv(.c) c_int {
    return vulkan.getPhysicalDevicePresentationSupport(instance, device, queuefamily);
}

export fn glfwCreateWindowSurface(instance: vk.VkInstance, window_h: ?*gt.GLFWwindow, allocator: [*c]const vk.VkAllocationCallbacks, surface: [*c]vk.VkSurfaceKHR) callconv(.c) vk.VkResult {
    return vulkan.createWindowSurface(instance, window_h, allocator, surface);
}

export fn load_vulkan() callconv(.c) void {
    vulkan.loadVulkanExport();
}

export fn maybe_load_vulkan() callconv(.c) ?*anyopaque {
    return vulkan.maybeLoadVulkan();
}

fn getVulkanDriverHandleImpl(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    const p = vulkan.maybeLoadVulkan();
    const pv: usize = if (p) |ptr| @intFromPtr(ptr) else 0;
    return @intCast(pv);
}

comptime {
    @export(&getVulkanDriverHandleImpl, .{ .name = "Java_org_lwjgl_vulkan_" ++ "VK_" ++ "getVulkanDriverHandle" });
}

// ---------------------------------------------------------------------------
// LWJGL ndlopen JNI hook
// ---------------------------------------------------------------------------

fn ptrToJlong(p: ?*anyopaque) c.jlong {
    return @as(c.jlong, @bitCast(@as(u64, @intFromPtr(p))));
}

fn ndlopen_bugfix(env: [*c]c.JNIEnv, cls: c.jclass, filename_ptr: c.jlong, jmode: c.jint) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    if (filename_ptr == 0) {
        if (c.dlopen(null, jmode)) |h| {
            return ptrToJlong(h);
        }
        return 0;
    }

    const addr: usize = @truncate(@as(u64, @bitCast(filename_ptr)));
    const filename: [*:0]const u8 = @ptrFromInt(addr);
    const slice = std.mem.span(filename);

    if (std.mem.startsWith(u8, slice, "libvulkan.so")) {
        if (vulkan.maybeLoadVulkan()) |p| {
            return ptrToJlong(p);
        }
    }

    if (st.envZ("RENDERER_HANDLE")) |rh| {
        if (std.mem.indexOf(u8, slice, "plugin") != null) {
            const val = c.strtoull(rh, null, 0);
            return @bitCast(val);
        }
    }

    if (st.xdlopen(filename, jmode)) |h| {
        return ptrToJlong(h);
    }
    return 0;
}

fn installLwjglDlopenHook(vm: [*c]c.JavaVM) void {
    var scope = common.jni.AttachScope.init(vm);
    defer scope.deinit();
    if (!scope.ok or scope.env == null) return;

    const env = scope.env;
    const cls = common.jni.findClass(env, "org/lwjgl/system/linux/DynamicLinkLoader");
    if (cls == null) {
        common.jni.clearExc(env);
        return;
    }
    defer common.jni.deleteLocal(env, cls);

    const methods = [_]c.JNINativeMethod{
        .{ .name = "ndlopen", .signature = "(JI)J", .fnPtr = @ptrFromInt(@intFromPtr(&ndlopen_bugfix)) },
    };
    _ = common.jni.registerNatives(env, cls, &methods);
    if (common.jni.hasExc(env)) common.jni.clearExc(env);
}

export fn JNI_OnLoad(vm: [*c]c.JavaVM, reserved: ?*anyopaque) callconv(.c) c.jint {
    _ = reserved;
    if (vm != null) {
        if (common.abi.h2co3Launcher) |h| {
            if (h.android_jvm != vm) {
                installLwjglDlopenHook(vm);
            }
        }
    }
    return c.JNI_VERSION_1_2;
}
