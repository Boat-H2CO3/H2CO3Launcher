//! Core state, types, error reporting, TLS and utility helpers for libglfw.so.
const std = @import("std");
pub const c = @import("c");
pub const common = @import("common");
pub const gt = @import("glfw_types.zig");
pub const K = @import("constants.zig");
pub const keydata = @import("keytables_data.zig");

pub const GLFW_KEY_LAST: c_int = 348;
pub const GLFW_MOUSE_BUTTON_LAST: c_int = 7;
pub const GLFW_JOYSTICK_LAST: c_int = 15;
pub const GLFW_MOUSE_PASSTHROUGH: c_int = 0x2000D;
pub const GLFW_POSITION_X: c_int = 0x2000E;
pub const GLFW_POSITION_Y: c_int = 0x2000F;
pub const GLFW_PLATFORM_HINT: c_int = 0x50003;
pub const GLFW_PLATFORM_ANY: c_int = 0x60000;
pub const GLFW_PLATFORM_WIN32: c_int = 0x60001;
pub const GLFW_PLATFORM_COCOA: c_int = 0x60002;
pub const GLFW_PLATFORM_WAYLAND: c_int = 0x60003;
pub const GLFW_PLATFORM_X11: c_int = 0x60004;
pub const GLFW_PLATFORM_NULL: c_int = 0x60005;
pub const GLFW_WAYLAND_APP_ID: c_int = 0x26001;

pub const _GLFW_STICK: u8 = 3;

pub const ContextConfig = struct {
    client: c_int = K.GLFW_OPENGL_API,
    source: c_int = K.GLFW_NATIVE_CONTEXT_API,
    major: c_int = 1,
    minor: c_int = 0,
    forward: c_int = 0,
    debug: c_int = 0,
    noerror: c_int = 0,
    profile: c_int = 0,
    robustness: c_int = 0,
    release: c_int = 0,
    nsgl_offline: c_int = 0,
    share: ?*Window = null,
};

pub const WindowConfig = struct {
    width: c_int = 0,
    height: c_int = 0,
    title: [*c]const u8 = null,
    resizable: c_int = K.GLFW_TRUE,
    visible: c_int = K.GLFW_TRUE,
    decorated: c_int = K.GLFW_TRUE,
    focused: c_int = K.GLFW_TRUE,
    autoIconify: c_int = K.GLFW_TRUE,
    floating: c_int = 0,
    maximized: c_int = 0,
    centerCursor: c_int = K.GLFW_TRUE,
    focusOnShow: c_int = K.GLFW_TRUE,
    scaleToMonitor: c_int = 0,
    retina: c_int = 0,
    frameName: [256]u8 = @splat(0),
    className: [256]u8 = @splat(0),
    instanceName: [256]u8 = @splat(0),
};

pub const FramebufferConfig = struct {
    redBits: c_int = 8,
    greenBits: c_int = 8,
    blueBits: c_int = 8,
    alphaBits: c_int = 8,
    depthBits: c_int = 24,
    stencilBits: c_int = 8,
    accumRedBits: c_int = 0,
    accumGreenBits: c_int = 0,
    accumBlueBits: c_int = 0,
    accumAlphaBits: c_int = 0,
    auxBuffers: c_int = 0,
    stereo: c_int = 0,
    samples: c_int = 0,
    sRGB: c_int = 0,
    doublebuffer: c_int = K.GLFW_TRUE,
    transparent: c_int = 0,
};

pub const InitConfig = struct {
    hatButtons: c_int = K.GLFW_TRUE,
    chdir: c_int = K.GLFW_TRUE,
    menubar: c_int = K.GLFW_TRUE,
    platform: c_int = GLFW_PLATFORM_ANY,
};

pub const Callbacks = struct {
    pos: gt.GLFWwindowposfun = null,
    size: gt.GLFWwindowsizefun = null,
    close: gt.GLFWwindowclosefun = null,
    refresh: gt.GLFWwindowrefreshfun = null,
    focus: gt.GLFWwindowfocusfun = null,
    iconify: gt.GLFWwindowiconifyfun = null,
    maximize: gt.GLFWwindowmaximizefun = null,
    fbsize: gt.GLFWframebuffersizefun = null,
    scale: gt.GLFWwindowcontentscalefun = null,
    mouseButton: gt.GLFWmousebuttonfun = null,
    cursorPos: gt.GLFWcursorposfun = null,
    cursorEnter: gt.GLFWcursorenterfun = null,
    scroll: gt.GLFWscrollfun = null,
    key: gt.GLFWkeyfun = null,
    character: gt.GLFWcharfun = null,
    charmods: gt.GLFWcharmodsfun = null,
    drop: gt.GLFWdropfun = null,
};

