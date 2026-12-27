//! EGL dynamic loading and context management (libEGL loaded via dlopen/dlsym).
const std = @import("std");
const st = @import("state.zig");
const c = st.c;
const K = st.K;
const gt = st.gt;
const common = st.common;

pub const EGL_BLUE_SIZE: c.EGLint = 0x3022;
pub const EGL_GREEN_SIZE: c.EGLint = 0x3023;
pub const EGL_RED_SIZE: c.EGLint = 0x3024;
pub const EGL_ALPHA_SIZE: c.EGLint = 0x3021;
pub const EGL_DEPTH_SIZE: c.EGLint = 0x3025;
pub const EGL_SURFACE_TYPE: c.EGLint = 0x3033;
pub const EGL_WINDOW_BIT: c.EGLint = 0x0004;
pub const EGL_PIXMAP_BIT: c.EGLint = 0x0001;
pub const EGL_RENDERABLE_TYPE: c.EGLint = 0x3040;
pub const EGL_OPENGL_ES2_BIT: c.EGLint = 0x0004;
pub const EGL_OPENGL_ES3_BIT_KHR: c.EGLint = 0x00000040;
pub const EGL_NONE: c.EGLint = 0x3038;
pub const EGL_EXTENSIONS: c.EGLint = 0x3055;
pub const EGL_CONTEXT_CLIENT_VERSION: c.EGLint = 0x3098;
pub const EGL_OPENGL_ES_API: c.EGLenum = 0x30A0;
pub const EGL_OPENGL_API: c.EGLenum = 0x30A2;
pub const EGL_NATIVE_VISUAL_ID: c.EGLint = 0x302E;
pub const EGL_SUCCESS: c.EGLint = 0x3000;

