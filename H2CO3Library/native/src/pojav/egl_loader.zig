//! Dynamic EGL loader (20 entry points, dlsym-first with eglGetProcAddress fallback).
const std = @import("std");
const c = @import("c");
const environ = @import("environ.zig");

const log = environ.log;
const TAG: [*:0]const u8 = "pojavexec-EGL";

pub export var config: c.EGLConfig = null;

pub const GetProcAddrFn = *const fn ([*:0]const u8) callconv(.c) ?*anyopaque;

pub var eglMakeCurrent_p: ?*const fn (c.EGLDisplay, c.EGLSurface, c.EGLSurface, c.EGLContext) callconv(.c) c.EGLBoolean = null;
pub var eglDestroyContext_p: ?*const fn (c.EGLDisplay, c.EGLContext) callconv(.c) c.EGLBoolean = null;
pub var eglDestroySurface_p: ?*const fn (c.EGLDisplay, c.EGLSurface) callconv(.c) c.EGLBoolean = null;
pub var eglTerminate_p: ?*const fn (c.EGLDisplay) callconv(.c) c.EGLBoolean = null;
pub var eglReleaseThread_p: ?*const fn () callconv(.c) c.EGLBoolean = null;
pub var eglGetCurrentContext_p: ?*const fn () callconv(.c) c.EGLContext = null;
pub var eglGetDisplay_p: ?*const fn (c.EGLNativeDisplayType) callconv(.c) c.EGLDisplay = null;
pub var eglInitialize_p: ?*const fn (c.EGLDisplay, [*c]c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean = null;
pub var eglChooseConfig_p: ?*const fn (c.EGLDisplay, [*c]const c.EGLint, [*c]c.EGLConfig, c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean = null;
pub var eglGetConfigAttrib_p: ?*const fn (c.EGLDisplay, c.EGLConfig, c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean = null;
pub var eglBindAPI_p: ?*const fn (c.EGLenum) callconv(.c) c.EGLBoolean = null;
pub var eglCreatePbufferSurface_p: ?*const fn (c.EGLDisplay, c.EGLConfig, [*c]const c.EGLint) callconv(.c) c.EGLSurface = null;
pub var eglCreateWindowSurface_p: ?*const fn (c.EGLDisplay, c.EGLConfig, c.EGLNativeWindowType, [*c]const c.EGLint) callconv(.c) c.EGLSurface = null;
pub var eglSwapBuffers_p: ?*const fn (c.EGLDisplay, c.EGLSurface) callconv(.c) c.EGLBoolean = null;
pub var eglGetError_p: ?*const fn () callconv(.c) c.EGLint = null;
pub var eglCreateContext_p: ?*const fn (c.EGLDisplay, c.EGLConfig, c.EGLContext, [*c]const c.EGLint) callconv(.c) c.EGLContext = null;
pub var eglSwapInterval_p: ?*const fn (c.EGLDisplay, c.EGLint) callconv(.c) c.EGLBoolean = null;
pub var eglGetCurrentSurface_p: ?*const fn (c.EGLint) callconv(.c) c.EGLSurface = null;
pub var eglQuerySurface_p: ?*const fn (c.EGLDisplay, c.EGLSurface, c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean = null;
pub var eglGetProcAddress_p: ?GetProcAddrFn = null;

pub var g_EglDisplay: c.EGLDisplay = null;
var g_handle: ?*anyopaque = null;
var loaded: bool = false;
var load_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

fn resolveOne(
    comptime T: type,
    handle: ?*anyopaque,
    gp: ?GetProcAddrFn,
    comptime name: [*:0]const u8,
) ?T {
    if (c.dlsym(handle, name)) |sym| {
        return @ptrCast(@alignCast(sym));
    }
    if (gp) |g| {
        if (g(name)) |sym| {
            return @ptrCast(@alignCast(sym));
        }
    }
    return null;
}

fn clearAllPointers() void {
    eglMakeCurrent_p = null;
    eglDestroyContext_p = null;
    eglDestroySurface_p = null;
    eglTerminate_p = null;
    eglReleaseThread_p = null;
    eglGetCurrentContext_p = null;
    eglGetDisplay_p = null;
    eglInitialize_p = null;
    eglChooseConfig_p = null;
    eglGetConfigAttrib_p = null;
    eglBindAPI_p = null;
    eglCreatePbufferSurface_p = null;
    eglCreateWindowSurface_p = null;
    eglSwapBuffers_p = null;
    eglGetError_p = null;
    eglCreateContext_p = null;
    eglSwapInterval_p = null;
    eglGetCurrentSurface_p = null;
    eglQuerySurface_p = null;
    eglGetProcAddress_p = null;
}

pub fn isLoaded() bool {
    return loaded;
}

pub fn allLoaded() bool {
    return eglMakeCurrent_p != null and
        eglDestroyContext_p != null and
        eglDestroySurface_p != null and
        eglTerminate_p != null and
        eglReleaseThread_p != null and
        eglGetCurrentContext_p != null and
        eglGetDisplay_p != null and
        eglInitialize_p != null and
        eglChooseConfig_p != null and
        eglGetConfigAttrib_p != null and
        eglBindAPI_p != null and
        eglCreatePbufferSurface_p != null and
        eglCreateWindowSurface_p != null and
        eglSwapBuffers_p != null and
        eglGetError_p != null and
        eglCreateContext_p != null and
        eglSwapInterval_p != null and
        eglGetCurrentSurface_p != null and
        eglQuerySurface_p != null and
        eglGetProcAddress_p != null;
}

pub fn loadEgl() bool {
    _ = c.pthread_mutex_lock(&load_mutex);
    defer _ = c.pthread_mutex_unlock(&load_mutex);

    if (loaded and allLoaded() and g_handle != null) return true;
    loaded = false;
    clearAllPointers();

    const flags = c.RTLD_LOCAL | c.RTLD_LAZY;
    var handle: ?*anyopaque = null;

    const gles = c.getenv("LIBGL_GLES");
    if (gles != null and std.mem.startsWith(u8, std.mem.span(@as([*:0]u8, @ptrCast(gles))), "libGLESv2_angle.so")) {
        handle = c.dlopen("libEGL_angle.so", flags);
    }
    if (handle == null) {
        const custom = c.getenv("POJAVEXEC_EGL");
        if (custom != null) handle = c.dlopen(custom, flags);
    }
    if (handle == null) {
        handle = c.dlopen("libEGL.so", flags);
    }
    if (handle == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "failed to dlopen libEGL", .{});
        return false;
    }

    var gp: ?GetProcAddrFn = null;
    if (c.dlsym(handle, "eglGetProcAddress")) |sym| {
        gp = @ptrCast(@alignCast(sym));
    }
    if (gp == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglGetProcAddress not found in EGL library", .{});
        _ = c.dlclose(handle);
        return false;
    }

    const h = handle.?;
    eglMakeCurrent_p = resolveOne(@TypeOf(eglMakeCurrent_p.?), h, gp, "eglMakeCurrent");
    eglDestroyContext_p = resolveOne(@TypeOf(eglDestroyContext_p.?), h, gp, "eglDestroyContext");
    eglDestroySurface_p = resolveOne(@TypeOf(eglDestroySurface_p.?), h, gp, "eglDestroySurface");
    eglTerminate_p = resolveOne(@TypeOf(eglTerminate_p.?), h, gp, "eglTerminate");
    eglReleaseThread_p = resolveOne(@TypeOf(eglReleaseThread_p.?), h, gp, "eglReleaseThread");
    eglGetCurrentContext_p = resolveOne(@TypeOf(eglGetCurrentContext_p.?), h, gp, "eglGetCurrentContext");
    eglGetDisplay_p = resolveOne(@TypeOf(eglGetDisplay_p.?), h, gp, "eglGetDisplay");
    eglInitialize_p = resolveOne(@TypeOf(eglInitialize_p.?), h, gp, "eglInitialize");
    eglChooseConfig_p = resolveOne(@TypeOf(eglChooseConfig_p.?), h, gp, "eglChooseConfig");
    eglGetConfigAttrib_p = resolveOne(@TypeOf(eglGetConfigAttrib_p.?), h, gp, "eglGetConfigAttrib");
    eglBindAPI_p = resolveOne(@TypeOf(eglBindAPI_p.?), h, gp, "eglBindAPI");
    eglCreatePbufferSurface_p = resolveOne(@TypeOf(eglCreatePbufferSurface_p.?), h, gp, "eglCreatePbufferSurface");
    eglCreateWindowSurface_p = resolveOne(@TypeOf(eglCreateWindowSurface_p.?), h, gp, "eglCreateWindowSurface");
    eglSwapBuffers_p = resolveOne(@TypeOf(eglSwapBuffers_p.?), h, gp, "eglSwapBuffers");
    eglGetError_p = resolveOne(@TypeOf(eglGetError_p.?), h, gp, "eglGetError");
    eglCreateContext_p = resolveOne(@TypeOf(eglCreateContext_p.?), h, gp, "eglCreateContext");
    eglSwapInterval_p = resolveOne(@TypeOf(eglSwapInterval_p.?), h, gp, "eglSwapInterval");
    eglGetCurrentSurface_p = resolveOne(@TypeOf(eglGetCurrentSurface_p.?), h, gp, "eglGetCurrentSurface");
    eglQuerySurface_p = resolveOne(@TypeOf(eglQuerySurface_p.?), h, gp, "eglQuerySurface");

    // 20th entry is eglGetProcAddress itself.
    eglGetProcAddress_p = gp;

    if (!allLoaded()) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "one or more required EGL symbols are missing", .{});
        clearAllPointers();
        _ = c.dlclose(h);
        return false;
    }

    // Keep the library handle open for the life of the process.
    g_handle = h;
    loaded = true;
    return true;
}