pub const Context = struct {
    client: c_int = K.GLFW_NO_API,
    source: c_int = K.GLFW_NATIVE_CONTEXT_API,
    major: c_int = 0,
    minor: c_int = 0,
    revision: c_int = 0,
    forward: c_int = 0,
    debug: c_int = 0,
    noerror: c_int = 0,
    profile: c_int = 0,
    robustness: c_int = 0,
    release: c_int = 0,

    GetStringi: ?*const fn (c_uint, c_uint) callconv(.c) [*c]const u8 = null,
    GetIntegerv: ?*const fn (c_uint, [*c]c_int) callconv(.c) void = null,
    GetString: ?*const fn (c_uint) callconv(.c) [*c]const u8 = null,
    Finish: ?*const fn () callconv(.c) void = null,
    ClearColor: ?*const fn (f32, f32, f32, f32) callconv(.c) void = null,
    Clear: ?*const fn (c_uint) callconv(.c) void = null,

    makeCurrent: ?*const fn (?*Window) callconv(.c) void = null,
    swapBuffers: ?*const fn (?*Window) callconv(.c) void = null,
    swapInterval: ?*const fn (c_int) callconv(.c) void = null,
    extensionSupported: ?*const fn ([*c]const u8) callconv(.c) c_int = null,
    getProcAddress: ?*const fn ([*c]const u8) callconv(.c) gt.GLFWglproc = null,
    destroy: ?*const fn (?*Window) callconv(.c) void = null,

    // EGL state
    egl_client: ?*anyopaque = null, // borrowed handle from global cache; never dlclosed per window
    egl_handle: c.EGLContext = null,
    egl_surface: c.EGLSurface = null,
    egl_config: c.EGLConfig = null,

    // OSMesa per-window presentation state
    osmesa_handle: ?*anyopaque = null,
    osmesa_buffer: ?*anyopaque = null,
    osmesa_width: c_int = 0,
    osmesa_height: c_int = 0,
    backing: ?[*]u8 = null,
    backing_size: usize = 0,
    anw_buf: c.ANativeWindow_Buffer = std.mem.zeroes(c.ANativeWindow_Buffer),
    buffer_locked: bool = false,
    stride: c_int = 0,
};

pub const Window = struct {
    next: ?*Window = null,
    prev: ?*Window = null,

    width: c_int = 0,
    height: c_int = 0,
    xpos: c_int = 0,
    ypos: c_int = 0,
    resizable: c_int = K.GLFW_TRUE,
    decorated: c_int = K.GLFW_TRUE,
    autoIconify: c_int = K.GLFW_TRUE,
    floating: c_int = 0,
    focusOnShow: c_int = K.GLFW_TRUE,
    visible: c_int = K.GLFW_TRUE,
    iconified: c_int = K.GLFW_FALSE,
    maximized: c_int = K.GLFW_TRUE,
    focused: c_int = K.GLFW_TRUE,
    hovered: c_int = K.GLFW_FALSE,
    shouldClose: c_int = K.GLFW_FALSE,
    transparent: c_int = K.GLFW_FALSE,
    opacity: f32 = 1.0,
    userPointer: ?*anyopaque = null,
    doublebuffer: c_int = K.GLFW_TRUE,
    videoMode: gt.GLFWvidmode = .{},
    monitor: ?*Monitor = null,
    cursor: ?*Cursor = null,
    native: ?*c.ANativeWindow = null,
    title: [*c]u8 = null,

    minwidth: c_int = K.GLFW_DONT_CARE,
    minheight: c_int = K.GLFW_DONT_CARE,
    maxwidth: c_int = K.GLFW_DONT_CARE,
    maxheight: c_int = K.GLFW_DONT_CARE,
    numer: c_int = K.GLFW_DONT_CARE,
    denom: c_int = K.GLFW_DONT_CARE,

    stickyKeys: c_int = 0,
    stickyMouseButtons: c_int = 0,
    lockKeyMods: c_int = 0,
    cursorMode: c_int = K.GLFW_CURSOR_NORMAL,
    mouseButtons: [8]u8 = @splat(0),
    keys: [349]u8 = @splat(0),
    cursorPosX: f64 = 0,
    cursorPosY: f64 = 0,
    virtualCursorPosX: f64 = 0,
    virtualCursorPosY: f64 = 0,
    lastCursorPosX: f64 = 0,
    lastCursorPosY: f64 = 0,
    warpCursorPosX: c_int = 0,
    warpCursorPosY: c_int = 0,
    rawMouseMotion: c_int = 0,
    contentScaleX: f32 = 1.0,
    contentScaleY: f32 = 1.0,

    ctx: Context = .{},
    callbacks: Callbacks = .{},
};

