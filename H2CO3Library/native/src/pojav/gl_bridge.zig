//! GL4ES / EGL rendering bridge (bundle-based contexts and surfaces).
const std = @import("std");
const c = @import("c");
const common = @import("common");
const environ = @import("environ.zig");
const egl_loader = @import("egl_loader.zig");

const log = environ.log;
const TAG: [*:0]const u8 = "pojavexec-GLBridge";

pub const GlRenderWindow = extern struct {
    state: u8,
    nativeSurface: ?*c.ANativeWindow,
    newNativeSurface: ?*c.ANativeWindow,
    config: c.EGLConfig,
    format: c.EGLint,
    context: c.EGLContext,
    surface: c.EGLSurface,
    next: ?*GlRenderWindow,
};

threadlocal var current_bundle: ?*GlRenderWindow = null;
var list_head: ?*GlRenderWindow = null;
var main_bundle: ?*GlRenderWindow = null;
var g_egl_initialized: bool = false;
var init_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

pub fn gl_get_current() ?*anyopaque {
    if (current_bundle) |b| return @ptrCast(b);
    return null;
}

pub fn gl_init() bool {
    _ = c.pthread_mutex_lock(&init_mutex);
    defer _ = c.pthread_mutex_unlock(&init_mutex);

    if (!egl_loader.loadEgl()) return false;
    const get_display = egl_loader.eglGetDisplay_p orelse return false;
    const init_fn = egl_loader.eglInitialize_p orelse return false;

    const dpy = get_display(null);
    if (dpy == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglGetDisplay(EGL_DEFAULT_DISPLAY) failed", .{});
        return false;
    }
    if (init_fn(dpy, null, null) == 0) {
        const err: c_int = if (egl_loader.eglGetError_p) |f| f() else 0;
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglInitialize failed: 0x{x}", .{err});
        return false;
    }
    egl_loader.g_EglDisplay = dpy;
    g_egl_initialized = true;
    return true;
}

fn isZRenderBridge() bool {
    if (c.getenv("POJAV_RENDERER")) |r| {
        if (std.mem.eql(u8, std.mem.span(@as([*:0]const u8, @ptrCast(r))), "zrender")) return true;
    }
    if (c.getenv("LIBGL_STRING")) |s| {
        if (std.mem.eql(u8, std.mem.span(@as([*:0]const u8, @ptrCast(s))), "ZRender")) return true;
    }
    if (c.getenv("LIBGL_NAME")) |n| {
        if (std.mem.endsWith(u8, std.mem.span(@as([*:0]const u8, @ptrCast(n))), "libzrender.so")) return true;
    }
    return false;
}