pub const GetConfigAttribFn = fn (c.EGLDisplay, c.EGLConfig, c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean;
pub const GetConfigsFn = fn (c.EGLDisplay, [*c]c.EGLConfig, c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean;
pub const ChooseConfigFn = fn (c.EGLDisplay, [*c]const c.EGLint, [*c]c.EGLConfig, c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean;
pub const GetDisplayFn = fn (c.EGLNativeDisplayType) callconv(.c) c.EGLDisplay;
pub const GetErrorFn = fn () callconv(.c) c.EGLint;
pub const InitializeFn = fn (c.EGLDisplay, [*c]c.EGLint, [*c]c.EGLint) callconv(.c) c.EGLBoolean;
pub const TerminateFn = fn (c.EGLDisplay) callconv(.c) c.EGLBoolean;
pub const BindAPIFn = fn (c.EGLenum) callconv(.c) c.EGLBoolean;
pub const CreateContextFn = fn (c.EGLDisplay, c.EGLConfig, c.EGLContext, [*c]const c.EGLint) callconv(.c) c.EGLContext;
pub const DestroySurfaceFn = fn (c.EGLDisplay, c.EGLSurface) callconv(.c) c.EGLBoolean;
pub const DestroyContextFn = fn (c.EGLDisplay, c.EGLContext) callconv(.c) c.EGLBoolean;
pub const CreateWindowSurfaceFn = fn (c.EGLDisplay, c.EGLConfig, c.EGLNativeWindowType, [*c]const c.EGLint) callconv(.c) c.EGLSurface;
pub const MakeCurrentFn = fn (c.EGLDisplay, c.EGLSurface, c.EGLSurface, c.EGLContext) callconv(.c) c.EGLBoolean;
pub const SwapBuffersFn = fn (c.EGLDisplay, c.EGLSurface) callconv(.c) c.EGLBoolean;
pub const SwapIntervalFn = fn (c.EGLDisplay, c.EGLint) callconv(.c) c.EGLBoolean;
pub const QueryStringFn = fn (c.EGLDisplay, c.EGLint) callconv(.c) [*c]const u8;
pub const GetProcAddressFn = fn ([*c]const u8) callconv(.c) gt.GLFWglproc;

pub const EglState = struct {
    handle: ?*anyopaque = null,
    initialized: bool = false,
    display: c.EGLDisplay = null,
    major: c.EGLint = 0,
    minor: c.EGLint = 0,
    prefix_lib: bool = true,

    // Library handles kept open until terminateEGL so per-window destroy never unloads code in use.
    client_lib: ?*anyopaque = null, // LIBGL_NAME (e.g. libgl4es_114.so), searched first in getProcAddress
    gles_client: ?*anyopaque = null, // shared GLES client library

    KHR_create_context: bool = false,
    KHR_create_context_no_error: bool = false,
    KHR_gl_colorspace: bool = false,
    KHR_get_all_proc_addresses: bool = false,
    KHR_context_flush_control: bool = false,

    GetConfigAttrib: ?*const GetConfigAttribFn = null,
    GetConfigs: ?*const GetConfigsFn = null,
    ChooseConfig: ?*const ChooseConfigFn = null,
    GetDisplay: ?*const GetDisplayFn = null,
    GetError: ?*const GetErrorFn = null,
    Initialize: ?*const InitializeFn = null,
    Terminate: ?*const TerminateFn = null,
    BindAPI: ?*const BindAPIFn = null,
    CreateContext: ?*const CreateContextFn = null,
    DestroySurface: ?*const DestroySurfaceFn = null,
    DestroyContext: ?*const DestroyContextFn = null,
    CreateWindowSurface: ?*const CreateWindowSurfaceFn = null,
    MakeCurrent: ?*const MakeCurrentFn = null,
    SwapBuffers: ?*const SwapBuffersFn = null,
    SwapInterval: ?*const SwapIntervalFn = null,
    QueryString: ?*const QueryStringFn = null,
    GetProcAddress: ?*const GetProcAddressFn = null,
};

pub var E: EglState = .{};

/// ZRender backend mode: native GLES3 window surface, no GL4ES translation layer.
pub fn isZRender() bool {
    if (st.envEq("LIBGL_STRING", "ZRender")) return true;
    if (st.envZ("LIBGL_NAME")) |libgl| {
        if (std.mem.indexOf(u8, std.mem.span(libgl), "libzrender.so") != null) return true;
    }
    return false;
}

fn eglErrCode() c_int {
    if (E.GetError) |f| return @intCast(f());
    return 0;
}

pub fn extensionSupportedEGL(ext: [*c]const u8) callconv(.c) c_int {
    if (ext == null or E.QueryString == null or E.display == null) return K.GLFW_FALSE;
    const exts = E.QueryString.?(E.display, EGL_EXTENSIONS);
    if (exts == null) return K.GLFW_FALSE;
    return if (st.extensionInString(std.mem.span(ext), exts)) K.GLFW_TRUE else K.GLFW_FALSE;
}

pub fn getProcAddressEGL(procname: [*c]const u8) callconv(.c) gt.GLFWglproc {
    if (procname == null) return null;
    if (E.client_lib) |h| {
        if (c.dlsym(h, procname)) |p| return @ptrCast(@alignCast(p));
    }
    if (E.gles_client) |h| {
        if (c.dlsym(h, procname)) |p| return @ptrCast(@alignCast(p));
    }
    if (E.GetProcAddress) |f| {
        if (f(procname)) |p| return @ptrCast(p);
    }
    if (E.handle) |h| {
        if (c.dlsym(h, procname)) |p| return @ptrCast(@alignCast(p));
    }
    return null;
}

pub fn initEGL() bool {
    if (E.handle != null and E.display != null) return true;

    const zr = isZRender();
    const angle = if (zr) false else st.envPrefix("LIBGL_GLES", "libGLESv2_angle.so");
    const first_name: ?[*:0]const u8 = if (zr) "libEGL.so" else if (angle) "libEGL_angle.so" else st.envZ("LIBGL_NAME");
    const sonames = [_]?[*:0]const u8{ first_name, "libEGL.so" };

    for (sonames) |sn_opt| {
        if (sn_opt) |sn| {
            E.handle = st.xdlopen(sn, c.RTLD_LAZY | c.RTLD_GLOBAL);
            if (E.handle != null) {
                E.prefix_lib = std.mem.startsWith(u8, std.mem.span(sn), "lib");
                break;
            }
        }
    }

    if (E.handle == null) {
        st.setError(K.GLFW_API_UNAVAILABLE, "EGL: Library not found");
        return false;
    }

    if (E.client_lib == null) {
        if (st.envZ("LIBGL_NAME")) |libgl| {
            E.client_lib = st.xdlopen(libgl, c.RTLD_LAZY | c.RTLD_GLOBAL);
        }
    }

    const h = E.handle;
    E.GetConfigAttrib = st.dlsymCast(GetConfigAttribFn, h, "eglGetConfigAttrib");
    E.GetConfigs = st.dlsymCast(GetConfigsFn, h, "eglGetConfigs");
    E.ChooseConfig = st.dlsymCast(ChooseConfigFn, h, "eglChooseConfig");
    E.GetDisplay = st.dlsymCast(GetDisplayFn, h, "eglGetDisplay");
    E.GetError = st.dlsymCast(GetErrorFn, h, "eglGetError");
    E.Initialize = st.dlsymCast(InitializeFn, h, "eglInitialize");
    E.Terminate = st.dlsymCast(TerminateFn, h, "eglTerminate");
    E.BindAPI = st.dlsymCast(BindAPIFn, h, "eglBindAPI");
    E.CreateContext = st.dlsymCast(CreateContextFn, h, "eglCreateContext");
    E.DestroySurface = st.dlsymCast(DestroySurfaceFn, h, "eglDestroySurface");
    E.DestroyContext = st.dlsymCast(DestroyContextFn, h, "eglDestroyContext");
    E.CreateWindowSurface = st.dlsymCast(CreateWindowSurfaceFn, h, "eglCreateWindowSurface");
    E.MakeCurrent = st.dlsymCast(MakeCurrentFn, h, "eglMakeCurrent");
    E.SwapBuffers = st.dlsymCast(SwapBuffersFn, h, "eglSwapBuffers");
    E.SwapInterval = st.dlsymCast(SwapIntervalFn, h, "eglSwapInterval");
    E.QueryString = st.dlsymCast(QueryStringFn, h, "eglQueryString");
    E.GetProcAddress = st.dlsymCast(GetProcAddressFn, h, "eglGetProcAddress");

    if (E.GetConfigAttrib == null or
        E.GetConfigs == null or
        E.ChooseConfig == null or
        E.GetDisplay == null or
        E.GetError == null or
        E.Initialize == null or
        E.Terminate == null or
        E.BindAPI == null or
        E.CreateContext == null or
        E.DestroySurface == null or
        E.DestroyContext == null or
        E.CreateWindowSurface == null or
        E.MakeCurrent == null or
        E.SwapBuffers == null or
        E.SwapInterval == null or
        E.QueryString == null or
        E.GetProcAddress == null)
    {
        st.setError(K.GLFW_PLATFORM_ERROR, "EGL: Failed to load required entry points");
        terminateEGL();
        return false;
    }

    E.display = E.GetDisplay.?(null);
    if (E.display == null) {
        st.setErrorFmt(K.GLFW_API_UNAVAILABLE, "EGL: Failed to get EGL display: {x}", .{eglErrCode()});
        terminateEGL();
        return false;
    }

    if (E.Initialize.?(E.display, &E.major, &E.minor) == 0) {
        st.setErrorFmt(K.GLFW_API_UNAVAILABLE, "EGL: Failed to initialize EGL: {x}", .{eglErrCode()});
        terminateEGL();
        return false;
    }

    E.initialized = true;
    E.KHR_create_context = extensionSupportedEGL("EGL_KHR_create_context") != 0;
    E.KHR_create_context_no_error = extensionSupportedEGL("EGL_KHR_create_context_no_error") != 0;
    E.KHR_gl_colorspace = extensionSupportedEGL("EGL_KHR_gl_colorspace") != 0;
    E.KHR_get_all_proc_addresses = extensionSupportedEGL("EGL_KHR_get_all_proc_addresses") != 0;
    E.KHR_context_flush_control = extensionSupportedEGL("EGL_KHR_context_flush_control") != 0;

    return true;
}

pub fn terminateEGL() void {
    if (E.display != null and E.Terminate != null) {
        _ = E.Terminate.?(E.display);
    }
    E.display = null;
    E.initialized = false;
    if (E.handle) |h| {
        _ = c.dlclose(h);
    }
    if (E.client_lib) |h| {
        _ = c.dlclose(h);
    }
    if (E.gles_client) |h| {
        _ = c.dlclose(h);
    }
    E = .{};
}

pub fn loadCommonGlProcs(ctx: *st.Context) void {
    const gpa = ctx.getProcAddress orelse return;
    if (gpa("glGetString")) |p| ctx.GetString = @ptrCast(p) else ctx.GetString = null;
    if (gpa("glGetIntegerv")) |p| ctx.GetIntegerv = @ptrCast(p) else ctx.GetIntegerv = null;
    if (gpa("glGetStringi")) |p| ctx.GetStringi = @ptrCast(p) else ctx.GetStringi = null;
    if (gpa("glFinish")) |p| ctx.Finish = @ptrCast(p) else ctx.Finish = null;
    if (gpa("glClear")) |p| ctx.Clear = @ptrCast(p) else ctx.Clear = null;
    if (gpa("glClearColor")) |p| ctx.ClearColor = @ptrCast(p) else ctx.ClearColor = null;
}

var gl4es_once: c.pthread_once_t = 0;

fn gl4esiGetDisplayDimensions(width: [*c]c_int, height: [*c]c_int) callconv(.c) void {
    var w: c_int = 1280;
    var h: c_int = 720;
    if (common.abi.h2co3LauncherGetNativeWindow()) |nw| {
        const ww = c.ANativeWindow_getWidth(nw);
        const wh = c.ANativeWindow_getHeight(nw);
        if (ww > 0) w = ww;
        if (wh > 0) h = wh;
    }
    if (width != null) width.* = w;
    if (height != null) height.* = h;
}

fn initGl4esOnce() callconv(.c) void {
    const h = c.dlopen("libgl4es_114.so", c.RTLD_LAZY | c.RTLD_NOLOAD) orelse return;
    defer _ = c.dlclose(h);
    const raw = c.dlsym(h, "set_getmainfbsize") orelse return;
    const SetFn = fn (?*const fn ([*c]c_int, [*c]c_int) callconv(.c) void) callconv(.c) void;
    const f: *const SetFn = @ptrCast(@alignCast(raw));
    f(gl4esiGetDisplayDimensions);
}

pub fn makeContextCurrentEGL(w: ?*st.Window) callconv(.c) void {
    if (E.MakeCurrent == null or E.display == null) {
        if (w == null) {
            st.setCurrentWindow(null);
        } else {
            st.setError(K.GLFW_PLATFORM_ERROR, "EGL: Not initialized");
        }
        return;
    }

    if (w != null and !isZRender()) {
        _ = c.pthread_once(&gl4es_once, initGl4esOnce);
    }

    var draw: c.EGLSurface = null;
    var read: c.EGLSurface = null;
    var ectx: c.EGLContext = null;
    if (w) |win| {
        if (win.ctx.egl_handle != null) {
            draw = win.ctx.egl_surface;
            read = win.ctx.egl_surface;
            ectx = win.ctx.egl_handle;
        }
    }

    if (E.MakeCurrent.?(E.display, draw, read, ectx) == 0) {
        st.setErrorFmt(K.GLFW_PLATFORM_ERROR, "EGL: Failed to make context current: {x}", .{eglErrCode()});
        return;
    }

    st.setCurrentWindow(w);
    if (w) |win| {
        loadCommonGlProcs(&win.ctx);
    }
}

pub fn swapBuffersEGL(w: ?*st.Window) callconv(.c) void {
    const win = w orelse return;
    if (E.SwapBuffers == null or E.display == null or win.ctx.egl_surface == null) return;
    _ = E.SwapBuffers.?(E.display, win.ctx.egl_surface);
}

pub fn swapIntervalEGL(interval: c_int) callconv(.c) void {
    if (E.SwapInterval == null or E.display == null) return;
    _ = E.SwapInterval.?(E.display, interval);
}

pub fn destroyContextEGL(w: ?*st.Window) callconv(.c) void {
    const win = w orelse return;

    if (win.ctx.egl_surface != null) {
        if (E.DestroySurface != null and E.display != null) {
            _ = E.DestroySurface.?(E.display, win.ctx.egl_surface);
        }
        win.ctx.egl_surface = null;
    }

    if (win.ctx.egl_handle != null) {
        if (E.DestroyContext != null and E.display != null) {
            _ = E.DestroyContext.?(E.display, win.ctx.egl_handle);
        }
        win.ctx.egl_handle = null;
    }

    win.ctx.egl_config = null;
    win.ctx.egl_client = null;

    if (st.getCurrentWindow() == win) {
        st.setCurrentWindow(null);
    }
}

pub fn createContextEGL(window: *st.Window, ctxconfig: *const st.ContextConfig, fbconfig: *const st.FramebufferConfig) bool {
    _ = fbconfig;
    if (E.display == null or
        E.ChooseConfig == null or
        E.CreateContext == null or
        E.CreateWindowSurface == null or
        E.BindAPI == null or
        E.DestroyContext == null)
    {
        st.setError(K.GLFW_API_UNAVAILABLE, "EGL: API not available");
        return false;
    }
    if (window.native == null) {
        st.setError(K.GLFW_PLATFORM_ERROR, "EGL: Native window is null");
        return false;
    }

    const zr = isZRender();
    const egl_attributes = [_]c.EGLint{
        EGL_BLUE_SIZE,     8,
        EGL_GREEN_SIZE,    8,
        EGL_RED_SIZE,      8,
        EGL_ALPHA_SIZE,    8,
        EGL_DEPTH_SIZE,    24,
        EGL_SURFACE_TYPE,  EGL_WINDOW_BIT | EGL_PIXMAP_BIT,
        EGL_RENDERABLE_TYPE, if (zr) EGL_OPENGL_ES3_BIT_KHR else EGL_OPENGL_ES2_BIT,
        EGL_NONE,
    };

    var num_configs: c.EGLint = 0;
    if (E.ChooseConfig.?(E.display, &egl_attributes, null, 0, &num_configs) == 0) {
        st.setErrorFmt(K.GLFW_API_UNAVAILABLE, "EGL: eglChooseConfig() failed: {x}", .{eglErrCode()});
        return false;
    }
    if (num_configs <= 0) {
        st.setError(K.GLFW_API_UNAVAILABLE, "EGL: eglChooseConfig() found no matching config");
        return false;
    }

    var config: c.EGLConfig = null;
    var got_configs: c.EGLint = 0;
    if (E.ChooseConfig.?(E.display, &egl_attributes, &config, 1, &got_configs) == 0 or config == null or got_configs <= 0) {
        st.setErrorFmt(K.GLFW_API_UNAVAILABLE, "EGL: eglChooseConfig() failed to return config: {x}", .{eglErrCode()});
        return false;
    }

    var libgl_es: c_long = if (zr) 3 else 2;
    if (!zr) {
        if (st.envZ("LIBGL_ES")) |esz| {
            const v = c.strtol(esz, null, 0);
            if (v >= 0 and v <= 32767) libgl_es = v;
        }
    }
    const es_ver: c.EGLint = @intCast(libgl_es);
    const ctx_attribs = [_]c.EGLint{ EGL_CONTEXT_CLIENT_VERSION, es_ver, EGL_NONE };

    var client_kind: c_int = 0;
    if (st.envEq("LIBGL_NAME", "libtinywrapper.so")) client_kind = 1;

    const api_to_bind: c.EGLenum = if (!zr and client_kind == 1) EGL_OPENGL_API else EGL_OPENGL_ES_API;
    if (E.BindAPI.?(api_to_bind) == 0) {
        st.setErrorFmt(K.GLFW_API_UNAVAILABLE, "EGL: Failed to bind API: {x}", .{eglErrCode()});
        return false;
    }

    var share_ctx: c.EGLContext = null;
    if (ctxconfig.share) |sh| {
        share_ctx = sh.ctx.egl_handle;
    }

    const egl_ctx = E.CreateContext.?(E.display, config, share_ctx, &ctx_attribs);
    if (egl_ctx == null) {
        st.setErrorFmt(K.GLFW_VERSION_UNAVAILABLE, "EGL: Failed to create context: {x}", .{eglErrCode()});
        return false;
    }

    const surface = E.CreateWindowSurface.?(E.display, config, window.native, null);
    if (surface == null) {
        if (E.DestroyContext) |dc| _ = dc(E.display, egl_ctx);
        st.setErrorFmt(K.GLFW_PLATFORM_ERROR, "EGL: Failed to create window surface: {x}", .{eglErrCode()});
        return false;
    }

    window.ctx.egl_handle = egl_ctx;
    window.ctx.egl_surface = surface;
    window.ctx.egl_config = config;

    if (!E.KHR_get_all_proc_addresses and E.gles_client == null and E.client_lib == null) {
        const cand: [*:0]const u8 = if (ctxconfig.client == K.GLFW_OPENGL_ES_API)
            (if (ctxconfig.major == 1) "libGLESv1_CM.so" else "libGLESv2.so")
        else
            (st.envZ("LIBGL_NAME") orelse "libGLESv2.so");
        E.gles_client = st.xdlopen(cand, c.RTLD_LAZY | c.RTLD_LOCAL);
    }
    window.ctx.egl_client = E.client_lib orelse E.gles_client;

    window.ctx.makeCurrent = makeContextCurrentEGL;
    window.ctx.swapBuffers = swapBuffersEGL;
    window.ctx.swapInterval = swapIntervalEGL;
    window.ctx.extensionSupported = extensionSupportedEGL;
    window.ctx.getProcAddress = getProcAddressEGL;
    window.ctx.destroy = destroyContextEGL;

    return true;
}