pub const Monitor = struct {
    name: [128]u8 = @splat(0),
    userPointer: ?*anyopaque = null,
    widthMM: c_int = 0,
    heightMM: c_int = 0,
    window: ?*Window = null,
    modes: [1]gt.GLFWvidmode = .{gt.GLFWvidmode{ .width = 1280, .height = 720, .redBits = 8, .greenBits = 8, .blueBits = 8, .refreshRate = 60 }},
    modeCount: c_int = 1,
    currentMode: gt.GLFWvidmode = .{ .width = 1280, .height = 720, .redBits = 8, .greenBits = 8, .blueBits = 8, .refreshRate = 60 },
    origR: [256]u16 = @splat(0),
    origG: [256]u16 = @splat(0),
    origB: [256]u16 = @splat(0),
    curR: [256]u16 = @splat(0),
    curG: [256]u16 = @splat(0),
    curB: [256]u16 = @splat(0),
    original_ramp: gt.GLFWgammaramp = .{},
    ramp: gt.GLFWgammaramp = .{},
};

pub const Cursor = struct {
    next: ?*Cursor = null,
    prev: ?*Cursor = null,
    shape: c_int = 0,
    width: c_int = 0,
    height: c_int = 0,
    xhot: c_int = 0,
    yhot: c_int = 0,
    pixels: ?[*]u8 = null,
};

pub const Library = struct {
    initialized: bool = false,
    hints_init: InitConfig = .{},
    hints_context: ContextConfig = .{},
    hints_window: WindowConfig = .{},
    hints_fb: FramebufferConfig = .{},
    refreshRate: c_int = K.GLFW_DONT_CARE,

    windows_head: ?*Window = null,
    cursors_head: ?*Cursor = null,
    monitor: ?*Monitor = null,
    monitors_cache: [1]?*gt.GLFWmonitor = .{null},
    monitor_callback: gt.GLFWmonitorfun = null,
    joystick_callback: gt.GLFWjoystickfun = null,

    event_current: ?*Window = null,
    disabled_cursor_window: ?*Window = null,
    restore_cursor_x: f64 = 0,
    restore_cursor_y: f64 = 0,

    timer_offset: u64 = 0,
    timer_freq: u64 = 1_000_000_000,
};

pub var G: Library = .{};

pub fn toGlfw(w: ?*Window) ?*gt.GLFWwindow {
    return @ptrCast(w);
}
pub fn fromGlfw(w: ?*gt.GLFWwindow) ?*Window {
    if (w) |p| return @ptrCast(@alignCast(p));
    return null;
}
pub fn monitorToGlfw(m: ?*Monitor) ?*gt.GLFWmonitor {
    return @ptrCast(m);
}
pub fn monitorFromGlfw(m: ?*gt.GLFWmonitor) ?*Monitor {
    if (m) |p| return @ptrCast(@alignCast(p));
    return null;
}
pub fn cursorToGlfw(cr: ?*Cursor) ?*gt.GLFWcursor {
    return @ptrCast(cr);
}
pub fn cursorFromGlfw(cr: ?*gt.GLFWcursor) ?*Cursor {
    if (cr) |p| return @ptrCast(@alignCast(p));
    return null;
}

// ---------------------------------------------------------------------------
// Error reporting with per-thread TLS slots and persistent main-thread fallback
// ---------------------------------------------------------------------------

pub const ErrorSlot = struct {
    code: c_int = 0,
    desc: [1024]u8 = @splat(0),
};

pub var error_cb: gt.GLFWerrorfun = null;
pub var main_thread_error: ErrorSlot = .{};
var error_key: c.pthread_key_t = 0;
var context_key: c.pthread_key_t = 0;
var tls_keys_ready: bool = false;
var sync_once: c.pthread_once_t = 0;
pub var error_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