pub fn gl_init_context(share_ptr: ?*anyopaque) ?*anyopaque {
    if (!g_egl_initialized and !gl_init()) return null;
    const dpy = egl_loader.g_EglDisplay orelse return null;
    const choose_config = egl_loader.eglChooseConfig_p orelse return null;
    const get_cfg_attr = egl_loader.eglGetConfigAttrib_p orelse return null;
    const bind_api = egl_loader.eglBindAPI_p orelse return null;
    const create_ctx = egl_loader.eglCreateContext_p orelse return null;

    const raw = c.calloc(1, @sizeOf(GlRenderWindow)) orelse return null;
    const bundle: *GlRenderWindow = @ptrCast(@alignCast(raw));
    bundle.state = common.abi.STATE_RENDERER_ALIVE;
    bundle.format = c.AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM;

    const renderable_type: c.EGLint = if (isZRenderBridge())
        c.EGL_OPENGL_ES2_BIT | 0x40 // EGL_OPENGL_ES3_BIT_KHR: allow clientVersion=3 on ES3-only configs
    else
        c.EGL_OPENGL_ES2_BIT;

    var attribs = [_]c.EGLint{
        c.EGL_BLUE_SIZE,    8,
        c.EGL_GREEN_SIZE,   8,
        c.EGL_RED_SIZE,     8,
        c.EGL_ALPHA_SIZE,   8,
        c.EGL_DEPTH_SIZE,   24,
        c.EGL_SURFACE_TYPE, c.EGL_WINDOW_BIT | c.EGL_PBUFFER_BIT,
        c.EGL_RENDERABLE_TYPE, renderable_type,
        c.EGL_NONE,
    };
    var num_configs: c.EGLint = 0;
    if (choose_config(dpy, &attribs, null, 0, &num_configs) == 0 or num_configs <= 0) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglChooseConfig found no matching configs", .{});
        c.free(bundle);
        return null;
    }
    if (choose_config(dpy, &attribs, &bundle.config, 1, &num_configs) == 0 or bundle.config == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglChooseConfig config fetch failed", .{});
        c.free(bundle);
        return null;
    }
    _ = get_cfg_attr(dpy, bundle.config, c.EGL_NATIVE_VISUAL_ID, &bundle.format);

    var api: c.EGLenum = @intCast(c.EGL_OPENGL_ES_API);
    if (c.getenv("POJAV_RENDERER")) |r| {
        if (std.mem.startsWith(u8, std.mem.span(@as([*:0]u8, @ptrCast(r))), "opengles3_desktopgl")) {
            api = @intCast(c.EGL_OPENGL_API);
        }
    }
    if (bind_api(api) == 0) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "eglBindAPI failed", .{});
    }

    var libgl_es: c_long = 2;
    if (c.getenv("LIBGL_ES")) |s| {
        libgl_es = c.strtol(s, null, 0);
        if (libgl_es < 0 or libgl_es > 32767) libgl_es = 2;
    }
    if (libgl_es < 1) libgl_es = 2;

    var ctx_attribs = [_]c.EGLint{
        c.EGL_CONTEXT_CLIENT_VERSION, @intCast(libgl_es),
        c.EGL_NONE,
    };
    var share_ctx: c.EGLContext = null;
    if (share_ptr) |sp| {
        const sb: *GlRenderWindow = @ptrCast(@alignCast(sp));
        share_ctx = sb.context;
    }

    bundle.context = create_ctx(dpy, bundle.config, share_ctx, &ctx_attribs);
    if (bundle.context == null) {
        const err: c_int = if (egl_loader.eglGetError_p) |f| f() else 0;
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglCreateContext failed: 0x{x}", .{err});
        c.free(bundle);
        return null;
    }

    environ.lockBridge();
    bundle.next = list_head;
    list_head = bundle;
    environ.unlockBridge();

    return @ptrCast(bundle);
}

fn createPbufferLocked(dpy: c.EGLDisplay, cfg: c.EGLConfig) c.EGLSurface {
    const create_pbuf = egl_loader.eglCreatePbufferSurface_p orelse return null;
    var pbuf_attribs = [_]c.EGLint{ c.EGL_WIDTH, 1, c.EGL_HEIGHT, 1, c.EGL_NONE };
    return create_pbuf(dpy, cfg, &pbuf_attribs);
}

/// Swap native/EGL surface. Caller must hold bridge_mutex.
/// Ownership: bundle.newNativeSurface's 1 ref transfers to bundle.nativeSurface (moved, then slot nulled);
/// previous nativeSurface released once and previous EGL surface destroyed once.
fn swapSurfaceLocked(bundle: *GlRenderWindow) void {
    const dpy = egl_loader.g_EglDisplay orelse return;
    const destroy_surf = egl_loader.eglDestroySurface_p orelse return;

    const old_native = bundle.nativeSurface;
    const old_surf = bundle.surface;

    var final_native: ?*c.ANativeWindow = null;
    var new_surf: c.EGLSurface = null;

    if (bundle.newNativeSurface) |nw| {
        // Ownership of nw's ref moves from slot to local.
        bundle.newNativeSurface = null;
        _ = c.ANativeWindow_setBuffersGeometry(nw, 0, 0, if (bundle.format != 0) bundle.format else c.AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM);
        if (egl_loader.eglCreateWindowSurface_p) |create_win_surf| {
            new_surf = create_win_surf(dpy, bundle.config, nw, null);
        }
        if (new_surf != null) {
            final_native = nw;
        } else {
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglCreateWindowSurface failed, falling back to 1x1 pbuffer", .{});
            new_surf = createPbufferLocked(dpy, bundle.config);
            if (new_surf == null) {
                // Could not create replacement surface: restore old ownership untouched.
                bundle.newNativeSurface = nw;
                return;
            }
            // pbuffer path does not use native window; drop our window reference.
            c.ANativeWindow_release(nw);
        }
    } else {
        new_surf = createPbufferLocked(dpy, bundle.config);
        if (new_surf == null) {
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglCreatePbufferSurface failed; keeping previous surface", .{});
            return;
        }
        final_native = null;
    }

    bundle.nativeSurface = final_native;
    bundle.surface = new_surf;

    if (old_surf != null) _ = destroy_surf(dpy, old_surf);
    if (old_native) |on| c.ANativeWindow_release(on);
}

