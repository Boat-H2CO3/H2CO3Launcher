//! Adreno GPU detection via dynamically loaded libEGL.so / libGLESv2.so.
//! - Does not link libEGL/libGLESv2 (not in DT_NEEDED; loaded with dlopen/dlsym).
//! - Saves caller's current context, draw/read surfaces, and current API, then restores them.
//! - Falls back from ES3 context to ES2 context.
//! - Never calls eglTerminate on the shared display.
const std = @import("std");
const c = @import("c");
const common = @import("common");

const EGLDisplayT = ?*anyopaque;
const EGLContextT = ?*anyopaque;
const EGLSurfaceT = ?*anyopaque;
const EGLConfigT = ?*anyopaque;

const GetDisplayFn = *const fn (c.EGLNativeDisplayType) callconv(.c) EGLDisplayT;
const InitializeFn = *const fn (EGLDisplayT, [*c]c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean;
const ChooseConfigFn = *const fn (EGLDisplayT, [*c]const c.EGLint, [*c]EGLConfigT, c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean;
const CreateContextFn = *const fn (EGLDisplayT, EGLConfigT, EGLContextT, [*c]const c.EGLint) callconv(.c) EGLContextT;
const DestroyContextFn = *const fn (EGLDisplayT, EGLContextT) callconv(.c) c.EGLBoolean;
const MakeCurrentFn = *const fn (EGLDisplayT, EGLSurfaceT, EGLSurfaceT, EGLContextT) callconv(.c) c.EGLBoolean;
const GetCurrentContextFn = *const fn () callconv(.c) EGLContextT;
const GetCurrentSurfaceFn = *const fn (c.EGLint) callconv(.c) EGLSurfaceT;
const QueryApiFn = *const fn () callconv(.c) c_uint;
const BindApiFn = *const fn (c_uint) callconv(.c) c.EGLBoolean;
const CreatePbufferSurfaceFn = *const fn (EGLDisplayT, EGLConfigT, [*c]const c.EGLint) callconv(.c) EGLSurfaceT;
const DestroySurfaceFn = *const fn (EGLDisplayT, EGLSurfaceT) callconv(.c) c.EGLBoolean;
const GetErrorFn = *const fn () callconv(.c) c.EGLint;
const GetProcAddressFn = *const fn ([*:0]const u8) callconv(.c) ?*anyopaque;
const GlGetStringFn = *const fn (c_uint) callconv(.c) [*c]const u8;

const GL_VENDOR: c_uint = 0x1F00;
const GL_RENDERER: c_uint = 0x1F01;

var egl_lib: ?*anyopaque = null;
var gles_lib: ?*anyopaque = null;
var libs_once: c.pthread_once_t = 0;

fn initLibs() callconv(.c) void {
    egl_lib = c.dlopen("libEGL.so", c.RTLD_NOW | c.RTLD_LOCAL);
    gles_lib = c.dlopen("libGLESv2.so", c.RTLD_NOW | c.RTLD_LOCAL);
}

fn symEgl(comptime T: type, name: [*:0]const u8, gpa: ?GetProcAddressFn) ?T {
    _ = c.dlerror();
    var p: ?*anyopaque = if (egl_lib != null) c.dlsym(egl_lib, name) else null;
    if (p == null) {
        _ = c.dlerror();
        if (gpa) |gpa_fn| p = gpa_fn(name);
    }
    if (p == null) return null;
    return @ptrCast(@alignCast(p.?));
}

fn symGles(comptime T: type, name: [*:0]const u8) ?T {
    if (gles_lib == null) return null;
    _ = c.dlerror();
    const p = c.dlsym(gles_lib, name);
    if (p == null) return null;
    return @ptrCast(@alignCast(p.?));
}

pub fn checkAdreno() bool {
    _ = c.pthread_once(&libs_once, &initLibs);
    if (egl_lib == null or gles_lib == null) return false;

    const get_proc: ?GetProcAddressFn = symEgl(GetProcAddressFn, "eglGetProcAddress", null);

    const eglGetDisplay = symEgl(GetDisplayFn, "eglGetDisplay", get_proc) orelse return false;
    const eglInitialize = symEgl(InitializeFn, "eglInitialize", get_proc) orelse return false;
    const eglChooseConfig = symEgl(ChooseConfigFn, "eglChooseConfig", get_proc) orelse return false;
    const eglCreateContext = symEgl(CreateContextFn, "eglCreateContext", get_proc) orelse return false;
    const eglDestroyContext = symEgl(DestroyContextFn, "eglDestroyContext", get_proc) orelse return false;
    const eglMakeCurrent = symEgl(MakeCurrentFn, "eglMakeCurrent", get_proc) orelse return false;
    const eglGetCurrentContext = symEgl(GetCurrentContextFn, "eglGetCurrentContext", get_proc) orelse return false;
    const eglGetCurrentSurface = symEgl(GetCurrentSurfaceFn, "eglGetCurrentSurface", get_proc) orelse return false;
    const eglQueryAPI = symEgl(QueryApiFn, "eglQueryAPI", get_proc) orelse return false;
    const eglBindAPI = symEgl(BindApiFn, "eglBindAPI", get_proc);
    const eglCreatePbufferSurface = symEgl(CreatePbufferSurfaceFn, "eglCreatePbufferSurface", get_proc);
    const eglDestroySurface = symEgl(DestroySurfaceFn, "eglDestroySurface", get_proc);
    const eglGetError = symEgl(GetErrorFn, "eglGetError", get_proc);
    const glGetString = symGles(GlGetStringFn, "glGetString") orelse return false;

    const dpy = eglGetDisplay(null); // EGL_DEFAULT_DISPLAY
    if (dpy == null) return false;

    if (eglInitialize(dpy, null, null) != 1) return false;

    // Save caller's EGL state so we never clobber a game/renderer context.
    const prev_ctx = eglGetCurrentContext();
    const prev_draw = eglGetCurrentSurface(@intCast(c.EGL_DRAW));
    const prev_read = eglGetCurrentSurface(@intCast(c.EGL_READ));
    const prev_api = eglQueryAPI();

    // Try ES3 renderable bit first, then ES2 renderable bit.
    const renderable_bits = [_]c.EGLint{ @intCast(c.EGL_OPENGL_ES3_BIT), @intCast(c.EGL_OPENGL_ES2_BIT) };
    var chosen_cfg: EGLConfigT = null;
    for (renderable_bits) |rbit| {
        var attrs = [_]c.EGLint{
            @intCast(c.EGL_RED_SIZE), 8,
            @intCast(c.EGL_GREEN_SIZE), 8,
            @intCast(c.EGL_BLUE_SIZE), 8,
            @intCast(c.EGL_ALPHA_SIZE), 8,
            @intCast(c.EGL_DEPTH_SIZE), 24,
            @intCast(c.EGL_SURFACE_TYPE), @intCast(c.EGL_PBUFFER_BIT),
            @intCast(c.EGL_RENDERABLE_TYPE), rbit,
            @intCast(c.EGL_NONE),
        };
        var num_configs: c.EGLint = 0;
        if (eglChooseConfig(dpy, &attrs, null, 0, &num_configs) == 1 and num_configs > 0) {
            var picked: EGLConfigT = null;
            var got: c.EGLint = 0;
            if (eglChooseConfig(dpy, &attrs, &picked, 1, &got) == 1 and got > 0 and picked != null) {
                chosen_cfg = picked;
                break;
            }
        }
    }
    if (chosen_cfg == null) return false;

    // ES3 context first, fall back to ES2.
    var ctx: EGLContextT = null;
    const versions = [_]c.EGLint{ 3, 2 };
    for (versions) |ver| {
        var ctx_attrs = [_]c.EGLint{ @intCast(c.EGL_CONTEXT_CLIENT_VERSION), ver, @intCast(c.EGL_NONE) };
        _ = eglGetError;
        ctx = eglCreateContext(dpy, chosen_cfg, null, &ctx_attrs);
        if (ctx != null) break;
    }
    if (ctx == null) return false;

    // Make current: prefer surfaceless, fall back to a tiny 1x1 pbuffer surface.
    var temp_surf: EGLSurfaceT = null;
    var made_current = eglMakeCurrent(dpy, null, null, ctx) == 1;
    if (!made_current and eglCreatePbufferSurface != null) {
        var pb_attrs = [_]c.EGLint{ 0x3057, 1, 0x3056, 1, @intCast(c.EGL_NONE) }; // EGL_WIDTH, EGL_HEIGHT
        temp_surf = eglCreatePbufferSurface.?(dpy, chosen_cfg, &pb_attrs);
        if (temp_surf != null) {
            made_current = eglMakeCurrent(dpy, temp_surf, temp_surf, ctx) == 1;
        }
    }

    var is_adreno = false;
    if (made_current) {
        const vendor_ptr = glGetString(GL_VENDOR);
        const renderer_ptr = glGetString(GL_RENDERER);
        const vendor: []const u8 = if (vendor_ptr != null) std.mem.span(vendor_ptr) else "";
        const renderer: []const u8 = if (renderer_ptr != null) std.mem.span(renderer_ptr) else "";
        const vendor_ok = std.mem.eql(u8, vendor, "Qualcomm") or std.mem.indexOf(u8, vendor, "Qualcomm") != null;
        const renderer_has_adreno = std.mem.indexOf(u8, renderer, "Adreno") != null;
        is_adreno = vendor_ok and renderer_has_adreno;
        if (renderer_has_adreno) {
            common.log.logcat(common.log.ANDROID_LOG_INFO, "driver_helper", "checkAdrenoGraphics: vendor={s} renderer={s}", .{ vendor, renderer });
        }
    }

    // Restore caller's EGL API and context/surfaces BEFORE destroying our temp context/surface.
    if (eglBindAPI) |bind_api| _ = bind_api(prev_api);
    _ = eglMakeCurrent(dpy, prev_draw, prev_read, prev_ctx);
    if (temp_surf != null and eglDestroySurface != null) {
        _ = eglDestroySurface.?(dpy, temp_surf);
    }
    _ = eglDestroyContext(dpy, ctx);
    // Intentionally NO eglTerminate: display is shared process-wide.

    return is_adreno;
}
