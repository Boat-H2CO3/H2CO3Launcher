//! Dynamic OSMesa loader (10 required entry points + OSMesaGetProcAddress).
const std = @import("std");
const c = @import("c");
const environ = @import("environ.zig");

const log = environ.log;
const TAG: [*:0]const u8 = "pojavexec-OSMesa";

pub const GL_RGBA: c_uint = 0x1908;
pub const GL_RGB: c_uint = 0x1907;
pub const GL_UNSIGNED_BYTE: c_uint = 0x1401;
pub const GL_INT: c_uint = 0x1404;
pub const GL_VENDOR: c_uint = 0x1F00;
pub const GL_RENDERER: c_uint = 0x1F01;
pub const GL_COLOR_BUFFER_BIT: c_uint = 0x4000;
pub const OSMESA_ROW_LENGTH: c_int = 0x10;
pub const OSMESA_Y_UP: c_int = 0x11;

pub const GetProcAddrFn = *const fn ([*:0]const u8) callconv(.c) ?*anyopaque;

pub var OSMesaMakeCurrent_p: ?*const fn (?*anyopaque, ?*anyopaque, c_uint, c_int, c_int) callconv(.c) u8 = null;
pub var OSMesaGetCurrentContext_p: ?*const fn () callconv(.c) ?*anyopaque = null;
pub var OSMesaCreateContext_p: ?*const fn (c_uint, ?*anyopaque) callconv(.c) ?*anyopaque = null;
pub var OSMesaDestroyContext_p: ?*const fn (?*anyopaque) callconv(.c) void = null;
pub var OSMesaPixelStore_p: ?*const fn (c_int, c_int) callconv(.c) void = null;
pub var glGetString_p: ?*const fn (c_uint) callconv(.c) [*c]const u8 = null;
pub var glFinish_p: ?*const fn () callconv(.c) void = null;
pub var glClearColor_p: ?*const fn (f32, f32, f32, f32) callconv(.c) void = null;
pub var glClear_p: ?*const fn (c_uint) callconv(.c) void = null;
pub var glReadPixels_p: ?*const fn (c_int, c_int, c_int, c_int, c_uint, c_uint, ?*anyopaque) callconv(.c) void = null;
pub var OSMesaGetProcAddress_p: ?GetProcAddrFn = null;

var loaded: bool = false;
var g_handle: ?*anyopaque = null;
var loaded_name_buf: [256]u8 = std.mem.zeroes([256]u8);
var loaded_name_len: usize = 0;
var load_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

fn resolveOne(
    comptime T: type,
    handle: ?*anyopaque,
    gp: ?GetProcAddrFn,
    comptime name: [*:0]const u8,
) ?T {
    if (c.dlsym(handle, name)) |sym| return @ptrCast(@alignCast(sym));
    if (gp) |g| {
        if (g(name)) |sym| return @ptrCast(@alignCast(sym));
    }
    return null;
}

fn clearAll() void {
    OSMesaMakeCurrent_p = null;
    OSMesaGetCurrentContext_p = null;
    OSMesaCreateContext_p = null;
    OSMesaDestroyContext_p = null;
    OSMesaPixelStore_p = null;
    glGetString_p = null;
    glFinish_p = null;
    glClearColor_p = null;
    glClear_p = null;
    glReadPixels_p = null;
    OSMesaGetProcAddress_p = null;
}

fn allLoaded() bool {
    return OSMesaMakeCurrent_p != null and
        OSMesaGetCurrentContext_p != null and
        OSMesaCreateContext_p != null and
        OSMesaDestroyContext_p != null and
        OSMesaPixelStore_p != null and
        glGetString_p != null and
        glFinish_p != null and
        glClearColor_p != null and
        glClear_p != null and
        glReadPixels_p != null and
        OSMesaGetProcAddress_p != null;
}

pub fn loadOsMesa() bool {
    _ = c.pthread_mutex_lock(&load_mutex);
    defer _ = c.pthread_mutex_unlock(&load_mutex);

    var desired_slice: []const u8 = "libOSMesa_8.so";
    if (environ.getConfigRenderer() == environ.RENDERER_VIRGL) {
        desired_slice = "libOSMesa_81.so";
    } else if (c.getenv("LIB_MESA_NAME")) |lib_name| {
        const s = std.mem.span(@as([*:0]u8, @ptrCast(lib_name)));
        if (s.len > 0) desired_slice = s;
    }

    if (loaded and allLoaded() and g_handle != null) {
        if (std.mem.eql(u8, loaded_name_buf[0..loaded_name_len], desired_slice)) return true;
    }

    if (desired_slice.len >= loaded_name_buf.len) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "LIB_MESA_NAME too long", .{});
        return false;
    }

    const name_z = std.fmt.bufPrintSentinel(&loaded_name_buf, "{s}", .{desired_slice}, 0) catch return false;
    const handle = c.dlopen(name_z.ptr, c.RTLD_LOCAL | c.RTLD_LAZY) orelse {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "failed to dlopen OSMesa library: {s}", .{desired_slice});
        return false;
    };

    loaded = false;
    clearAll();

    var gp: ?GetProcAddrFn = null;
    if (c.dlsym(handle, "OSMesaGetProcAddress")) |sym| gp = @ptrCast(@alignCast(sym));
    if (gp == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "OSMesaGetProcAddress missing", .{});
        _ = c.dlclose(handle);
        return false;
    }

    const h = handle;
    OSMesaGetProcAddress_p = gp;
    OSMesaMakeCurrent_p = resolveOne(@TypeOf(OSMesaMakeCurrent_p.?), h, gp, "OSMesaMakeCurrent");
    OSMesaGetCurrentContext_p = resolveOne(@TypeOf(OSMesaGetCurrentContext_p.?), h, gp, "OSMesaGetCurrentContext");
    OSMesaCreateContext_p = resolveOne(@TypeOf(OSMesaCreateContext_p.?), h, gp, "OSMesaCreateContext");
    OSMesaDestroyContext_p = resolveOne(@TypeOf(OSMesaDestroyContext_p.?), h, gp, "OSMesaDestroyContext");
    OSMesaPixelStore_p = resolveOne(@TypeOf(OSMesaPixelStore_p.?), h, gp, "OSMesaPixelStore");
    glGetString_p = resolveOne(@TypeOf(glGetString_p.?), h, gp, "glGetString");
    glFinish_p = resolveOne(@TypeOf(glFinish_p.?), h, gp, "glFinish");
    glClearColor_p = resolveOne(@TypeOf(glClearColor_p.?), h, gp, "glClearColor");
    glClear_p = resolveOne(@TypeOf(glClear_p.?), h, gp, "glClear");
    glReadPixels_p = resolveOne(@TypeOf(glReadPixels_p.?), h, gp, "glReadPixels");

    if (!allLoaded()) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "missing required OSMesa symbols", .{});
        clearAll();
        _ = c.dlclose(handle);
        return false;
    }

    @memcpy(loaded_name_buf[0..desired_slice.len], desired_slice);
    loaded_name_len = desired_slice.len;
    loaded_name_buf[loaded_name_len] = 0;
    g_handle = h;
    loaded = true;
    return true;
}
