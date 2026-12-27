//! VirGL bridge (OSMesa client + vtest server over EGL context).
const std = @import("std");
const c = @import("c");
const common = @import("common");
const environ = @import("environ.zig");
const egl_loader = @import("egl_loader.zig");
const osmesa_loader = @import("osmesa_loader.zig");

const log = environ.log;
const TAG: [*:0]const u8 = "pojavexec-VirGL";

pub export var potatoBridge: common.abi.PotatoBridge = .{};

const VtestMainFn = *const fn (c_int, [*c][*c]u8) callconv(.c) c_int;
const VtestSwapFn = *const fn () callconv(.c) void;

var vtest_main_p: ?VtestMainFn = null;
var vtest_swap_buffers_p: ?VtestSwapFn = null;

var load_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);
var virgl_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);
var server_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

var virgl_fb: ?[*]u8 = null;
var virgl_fb_cap: usize = 0;

var server_started: bool = false;
var server_ready: std.atomic.Value(c_int) = std.atomic.Value(c_int).init(0); // 0 pending, 1 ready, 2 failed
var server_egl_dpy: c.EGLDisplay = null;
var server_egl_surf: c.EGLSurface = null;
var server_egl_ctx: c.EGLContext = null;

fn mutArg(comptime s: [*:0]const u8) [*c]u8 {
    return @ptrCast(@constCast(s));
}

pub fn loadSymbolsVirGL() bool {
    _ = c.pthread_mutex_lock(&load_mutex);
    defer _ = c.pthread_mutex_unlock(&load_mutex);

    if (!osmesa_loader.loadOsMesa()) return false;
    if (!egl_loader.loadEgl()) return false;

    if (vtest_main_p != null and vtest_swap_buffers_p != null) return true;

    var path_buf: [1024]u8 = undefined;
    const path_slice: []const u8 = blk: {
        if (c.getenv("POJAV_NATIVEDIR")) |nd| {
            const s = std.mem.span(@as([*:0]u8, @ptrCast(nd)));
            if (s.len > 0) break :blk std.fmt.bufPrint(&path_buf, "{s}/libvirgl_test_server.so", .{s}) catch return false;
        }
        if (c.getenv("H2CO3LAUNCHER_NATIVEDIR")) |nd| {
            const s = std.mem.span(@as([*:0]u8, @ptrCast(nd)));
            if (s.len > 0) break :blk std.fmt.bufPrint(&path_buf, "{s}/libvirgl_test_server.so", .{s}) catch return false;
        }
        break :blk "libvirgl_test_server.so";
    };
    if (path_slice.len >= path_buf.len) return false;
    path_buf[path_slice.len] = 0;
    const path_z: [*:0]const u8 = @ptrCast(path_buf[0..path_slice.len :0].ptr);

    const handle = c.dlopen(path_z, c.RTLD_LAZY) orelse {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "failed to load libvirgl_test_server.so: {s}", .{path_slice});
        return false;
    };

    const main_sym = c.dlsym(handle, "vtest_main") orelse {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "vtest_main not found", .{});
        _ = c.dlclose(handle);
        return false;
    };
    const swap_sym = c.dlsym(handle, "vtest_swap_buffers") orelse {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "vtest_swap_buffers not found", .{});
        _ = c.dlclose(handle);
        return false;
    };

    vtest_main_p = @ptrCast(@alignCast(main_sym));
    vtest_swap_buffers_p = @ptrCast(@alignCast(swap_sym));
    // Keep handle open for process lifetime.
    return true;
}

fn serverMain(unused: ?*anyopaque) callconv(.c) ?*anyopaque {
    _ = unused;
    var ok = false;
    if (egl_loader.eglMakeCurrent_p) |mc| {
        if (server_egl_dpy != null and server_egl_surf != null and server_egl_ctx != null) {
            ok = mc(server_egl_dpy, server_egl_surf, server_egl_surf, server_egl_ctx) != 0;
        }
    }
    if (!ok) {
        server_ready.store(2, .release);
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "VirGL server thread eglMakeCurrent failed", .{});
        return null;
    }
    server_ready.store(1, .release);

    if (vtest_main_p) |vmain| {
        var argv = [_][*c]u8{
            mutArg("vtest"),
            mutArg("--no-loop-or-fork"),
            mutArg("--use-gles"),
            null,
        };
        _ = vmain(3, &argv);
    }
    return null;
}