fn errorSlotDestructor(p: ?*anyopaque) callconv(.c) void {
    if (p) |ptr| c.free(ptr);
}

fn initSyncPrimitives() callconv(.c) void {
    error_mutex = std.mem.zeroes(c.pthread_mutex_t);
    _ = c.pthread_mutex_init(&error_mutex, null);
    if (c.pthread_key_create(&error_key, errorSlotDestructor) == 0) {
        if (c.pthread_key_create(&context_key, null) == 0) {
            tls_keys_ready = true;
        } else {
            _ = c.pthread_key_delete(error_key);
        }
    }
}

pub fn ensureSync() void {
    _ = c.pthread_once(&sync_once, initSyncPrimitives);
}

pub fn lockError() void {
    ensureSync();
    _ = c.pthread_mutex_lock(&error_mutex);
}

pub fn unlockError() void {
    _ = c.pthread_mutex_unlock(&error_mutex);
}

pub fn getCurrentWindow() ?*Window {
    ensureSync();
    if (!tls_keys_ready) return null;
    return @ptrCast(@alignCast(c.pthread_getspecific(context_key)));
}

pub fn setCurrentWindow(w: ?*Window) void {
    ensureSync();
    if (!tls_keys_ready) return;
    _ = c.pthread_setspecific(context_key, @ptrCast(w));
}

fn currentErrorSlot(create: bool) *ErrorSlot {
    ensureSync();
    if (tls_keys_ready and G.initialized) {
        if (c.pthread_getspecific(error_key)) |raw| {
            return @ptrCast(@alignCast(raw));
        }
        if (create) {
            if (c.calloc(1, @sizeOf(ErrorSlot))) |raw| {
                const slot: *ErrorSlot = @ptrCast(@alignCast(raw));
                _ = c.pthread_setspecific(error_key, raw);
                return slot;
            }
        }
    }
    return &main_thread_error;
}

fn defaultErrorMessage(code: c_int) []const u8 {
    return switch (code) {
        K.GLFW_NOT_INITIALIZED => "The GLFW library is not initialized",
        K.GLFW_NO_CURRENT_CONTEXT => "There is no current context",
        K.GLFW_INVALID_ENUM => "Invalid argument for enum parameter",
        K.GLFW_INVALID_VALUE => "Invalid value for parameter",
        K.GLFW_OUT_OF_MEMORY => "Out of memory",
        K.GLFW_API_UNAVAILABLE => "The requested API is unavailable",
        K.GLFW_VERSION_UNAVAILABLE => "The requested API version is unavailable",
        K.GLFW_PLATFORM_ERROR => "A platform-specific error occurred",
        K.GLFW_FORMAT_UNAVAILABLE => "The requested format is unavailable",
        K.GLFW_NO_WINDOW_CONTEXT => "The specified window has no context",
        else => "ERROR: UNKNOWN GLFW ERROR",
    };
}

pub fn setError(code: c_int, msg: []const u8) void {
    lockError();
    const slot = currentErrorSlot(true);
    const n = @min(msg.len, slot.desc.len - 1);
    if (n > 0) @memcpy(slot.desc[0..n], msg[0..n]);
    slot.desc[n] = 0;
    slot.code = code;
    const cb = error_cb;
    unlockError();
    if (cb) |f| f(code, @ptrCast(&slot.desc));
}

pub fn setErrorNullMsg(code: c_int) void {
    setError(code, defaultErrorMessage(code));
}

pub fn setErrorFmt(code: c_int, comptime fmt: []const u8, args: anytype) void {
    var buf: [960]u8 = undefined;
    const s = std.fmt.bufPrint(&buf, fmt, args) catch "GLFW error (message truncated)";
    setError(code, s);
}

pub fn getErrorSlotForRead() *ErrorSlot {
    lockError();
    const slot = currentErrorSlot(false);
    unlockError();
    return slot;
}

pub fn requireInit() bool {
    if (!G.initialized) {
        setErrorNullMsg(K.GLFW_NOT_INITIALIZED);
        return false;
    }
    return true;
}

pub fn consumeError(description: [*c][*c]const u8) c_int {
    if (description != null) description.* = null;
    lockError();
    const slot = currentErrorSlot(false);
    const code = slot.code;
    slot.code = 0;
    if (description != null and code != 0) {
        description.* = @ptrCast(&slot.desc);
    }
    unlockError();
    return code;
}