fn pullMainWindowIfNeededLocked(bundle: *GlRenderWindow) void {
    if (bundle != main_bundle) return;
    if (bundle.newNativeSurface != null) return;
    if (environ.pojav_environ) |p| {
        if (p.pojavWindow) |w| {
            environ.handWindowRefLocked(&bundle.newNativeSurface, w);
        }
    }
}

pub fn gl_make_current(bundle_ptr: ?*anyopaque) void {
    if (!egl_loader.loadEgl()) return;
    if (egl_loader.g_EglDisplay == null) {
        if (!gl_init()) return;
    }
    const dpy = egl_loader.g_EglDisplay orelse return;
    const make_current = egl_loader.eglMakeCurrent_p orelse return;

    if (bundle_ptr == null) {
        if (make_current(dpy, null, null, null) != 0) {
            current_bundle = null;
        }
        return;
    }

    const bundle: *GlRenderWindow = @ptrCast(@alignCast(bundle_ptr.?));
    environ.lockBridge();
    defer environ.unlockBridge();

    if (main_bundle == null) {
        main_bundle = bundle;
        if (environ.pojav_environ) |p| p.mainWindowBundle = @ptrCast(bundle);
    }

    if (bundle.surface == null) pullMainWindowIfNeededLocked(bundle);

    if (bundle.surface == null or bundle.state == common.abi.STATE_RENDERER_NEW_WINDOW or bundle.newNativeSurface != null) {
        if (bundle.state == common.abi.STATE_RENDERER_NEW_WINDOW and bundle.surface != null) {
            _ = make_current(dpy, null, null, null);
        }
        swapSurfaceLocked(bundle);
        bundle.state = common.abi.STATE_RENDERER_ALIVE;
    }

    if (make_current(dpy, bundle.surface, bundle.surface, bundle.context) != 0) {
        current_bundle = bundle;
    } else {
        const err: c_int = if (egl_loader.eglGetError_p) |f| f() else 0;
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "eglMakeCurrent failed: 0x{x}", .{err});
        // If window surface died, fall back to 1x1 pbuffer so rendering can continue.
        if (err == c.EGL_BAD_SURFACE) {
            _ = make_current(dpy, null, null, null);
            swapSurfaceLocked(bundle);
            if (bundle.surface != null and make_current(dpy, bundle.surface, bundle.surface, bundle.context) != 0) {
                current_bundle = bundle;
            }
        }
    }
}

pub fn gl_swap_buffers() void {
    const bundle = current_bundle orelse return;
    const dpy = egl_loader.g_EglDisplay orelse return;
    const swap_buffers = egl_loader.eglSwapBuffers_p orelse return;

    environ.lockBridge();
    defer environ.unlockBridge();

    const make_current = egl_loader.eglMakeCurrent_p;

    if (bundle.state == common.abi.STATE_RENDERER_NEW_WINDOW or bundle.newNativeSurface != null) {
        if (bundle.state == common.abi.STATE_RENDERER_NEW_WINDOW) {
            pullMainWindowIfNeededLocked(bundle);
        }
        if (make_current) |mc| _ = mc(dpy, null, null, null);
        swapSurfaceLocked(bundle);
        if (make_current) |mc| _ = mc(dpy, bundle.surface, bundle.surface, bundle.context);
        bundle.state = common.abi.STATE_RENDERER_ALIVE;
    }

    if (bundle.surface != null) {
        if (swap_buffers(dpy, bundle.surface) == 0 and egl_loader.eglGetError_p != null and egl_loader.eglGetError_p.?() == c.EGL_BAD_SURFACE) {
            if (make_current) |mc| _ = mc(dpy, null, null, null);
            swapSurfaceLocked(bundle);
            if (make_current) |mc| _ = mc(dpy, bundle.surface, bundle.surface, bundle.context);
            log.logcat(log.ANDROID_LOG_INFO, TAG, "EGL_BAD_SURFACE: switched to pbuffer awaiting window change", .{});
        }
    }
}