pub fn virglInitImpl() c_int {
    if (!loadSymbolsVirGL()) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "VirGL symbol loading failed", .{});
        return 0;
    }
    if (!osmesa_loader.loadOsMesa()) return 0;
    if (!egl_loader.loadEgl()) return 0;

    const get_display = egl_loader.eglGetDisplay_p orelse return 0;
    const egl_init = egl_loader.eglInitialize_p orelse return 0;
    const choose_config = egl_loader.eglChooseConfig_p orelse return 0;
    const get_cfg_attr = egl_loader.eglGetConfigAttrib_p orelse return 0;
    const bind_api = egl_loader.eglBindAPI_p orelse return 0;
    const create_ctx = egl_loader.eglCreateContext_p orelse return 0;
    if (osmesa_loader.OSMesaCreateContext_p == null) return 0;

    virgl_mutexLock();
    var dpy = potatoBridge.eglDisplay;
    if (dpy == null) {
        dpy = get_display(null);
        if (dpy == null) {
            virgl_mutexUnlock();
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "VirGL eglGetDisplay failed", .{});
            return 0;
        }
        potatoBridge.eglDisplay = dpy;
    }
    if (egl_loader.g_EglDisplay == null) egl_loader.g_EglDisplay = dpy;

    if (egl_init(dpy, null, null) == 0) {
        virgl_mutexUnlock();
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "VirGL eglInitialize failed", .{});
        return 0;
    }

    var attribs = [_]c.EGLint{
        c.EGL_RED_SIZE,   8,
        c.EGL_GREEN_SIZE, 8,
        c.EGL_BLUE_SIZE,  8,
        c.EGL_ALPHA_SIZE, 8,
        c.EGL_DEPTH_SIZE, 24,
        c.EGL_SURFACE_TYPE, c.EGL_WINDOW_BIT | c.EGL_PBUFFER_BIT,
        c.EGL_RENDERABLE_TYPE, c.EGL_OPENGL_ES2_BIT,
        c.EGL_NONE,
    };
    var num_configs: c.EGLint = 0;
    if (choose_config(dpy, &attribs, &egl_loader.config, 1, &num_configs) == 0 or num_configs <= 0 or egl_loader.config == null) {
        virgl_mutexUnlock();
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "VirGL eglChooseConfig failed", .{});
        return 0;
    }

    var vid: c.EGLint = c.AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM;
    _ = get_cfg_attr(dpy, egl_loader.config, c.EGL_NATIVE_VISUAL_ID, &vid);

    if (potatoBridge.eglSurface == null) {
        var surf: c.EGLSurface = null;
        if (environ.acquirePojavWindowRef()) |win| {
            _ = c.ANativeWindow_setBuffersGeometry(win, 0, 0, vid);
            if (egl_loader.eglCreateWindowSurface_p) |create_win| {
                surf = create_win(dpy, egl_loader.config, win, null);
            }
            c.ANativeWindow_release(win);
        }
        if (surf == null and egl_loader.eglCreatePbufferSurface_p != null) {
            var pb_attribs = [_]c.EGLint{ c.EGL_WIDTH, 1, c.EGL_HEIGHT, 1, c.EGL_NONE };
            surf = egl_loader.eglCreatePbufferSurface_p.?(dpy, egl_loader.config, &pb_attribs);
        }
        potatoBridge.eglSurface = surf;
        if (surf == null) {
            virgl_mutexUnlock();
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "VirGL surface creation failed", .{});
            return 0;
        }
    }

    if (bind_api(@intCast(c.EGL_OPENGL_ES_API)) == 0) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "VirGL eglBindAPI(EGL_OPENGL_ES_API) failed", .{});
    }

    if (potatoBridge.eglContext == null) {
        var ctx_attribs = [_]c.EGLint{ c.EGL_CONTEXT_CLIENT_VERSION, 3, c.EGL_NONE };
        potatoBridge.eglContext = create_ctx(dpy, egl_loader.config, null, &ctx_attribs);
        if (potatoBridge.eglContext == null) {
            virgl_mutexUnlock();
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "VirGL eglCreateContext failed", .{});
            return 0;
        }
    }
    virgl_mutexUnlock();

    // Start vtest server exactly once, with readiness handshake (bounded 2s timeout).
    _ = c.pthread_mutex_lock(&server_mutex);
    if (!server_started) {
        server_egl_dpy = dpy;
        server_egl_surf = potatoBridge.eglSurface;
        server_egl_ctx = potatoBridge.eglContext;
        server_ready.store(0, .release);
        var tid: c.pthread_t = 0;
        const rc = c.pthread_create(&tid, null, &serverMain, null);
        if (rc != 0) {
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "failed to spawn VirGL server thread: {d}", .{rc});
        } else {
            _ = c.pthread_detach(tid);
            server_started = true;
        }
    }
    const started = server_started;
    _ = c.pthread_mutex_unlock(&server_mutex);

    if (!started) return 0;

    var iter: usize = 0;
    while (iter < 200 and server_ready.load(.acquire) == 0) : (iter += 1) {
        _ = c.usleep(10 * 1000);
    }
    const st = server_ready.load(.acquire);
    if (st != 1) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "VirGL server readiness wait failed (state={d})", .{st});
        return 0;
    }
    return 1;
}