// ---------------------------------------------------------------------------
// Timer
// ---------------------------------------------------------------------------

pub fn timerNowTicks() u64 {
    var ts: c.struct_timespec = std.mem.zeroes(c.struct_timespec);
    if (c.clock_gettime(c.CLOCK_MONOTONIC, &ts) != 0) return 0;
    const sec: u64 = @intCast(@max(@as(@TypeOf(ts.tv_sec), 0), ts.tv_sec));
    const nsec: u64 = @intCast(@max(@as(@TypeOf(ts.tv_nsec), 0), ts.tv_nsec));
    return sec * 1_000_000_000 + nsec;
}

// ---------------------------------------------------------------------------
// Environment / string / dlopen helpers
// ---------------------------------------------------------------------------

pub fn envZ(name: [*:0]const u8) ?[*:0]const u8 {
    const p = c.getenv(name);
    if (p == null) return null;
    return @ptrCast(p);
}

pub fn envSlice(name: [*:0]const u8) ?[]const u8 {
    const z = envZ(name) orelse return null;
    return std.mem.span(z);
}

pub fn envEq(name: [*:0]const u8, val: []const u8) bool {
    const s = envSlice(name) orelse return false;
    return std.mem.eql(u8, s, val);
}

pub fn envPrefix(name: [*:0]const u8, prefix: []const u8) bool {
    const s = envSlice(name) orelse return false;
    return std.mem.startsWith(u8, s, prefix);
}

/// dlopen with fallback to driver_helper namespace dlopen on failure.
pub fn xdlopen(path: [*c]const u8, flags: c_int) ?*anyopaque {
    _ = c.dlerror();
    if (c.dlopen(path, flags)) |h| return h;
    if (path == null) return null;
    return common.abi.linker_ns_dlopen(path, flags);
}

pub fn dlsymCast(comptime T: type, handle: ?*anyopaque, comptime name: [*:0]const u8) ?*const T {
    if (handle == null) return null;
    const raw = c.dlsym(handle, name) orelse return null;
    return @ptrCast(@alignCast(raw));
}

pub fn dupCString(s: []const u8) [*c]u8 {
    const raw = c.malloc(s.len + 1) orelse return null;
    const p: [*]u8 = @ptrCast(raw);
    if (s.len > 0) @memcpy(p[0..s.len], s);
    p[s.len] = 0;
    return p;
}

pub fn dupCStr(z: [*c]const u8) [*c]u8 {
    if (z == null) return dupCString("");
    return dupCString(std.mem.span(z));
}

pub fn copyIntoZBuf(buf: []u8, z: [*c]const u8) void {
    if (buf.len == 0) return;
    var n: usize = 0;
    if (z != null) {
        const s = std.mem.span(z);
        n = @min(s.len, buf.len - 1);
        if (n > 0) @memcpy(buf[0..n], s[0..n]);
    }
    buf[n] = 0;
}

/// Exact extension token match in a space-separated extension string.
pub fn extensionInString(ext: []const u8, exts_z: [*c]const u8) bool {
    if (ext.len == 0 or exts_z == null) return false;
    const exts = std.mem.span(exts_z);
    var it = std.mem.tokenizeScalar(u8, exts, ' ');
    while (it.next()) |tok| {
        if (std.mem.eql(u8, tok, ext)) return true;
    }
    return false;
}

pub fn containsWindow(w: ?*Window) bool {
    const target = w orelse return false;
    var it = G.windows_head;
    while (it) |node| : (it = node.next) {
        if (node == target) return true;
    }
    return false;
}

pub fn containsMonitor(m: ?*Monitor) bool {
    const target = m orelse return false;
    if (G.monitor) |mon| return mon == target;
    return false;
}

/// Returns a valid, currently-live window to receive input events, or null.
pub fn pickEventWindow() ?*Window {
    if (containsWindow(G.event_current)) return G.event_current;
    if (G.windows_head) |head| return head;
    return null;
}

pub fn getWindowWidth(w: *Window) c_int {
    if (w.native) |nw| {
        const ww = c.ANativeWindow_getWidth(nw);
        if (ww > 0) return ww;
    }
    if (w.width > 0) return w.width;
    return 1280;
}

pub fn getWindowHeight(w: *Window) c_int {
    if (w.native) |nw| {
        const wh = c.ANativeWindow_getHeight(nw);
        if (wh > 0) return wh;
    }
    if (w.height > 0) return w.height;
    return 720;
}