pub fn gl_setup_window() void {
    environ.lockBridge();
    defer environ.unlockBridge();

    const mb = main_bundle orelse return;
    mb.state = common.abi.STATE_RENDERER_NEW_WINDOW;
    if (environ.pojav_environ) |p| {
        if (p.pojavWindow) |w| {
            environ.handWindowRefLocked(&mb.newNativeSurface, w);
        }
    }
}

pub fn gl_swap_interval(swap_interval: c_int) void {
    var interval = swap_interval;
    if (environ.pojav_environ) |p| {
        if (@atomicLoad(bool, &p.force_vsync, .monotonic)) interval = 1;
    }
    const dpy = egl_loader.g_EglDisplay orelse return;
    const f = egl_loader.eglSwapInterval_p orelse return;
    _ = f(dpy, interval);
}

pub fn gl_terminate() void {
    environ.lockBridge();
    defer environ.unlockBridge();

    const dpy = egl_loader.g_EglDisplay;
    if (dpy != null and egl_loader.eglMakeCurrent_p != null) {
        _ = egl_loader.eglMakeCurrent_p.?(dpy, null, null, null);
    }

    var it = list_head;
    while (it) |b| {
        const next = b.next;
        if (dpy != null and b.surface != null and egl_loader.eglDestroySurface_p != null) {
            _ = egl_loader.eglDestroySurface_p.?(dpy, b.surface);
        }
        if (dpy != null and b.context != null and egl_loader.eglDestroyContext_p != null) {
            _ = egl_loader.eglDestroyContext_p.?(dpy, b.context);
        }
        if (b.nativeSurface) |ns| c.ANativeWindow_release(ns);
        if (b.newNativeSurface) |nns| c.ANativeWindow_release(nns);
        c.free(b);
        it = next;
    }
    list_head = null;
    main_bundle = null;
    current_bundle = null;
    g_egl_initialized = false;
}

pub fn gl4esiGetDisplayDimensions(w: [*c]c_int, h: [*c]c_int) callconv(.c) void {
    if (w == null or h == null) return;
    if (current_bundle) |bundle| {
        if (egl_loader.g_EglDisplay != null and bundle.surface != null and egl_loader.eglQuerySurface_p != null) {
            const query = egl_loader.eglQuerySurface_p.?;
            var ww: c_int = 0;
            var hh: c_int = 0;
            if (query(egl_loader.g_EglDisplay, bundle.surface, c.EGL_WIDTH, &ww) != 0 and
                query(egl_loader.g_EglDisplay, bundle.surface, c.EGL_HEIGHT, &hh) != 0 and
                ww > 0 and hh > 0)
            {
                w[0] = ww;
                h[0] = hh;
                return;
            }
        }
    }
    const sw = environ.getSavedWidth();
    const sh = environ.getSavedHeight();
    w[0] = if (sw > 0) sw else 0;
    h[0] = if (sh > 0) sh else 0;
}

pub fn initGl4esInternalsImpl(env: [*c]c.JNIEnv, function_provider: c.jobject) void {
    if (env == null or function_provider == null) return;
    const j = common.jni;
    const fpc = j.t(env).GetObjectClass.?(env, function_provider);
    if (fpc == null) {
        j.clearExc(env);
        return;
    }
    defer j.deleteLocal(env, fpc);

    const mid = j.getMethod(env, fpc, "getFunctionAddress", "(Ljava/lang/CharSequence;)J");
    if (mid == null) return;

    const jname = j.t(env).NewStringUTF.?(env, "set_getmainfbsize");
    if (jname == null) {
        j.clearExc(env);
        return;
    }
    defer j.deleteLocal(env, jname);

    var args = [_]c.jvalue{.{ .l = jname }};
    const fn_addr = j.t(env).CallLongMethodA.?(env, function_provider, mid, &args);
    if (j.hasExc(env)) j.clearExc(env);
    if (fn_addr == 0) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "set_getmainfbsize symbol not found via function provider", .{});
        return;
    }

    const SetGetMainFbSizeFn = *const fn (*const fn ([*c]c_int, [*c]c_int) callconv(.c) void) callconv(.c) void;
    const set_fn: SetGetMainFbSizeFn = @ptrFromInt(@as(usize, @truncate(@as(u64, @bitCast(fn_addr)))));
    set_fn(&gl4esiGetDisplayDimensions);
    log.logcat(log.ANDROID_LOG_INFO, TAG, "GL4ES internals dimension callback installed", .{});
}
