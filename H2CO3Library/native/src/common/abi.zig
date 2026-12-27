//! Cross-DSO ABI types and extern declarations shared by our Zig native libraries.
//! Field order/types of H2CO3LauncherInternal and H2CO3LauncherEvent mirror the
//! original C headers byte-for-byte so cross-DSO pointer/field access is safe.

const c = @import("c");

pub const H2CO3LauncherEvent = extern struct {
    time: c_longlong,
    type: c_int,
    state: c_int,
    button: c_int,
    message: c_int,
    x: c_int,
    y: c_int,
    keycode: c_int,
    keychar: c_int,
    width: c_int,
    height: c_int,
};

// Event types (match Java H2CO3LauncherBridge and h2co3_launcher_event.h)
pub const KeyPress: c_int = 2;
pub const KeyRelease: c_int = 3;
pub const ButtonPress: c_int = 4;
pub const ButtonRelease: c_int = 5;
pub const MotionNotify: c_int = 6;
pub const KeyChar: c_int = 7;
pub const ConfigureNotify: c_int = 22;
pub const H2CO3LauncherMessage: c_int = 37;

pub const Button1: c_int = 1;
pub const Button2: c_int = 2;
pub const Button3: c_int = 3;
pub const Button4: c_int = 4;
pub const Button5: c_int = 5;
pub const Button6: c_int = 6;
pub const Button7: c_int = 7;

pub const CursorEnabled: c_int = 1;
pub const CursorDisabled: c_int = 0;

pub const ShiftMask: c_int = 1 << 0;
pub const LockMask: c_int = 1 << 1;
pub const ControlMask: c_int = 1 << 2;
pub const Mod1Mask: c_int = 1 << 3;
pub const Mod2Mask: c_int = 1 << 4;
pub const Mod3Mask: c_int = 1 << 5;
pub const Mod4Mask: c_int = 1 << 6;
pub const Mod5Mask: c_int = 1 << 7;

pub const CloseRequest: c_int = 0;

pub const QueueElement = extern struct {
    next: ?*QueueElement,
    event: H2CO3LauncherEvent,
};

pub const EventQueue = extern struct {
    count: c_int,
    capacity: c_int,
    head: ?*QueueElement,
    tail: ?*QueueElement,
};

/// Matches struct H2CO3LauncherInternal in h2co3_launcher_internal.h.
/// External libraries read android_jvm / class_H2CO3LauncherBridge / logFile / fps directly.
pub const H2CO3LauncherInternal = extern struct {
    android_jvm: [*c]c.JavaVM,
    class_H2CO3LauncherBridge: c.jclass,
    object_H2CO3LauncherBridge: c.jobject,
    window: ?*c.ANativeWindow,
    clipboard_string: [*c]u8,
    logFile: ?*anyopaque, // FILE* pointer-sized slot; logging goes through write() on an owned fd.
    event_queue: EventQueue,
    event_queue_mutex: c.pthread_mutex_t,
    has_event_pipe: c_int,
    event_pipe_fd: [2]c_int,
    epoll_fd: c_int,
    fps: c_int,
};

/// Global pointer variable exported by libh2co3_launcher.so.
pub extern var h2co3Launcher: ?*H2CO3LauncherInternal;

pub const H2CO3LauncherInjectorfun = ?*const fn () callconv(.c) void;

// Functions exported by libh2co3_launcher.so (linked via DT_NEEDED).
pub extern fn h2co3LauncherGetNativeWindow() callconv(.c) ?*c.ANativeWindow;
pub extern fn h2co3LauncherWaitForEvent(timeout_ms: c_int) callconv(.c) c_int;
pub extern fn h2co3LauncherPollEvent(event: [*c]H2CO3LauncherEvent) callconv(.c) c_int;
pub extern fn h2co3LauncherGetEventFd() callconv(.c) c_int;
pub extern fn h2co3LauncherSetCursorMode(mode: c_int) callconv(.c) void;
pub extern fn h2co3LauncherSetHitResultType(t: c_int) callconv(.c) void;
pub extern fn h2co3LauncherSetPrimaryClipString(s: [*c]const u8) callconv(.c) void;
pub extern fn h2co3LauncherGetPrimaryClipString() callconv(.c) [*c]const u8;
pub extern fn h2co3LauncherSetInjectorCallback(cb: H2CO3LauncherInjectorfun) callconv(.c) void;

// Additional C-ABI helpers exported by libh2co3_launcher.so for clean Zig consumers.
pub extern fn h2co3LauncherPostEmptyEvent() callconv(.c) void;
pub extern fn h2co3LauncherIncrFps() callconv(.c) void;
pub extern fn h2co3LauncherWriteLog(msg: [*c]const u8) callconv(.c) void;

pub extern fn nominal_exit(code: c_int) callconv(.c) noreturn;
pub extern fn printVulkanInfo(handle: ?*anyopaque) callconv(.c) void;

// Functions exported by libdriver_helper.so.
pub extern fn linker_ns_load(lib_search_path: [*c]const u8) callconv(.c) bool;
pub extern fn linker_ns_dlopen(name: [*c]const u8, flag: c_int) callconv(.c) ?*anyopaque;
pub extern fn linker_ns_dlopen_unique(tmpdir: [*c]const u8, name: [*c]const u8, flags: c_int) callconv(.c) ?*anyopaque;
pub extern fn checkAdrenoGraphics() callconv(.c) bool;
pub extern fn loadTurnipVulkan() callconv(.c) ?*anyopaque;

// basic_render_window_t common prefix (char state + aligned pointers).
pub const STATE_RENDERER_ALIVE: u8 = 0;
pub const STATE_RENDERER_NEW_WINDOW: u8 = 1;

pub const BasicRenderWindow = extern struct {
    state: u8,
    nativeSurface: ?*c.ANativeWindow,
    newNativeSurface: ?*c.ANativeWindow,
};

pub const PotatoBridge = extern struct {
    eglContext: ?*anyopaque = null,
    eglDisplay: ?*anyopaque = null,
    eglSurface: ?*anyopaque = null,
};