fn virgl_mutexLock() void {
    _ = c.pthread_mutex_lock(&virgl_mutex);
}

fn virgl_mutexUnlock() void {
    _ = c.pthread_mutex_unlock(&virgl_mutex);
}

pub fn virglMakeCurrentImpl(window: ?*anyopaque) void {
    if (!osmesa_loader.loadOsMesa()) return;

    var w: usize = @intCast(@max(1, @min(16384, environ.getSavedWidth())));
    const h: usize = @intCast(@max(1, @min(16384, environ.getSavedHeight())));
    if (w > 32 * 1024 * 1024 / h) w = 32 * 1024 * 1024 / h;
    if (w == 0) w = 1;
    const bytes = w * h * 4;

    virgl_mutexLock();
    if (virgl_fb == null or virgl_fb_cap < bytes) {
        if (c.malloc(bytes)) |raw| {
            _ = c.memset(raw, 0, bytes);
            if (virgl_fb) |old_fb| c.free(@ptrCast(old_fb));
            virgl_fb = @ptrCast(raw);
            virgl_fb_cap = bytes;
        }
    }
    const fb = virgl_fb;
    const fb_cap = virgl_fb_cap;
    virgl_mutexUnlock();

    if (fb == null or fb_cap < bytes) return;

    if (osmesa_loader.OSMesaMakeCurrent_p) |f| {
        _ = f(window, @ptrCast(fb.?), osmesa_loader.GL_UNSIGNED_BYTE, @intCast(w), @intCast(h));
    }
    if (osmesa_loader.OSMesaPixelStore_p) |ps| {
        ps(osmesa_loader.OSMESA_ROW_LENGTH, @intCast(w));
        ps(osmesa_loader.OSMESA_Y_UP, 0);
    }

    if (osmesa_loader.glGetString_p) |gs| {
        const vendor = gs(osmesa_loader.GL_VENDOR);
        if (vendor != null) {
            log.logcat(log.ANDROID_LOG_INFO, TAG, "OSMDroid vendor: {s}", .{std.mem.span(@as([*:0]const u8, @ptrCast(vendor)))});
        }
        const renderer = gs(osmesa_loader.GL_RENDERER);
        if (renderer != null) {
            log.logcat(log.ANDROID_LOG_INFO, TAG, "OSMDroid renderer: {s}", .{std.mem.span(@as([*:0]const u8, @ptrCast(renderer)))});
        }
    }
    if (osmesa_loader.glClearColor_p) |cc| cc(0.4, 0.4, 0.4, 1.0);
    if (osmesa_loader.glClear_p) |cl| cl(osmesa_loader.GL_COLOR_BUFFER_BIT);

    var pixels_arr = [_]c_int{ 0, 0, 0, 0 };
    if (osmesa_loader.glReadPixels_p) |rp| {
        rp(0, 0, 1, 1, osmesa_loader.GL_RGB, osmesa_loader.GL_INT, &pixels_arr);
    }

    virglSwapBuffersImpl();
}

