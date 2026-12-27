//! GLFW public C ABI types matching glfw3.h exactly (callconv(.c)).
const c = @import("c");
pub const constants = @import("constants.zig");

pub const GLFWwindow = opaque {};
pub const GLFWmonitor = opaque {};
pub const GLFWcursor = opaque {};

pub const GLFWglproc = ?*const fn () callconv(.c) void;
pub const GLFWvkproc = ?*const fn () callconv(.c) void;

pub const GLFWallocatefun = ?*const fn (usize, ?*anyopaque) callconv(.c) ?*anyopaque;
pub const GLFWreallocatefun = ?*const fn (?*anyopaque, usize, ?*anyopaque) callconv(.c) ?*anyopaque;
pub const GLFWdeallocatefun = ?*const fn (?*anyopaque, ?*anyopaque) callconv(.c) void;

pub const GLFWerrorfun = ?*const fn (c_int, [*c]const u8) callconv(.c) void;
pub const GLFWwindowposfun = ?*const fn (?*GLFWwindow, c_int, c_int) callconv(.c) void;
pub const GLFWwindowsizefun = ?*const fn (?*GLFWwindow, c_int, c_int) callconv(.c) void;
pub const GLFWwindowclosefun = ?*const fn (?*GLFWwindow) callconv(.c) void;
pub const GLFWwindowrefreshfun = ?*const fn (?*GLFWwindow) callconv(.c) void;
pub const GLFWwindowfocusfun = ?*const fn (?*GLFWwindow, c_int) callconv(.c) void;
pub const GLFWwindowiconifyfun = ?*const fn (?*GLFWwindow, c_int) callconv(.c) void;
pub const GLFWwindowmaximizefun = ?*const fn (?*GLFWwindow, c_int) callconv(.c) void;
pub const GLFWframebuffersizefun = ?*const fn (?*GLFWwindow, c_int, c_int) callconv(.c) void;
pub const GLFWwindowcontentscalefun = ?*const fn (?*GLFWwindow, f32, f32) callconv(.c) void;
pub const GLFWmousebuttonfun = ?*const fn (?*GLFWwindow, c_int, c_int, c_int) callconv(.c) void;
pub const GLFWcursorposfun = ?*const fn (?*GLFWwindow, f64, f64) callconv(.c) void;
pub const GLFWcursorenterfun = ?*const fn (?*GLFWwindow, c_int) callconv(.c) void;
pub const GLFWscrollfun = ?*const fn (?*GLFWwindow, f64, f64) callconv(.c) void;
pub const GLFWkeyfun = ?*const fn (?*GLFWwindow, c_int, c_int, c_int, c_int) callconv(.c) void;
pub const GLFWcharfun = ?*const fn (?*GLFWwindow, c_uint) callconv(.c) void;
pub const GLFWcharmodsfun = ?*const fn (?*GLFWwindow, c_uint, c_int) callconv(.c) void;
pub const GLFWdropfun = ?*const fn (?*GLFWwindow, c_int, [*c]const [*c]const u8) callconv(.c) void;
pub const GLFWmonitorfun = ?*const fn (?*GLFWmonitor, c_int) callconv(.c) void;
pub const GLFWjoystickfun = ?*const fn (c_int, c_int) callconv(.c) void;

pub const GLFWvidmode = extern struct {
    width: c_int = 0,
    height: c_int = 0,
    redBits: c_int = 0,
    greenBits: c_int = 0,
    blueBits: c_int = 0,
    refreshRate: c_int = 0,
};

pub const GLFWgammaramp = extern struct {
    red: [*c]u16 = null,
    green: [*c]u16 = null,
    blue: [*c]u16 = null,
    size: c_uint = 0,
};

pub const GLFWimage = extern struct {
    width: c_int = 0,
    height: c_int = 0,
    pixels: [*c]u8 = null,
};

pub const GLFWgamepadstate = extern struct {
    buttons: [15]u8 = @splat(0),
    axes: [6]f32 = @splat(0),
};

pub const GLFWallocator = extern struct {
    allocate: GLFWallocatefun = null,
    reallocate: GLFWreallocatefun = null,
    deallocate: GLFWdeallocatefun = null,
    user: ?*anyopaque = null,
};

// GL types used by GLFW internal callbacks
pub const GLenum = c_uint;
pub const GLint = c_int;
pub const GLbitfield = c_uint;
pub const GLubyte = u8;
pub const GLsizei = c_int;
pub const GLclampf = f32;