var ctx_list_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);
var ctx_list: [256]?*anyopaque = std.mem.zeroes([256]?*anyopaque);
var ctx_list_len: usize = 0;

pub fn virglCreateContextImpl(context_src: ?*anyopaque) ?*anyopaque {
    if (!osmesa_loader.loadOsMesa()) return null;
    const create = osmesa_loader.OSMesaCreateContext_p orelse return null;
    const ctx = create(osmesa_loader.GL_RGBA, context_src) orelse return null;

    _ = c.pthread_mutex_lock(&ctx_list_mutex);
    if (ctx_list_len < ctx_list.len) {
        ctx_list[ctx_list_len] = ctx;
        ctx_list_len += 1;
    } else {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "VirGL OSMesa context tracking table full", .{});
    }
    _ = c.pthread_mutex_unlock(&ctx_list_mutex);
    return ctx;
}

pub fn virglGetCurrentContextImpl() ?*anyopaque {
    const get_cur = osmesa_loader.OSMesaGetCurrentContext_p orelse return null;
    return get_cur();
}

pub fn virglSwapBuffersImpl() void {
    if (osmesa_loader.glFinish_p) |f| f();
    if (vtest_swap_buffers_p) |f| f();
}

pub fn virglSwapIntervalImpl(interval: c_int) void {
    const dpy = potatoBridge.eglDisplay orelse return;
    const f = egl_loader.eglSwapInterval_p orelse return;
    _ = f(dpy, interval);
}

pub fn virglTerminateImpl() void {
    // 1. Tear down client OSMesa contexts first so no client thread renders into destroyed EGL state.
    _ = c.pthread_mutex_lock(&ctx_list_mutex);
    if (osmesa_loader.OSMesaMakeCurrent_p) |mc| {
        _ = mc(null, null, 0, 0, 0);
    }
    if (osmesa_loader.OSMesaDestroyContext_p) |destroy| {
        for (ctx_list[0..ctx_list_len]) |maybe_ctx| {
            if (maybe_ctx) |ctx| destroy(ctx);
        }
    }
    ctx_list = std.mem.zeroes([256]?*anyopaque);
    ctx_list_len = 0;
    _ = c.pthread_mutex_unlock(&ctx_list_mutex);

    virgl_mutexLock();
    defer virgl_mutexUnlock();

    const dpy = potatoBridge.eglDisplay;
    if (dpy != null) {
        if (egl_loader.eglMakeCurrent_p) |mc| {
            _ = mc(dpy, null, null, null);
        }
        if (potatoBridge.eglSurface != null and egl_loader.eglDestroySurface_p != null) {
            _ = egl_loader.eglDestroySurface_p.?(dpy, potatoBridge.eglSurface);
        }
        if (potatoBridge.eglContext != null and egl_loader.eglDestroyContext_p != null) {
            _ = egl_loader.eglDestroyContext_p.?(dpy, potatoBridge.eglContext);
        }
    }
    potatoBridge.eglSurface = null;
    potatoBridge.eglContext = null;
    potatoBridge.eglDisplay = null;

    if (virgl_fb) |fb| c.free(@ptrCast(fb));
    virgl_fb = null;
    virgl_fb_cap = 0;
}
