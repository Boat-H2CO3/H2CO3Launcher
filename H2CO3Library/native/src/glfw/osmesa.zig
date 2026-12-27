//! OSMesa and VirGL software rendering backends (loaded dynamically via dlopen/dlsym).
const std = @import("std");
const st = @import("state.zig");
const c = st.c;
const K = st.K;
const gt = st.gt;
const egl = @import("egl.zig");
const ctxmod = @import("context.zig");
const vkmod = @import("vulkan.zig");

const GL_UNSIGNED_BYTE: c_uint = 0x1401;

pub const OSMESA_RGBA: c_int = 0x1908;
pub const OSMESA_ROW_LENGTH: c_int = 0x10;
pub const OSMESA_Y_UP: c_int = 0x11;
pub const OSMESA_FORMAT: c_int = 0x22;
pub const OSMESA_DEPTH_BITS: c_int = 0x30;
pub const OSMESA_STENCIL_BITS: c_int = 0x31;
pub const OSMESA_PROFILE: c_int = 0x33;
pub const OSMESA_CORE_PROFILE: c_int = 0x34;
pub const OSMESA_COMPAT_PROFILE: c_int = 0x35;
pub const OSMESA_CONTEXT_MAJOR_VERSION: c_int = 0x36;
pub const OSMESA_CONTEXT_MINOR_VERSION: c_int = 0x37;

pub const CreateContextFn = fn (c_int, ?*anyopaque) callconv(.c) ?*anyopaque;
pub const CreateContextAttribsFn = fn ([*c]const c_int, ?*anyopaque) callconv(.c) ?*anyopaque;
pub const GetCurrentContextFn = fn () callconv(.c) ?*anyopaque;
pub const DestroyContextFn = fn (?*anyopaque) callconv(.c) void;
pub const PixelStoreFn = fn (c_int, c_int) callconv(.c) void;
pub const MakeCurrentFn = fn (?*anyopaque, ?*anyopaque, c_uint, c_int, c_int) callconv(.c) u8;
pub const GetColorBufferFn = fn (?*anyopaque, [*c]c_int, [*c]c_int, [*c]c_int, [*c]?*anyopaque) callconv(.c) u8;
pub const GetDepthBufferFn = fn (?*anyopaque, [*c]c_int, [*c]c_int, [*c]c_int, [*c]?*anyopaque) callconv(.c) u8;
pub const GetProcAddressFn = fn ([*c]const u8) callconv(.c) gt.GLFWglproc;
pub const VtestMainFn = fn (c_int, [*c][*c]u8) callconv(.c) c_int;
pub const VtestSwapBuffersFn = fn () callconv(.c) void;

pub const OsmesaState = struct {
    handle: ?*anyopaque = null,
    initialized: bool = false,
    vtest_handle: ?*anyopaque = null,
    vtest_main: ?*const VtestMainFn = null,
    vtest_swap_buffers: ?*const VtestSwapBuffersFn = null,

    CreateContext: ?*const CreateContextFn = null,
    CreateContextAttribs: ?*const CreateContextAttribsFn = null,
    GetCurrentContext: ?*const GetCurrentContextFn = null,
    DestroyContext: ?*const DestroyContextFn = null,
    PixelStore: ?*const PixelStoreFn = null,
    MakeCurrent: ?*const MakeCurrentFn = null,
    GetColorBuffer: ?*const GetColorBufferFn = null,
    GetDepthBuffer: ?*const GetDepthBufferFn = null,
    GetProcAddress: ?*const GetProcAddressFn = null,
};

pub var OS: OsmesaState = .{};

pub fn isVirgl() bool {
    return st.envEq("LIBGL_STRING", "VirGLRenderer");
}

pub fn initOSMesa() bool {
    if (OS.handle != null and OS.initialized) return true;

    var lib_name: [*:0]const u8 = "libOSMesa_8.so";
    if (st.envZ("LIB_MESA_NAME")) |z| {
        if (z[0] != 0) lib_name = z;
    } else if (st.envZ("LIBGL_NAME")) |z| {
        if (z[0] != 0) lib_name = z;
    }

    OS.handle = st.xdlopen(lib_name, c.RTLD_LAZY | c.RTLD_GLOBAL);
    if (st.envEq("LIBGL_STRING", "Zink") or st.envEq("LIBGL_STRING", "custom_gallium")) {
        vkmod.loadVulkanExport();
    }

    if (OS.handle == null) {
        st.setError(K.GLFW_API_UNAVAILABLE, "OSMesa: Library not found");
        OS.handle = null;
        return false;
    }

    const h = OS.handle;
    OS.CreateContext = st.dlsymCast(CreateContextFn, h, "OSMesaCreateContext");
    OS.CreateContextAttribs = st.dlsymCast(CreateContextAttribsFn, h, "OSMesaCreateContextAttribs");
    OS.GetCurrentContext = st.dlsymCast(GetCurrentContextFn, h, "OSMesaGetCurrentContext");
    OS.DestroyContext = st.dlsymCast(DestroyContextFn, h, "OSMesaDestroyContext");
    OS.PixelStore = st.dlsymCast(PixelStoreFn, h, "OSMesaPixelStore");
    OS.MakeCurrent = st.dlsymCast(MakeCurrentFn, h, "OSMesaMakeCurrent");
    OS.GetColorBuffer = st.dlsymCast(GetColorBufferFn, h, "OSMesaGetColorBuffer");
    OS.GetDepthBuffer = st.dlsymCast(GetDepthBufferFn, h, "OSMesaGetDepthBuffer");
    OS.GetProcAddress = st.dlsymCast(GetProcAddressFn, h, "OSMesaGetProcAddress");

    if (isVirgl()) {
        var path_buf: [1024]u8 = @splat(0);
        var loaded: ?*anyopaque = null;
        if (st.envZ("H2CO3LAUNCHER_NATIVEDIR")) |nd| {
            const nds = std.mem.span(nd);
            if (nds.len > 0) {
                if (std.fmt.bufPrint(&path_buf, "{s}/libvirgl_test_server.so", .{nds})) |s| {
                    path_buf[@min(s.len, path_buf.len - 1)] = 0;
                    loaded = st.xdlopen(@ptrCast(&path_buf), c.RTLD_LAZY | c.RTLD_GLOBAL);
                } else |_| {}
            }
        }
        if (loaded == null) {
            loaded = st.xdlopen("libvirgl_test_server.so", c.RTLD_LAZY | c.RTLD_GLOBAL);
        }
        if (loaded == null) {
            st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to load VirGL test server library");
            terminateOSMesa();
            return false;
        }
        OS.vtest_handle = loaded;
        OS.vtest_main = st.dlsymCast(VtestMainFn, loaded, "vtest_main");
        OS.vtest_swap_buffers = st.dlsymCast(VtestSwapBuffersFn, loaded, "vtest_swap_buffers");
        if (OS.vtest_main == null or OS.vtest_swap_buffers == null) {
            st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to load required VirGL entry points");
            terminateOSMesa();
            return false;
        }
    }

    if (OS.CreateContext == null or
        OS.GetCurrentContext == null or
        OS.DestroyContext == null or
        OS.PixelStore == null or
        OS.MakeCurrent == null or
        OS.GetColorBuffer == null or
        OS.GetDepthBuffer == null or
        OS.GetProcAddress == null)
    {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to load required entry points");
        terminateOSMesa();
        return false;
    }

    OS.initialized = true;
    return true;
}

pub fn terminateOSMesa() void {
    if (OS.handle) |h| _ = c.dlclose(h);
    if (OS.vtest_handle) |h| {
        // Only close the server handle if its main loop was never started or has exited.
        if (vtest_state != .running) _ = c.dlclose(h);
    }
    OS = .{};
}

// ---------------------------------------------------------------------------
// VirGL server process-wide singleton thread (started once, mutex+cond handshake)
// ---------------------------------------------------------------------------

const VtestState = enum(u8) { idle, starting, running };
var vtest_state: VtestState = .idle;
var vtest_once: c.pthread_once_t = 0;
var vtest_mutex: c.pthread_mutex_t = undefined;
var vtest_cond: c.pthread_cond_t = undefined;

fn initVtestSync() callconv(.c) void {
    vtest_mutex = std.mem.zeroes(c.pthread_mutex_t);
    _ = c.pthread_mutex_init(&vtest_mutex, null);
    vtest_cond = std.mem.zeroes(c.pthread_cond_t);
    _ = c.pthread_cond_init(&vtest_cond, null);
}

const VtestThreadArg = struct {
    draw: c.EGLSurface,
    read: c.EGLSurface,
    ctx: c.EGLContext,
};

fn vtestThreadMain(arg: ?*anyopaque) callconv(.c) ?*anyopaque {
    if (arg == null) return null;
    const ta: *VtestThreadArg = @ptrCast(@alignCast(arg));
    const draw = ta.draw;
    const read = ta.read;
    const ectx = ta.ctx;
    c.free(ta);

    if (egl.E.MakeCurrent != null and egl.E.display != null and ectx != null) {
        _ = egl.E.MakeCurrent.?(egl.E.display, draw, read, ectx);
    }

    _ = c.pthread_mutex_lock(&vtest_mutex);
    vtest_state = .running;
    _ = c.pthread_cond_broadcast(&vtest_cond);
    _ = c.pthread_mutex_unlock(&vtest_mutex);

    if (OS.vtest_main) |vmain| {
        const a0: [*c]u8 = @ptrCast(@constCast("vtest"));
        const a1: [*c]u8 = @ptrCast(@constCast("--no-loop-or-fork"));
        const a2: [*c]u8 = @ptrCast(@constCast("--use-gles"));
        var argv: [4][*c]u8 = .{ a0, a1, a2, null };
        _ = vmain(3, &argv);
    }
    return null;
}

fn ensureVtestStarted(w: *st.Window) bool {
    if (OS.vtest_main == null) return false;
    _ = c.pthread_once(&vtest_once, initVtestSync);
    _ = c.pthread_mutex_lock(&vtest_mutex);
    defer _ = c.pthread_mutex_unlock(&vtest_mutex);

    if (vtest_state == .idle) {
        const raw = c.malloc(@sizeOf(VtestThreadArg)) orelse {
            st.setError(K.GLFW_OUT_OF_MEMORY, "OSMesa: Out of memory starting VirGL server");
            return false;
        };
        const ta: *VtestThreadArg = @ptrCast(@alignCast(raw));
        ta.* = .{
            .draw = w.ctx.egl_surface,
            .read = w.ctx.egl_surface,
            .ctx = w.ctx.egl_handle,
        };

        vtest_state = .starting;
        var tid: c.pthread_t = undefined;
        if (c.pthread_create(&tid, null, vtestThreadMain, raw) != 0) {
            c.free(raw);
            vtest_state = .idle;
            st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to create VirGL thread");
            return false;
        }
        _ = c.pthread_detach(tid);
    }

    if (vtest_state == .starting) {
        var ts: c.struct_timespec = std.mem.zeroes(c.struct_timespec);
        _ = c.clock_gettime(c.CLOCK_REALTIME, &ts);
        ts.tv_sec += 2;
        while (vtest_state == .starting) {
            if (c.pthread_cond_timedwait(&vtest_cond, &vtest_mutex, &ts) != 0) break;
        }
    }
    return true;
}

// ---------------------------------------------------------------------------
// Context implementation
// ---------------------------------------------------------------------------

pub fn getProcAddressOSMesa(procname: [*c]const u8) callconv(.c) gt.GLFWglproc {
    if (procname == null) return null;
    if (OS.GetProcAddress) |gpa| {
        if (gpa(procname)) |p| return p;
    }
    if (OS.handle != null) {
        if (c.dlsym(OS.handle, procname)) |raw| return @ptrCast(@alignCast(raw));
    }
    return null;
}

pub fn extensionSupportedOSMesa(ext: [*c]const u8) callconv(.c) c_int {
    if (ext == null or ext[0] == 0) return K.GLFW_FALSE;
    return ctxmod.queryGLExtension(ext);
}

fn ensureBacking(win: *st.Window, width: c_int, height: c_int) ?*anyopaque {
    if (width <= 0 or height <= 0) return null;
    const wu: usize = @intCast(width);
    const hu: usize = @intCast(height);
    const mul = @mulWithOverflow(wu, hu);
    if (mul[1] != 0) return null;
    const mul4 = @mulWithOverflow(mul[0], @as(usize, 4));
    if (mul4[1] != 0) return null;
    const need: usize = mul4[0];

    if (win.ctx.backing == null or win.ctx.backing_size < need) {
        const old_ptr: ?*anyopaque = if (win.ctx.backing) |b| @ptrCast(b) else null;
        const mem = c.realloc(old_ptr, need) orelse {
            st.setError(K.GLFW_OUT_OF_MEMORY, "OSMesa: Failed to allocate backing buffer");
            return null;
        };
        win.ctx.backing = @ptrCast(mem);
        win.ctx.backing_size = need;
    }
    if (win.ctx.backing) |b| return @ptrCast(b);
    return null;
}

/// Lock (or reuse an already locked) ANativeWindow buffer and bind it to OSMesa.
/// Falls back to a per-window backing buffer if ANativeWindow_lock is unavailable/fails.
fn bindNonVirglTarget(win: *st.Window, force_new_lock: bool) bool {
    if (OS.MakeCurrent == null) return false;
    const width = st.getWindowWidth(win);
    const height = st.getWindowHeight(win);

    var target: ?*anyopaque = null;
    var row_len: c_int = width;

    if (win.ctx.buffer_locked) {
        if (!force_new_lock and win.ctx.osmesa_buffer != null and
            win.ctx.osmesa_width == width and win.ctx.osmesa_height == height and
            win.ctx.anw_buf.bits != null)
        {
            target = win.ctx.anw_buf.bits;
            row_len = win.ctx.anw_buf.stride;
        } else {
            if (win.native) |nw| {
                _ = c.ANativeWindow_unlockAndPost(nw);
            }
            win.ctx.buffer_locked = false;
            win.ctx.osmesa_buffer = null;
        }
    }

    if (!win.ctx.buffer_locked and win.native != null and !isWindowHidden(win)) {
        if (c.ANativeWindow_lock(win.native, &win.ctx.anw_buf, null) == 0 and win.ctx.anw_buf.bits != null) {
            win.ctx.buffer_locked = true;
            target = win.ctx.anw_buf.bits;
            row_len = win.ctx.anw_buf.stride;
            if (row_len <= 0) row_len = width;
        }
    }

    if (target == null) {
        win.ctx.buffer_locked = false;
        target = ensureBacking(win, width, height) orelse return false;
        row_len = width;
    }

    if (OS.MakeCurrent.?(win.ctx.osmesa_handle, target, GL_UNSIGNED_BYTE, width, height) == 0) {
        if (win.ctx.buffer_locked and win.native != null) {
            _ = c.ANativeWindow_unlockAndPost(win.native);
            win.ctx.buffer_locked = false;
        }
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to make context current");
        return false;
    }

    if (OS.PixelStore) |ps| {
        ps(OSMESA_ROW_LENGTH, row_len);
        ps(OSMESA_Y_UP, 0);
    }

    win.ctx.osmesa_buffer = target;
    win.ctx.osmesa_width = width;
    win.ctx.osmesa_height = height;
    win.ctx.stride = row_len;
    return true;
}

fn isWindowHidden(win: *st.Window) bool {
    return win.visible == 0 or win.iconified != 0;
}

fn bindVirglTarget(win: *st.Window) bool {
    if (OS.MakeCurrent == null) return false;
    const width = st.getWindowWidth(win);
    const height = st.getWindowHeight(win);
    const target = ensureBacking(win, width, height) orelse return false;

    if (OS.MakeCurrent.?(win.ctx.osmesa_handle, target, GL_UNSIGNED_BYTE, width, height) == 0) {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to make VirGL context current");
        return false;
    }
    if (OS.PixelStore) |ps| {
        ps(OSMESA_ROW_LENGTH, width);
        ps(OSMESA_Y_UP, 0);
    }
    win.ctx.osmesa_buffer = target;
    win.ctx.osmesa_width = width;
    win.ctx.osmesa_height = height;
    win.ctx.stride = width;
    return true;
}

pub fn makeContextCurrentOSMesa(w: ?*st.Window) callconv(.c) void {
    if (w == null) {
        if (OS.MakeCurrent != null) {
            _ = OS.MakeCurrent.?(null, null, GL_UNSIGNED_BYTE, 0, 0);
        }
        st.setCurrentWindow(null);
        return;
    }

    const win = w.?;
    if (win.ctx.osmesa_handle == null or OS.MakeCurrent == null) {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Context is not initialized");
        return;
    }

    const ok = if (isVirgl()) bindVirglTarget(win) else bindNonVirglTarget(win, false);
    if (!ok) return;

    const gpa = win.ctx.getProcAddress orelse getProcAddressOSMesa;
    if (gpa("glGetString")) |p| win.ctx.GetString = @ptrCast(p);
    if (gpa("glGetIntegerv")) |p| win.ctx.GetIntegerv = @ptrCast(p);
    if (gpa("glGetStringi")) |p| win.ctx.GetStringi = @ptrCast(p) else win.ctx.GetStringi = null;
    if (gpa("glFinish")) |p| win.ctx.Finish = @ptrCast(p);
    if (gpa("glClear")) |p| win.ctx.Clear = @ptrCast(p);
    if (gpa("glClearColor")) |p| win.ctx.ClearColor = @ptrCast(p);

    st.setCurrentWindow(win);
}

pub fn swapBuffersOSMesa(w: ?*st.Window) callconv(.c) void {
    const win = w orelse return;
    if (win.ctx.osmesa_handle == null or OS.handle == null) return;

    if (win.ctx.Finish) |f| f();

    if (isVirgl()) {
        if (OS.vtest_swap_buffers) |f| f();
        return;
    }

    // Pre-lock the next ANativeWindow buffer and bind it for the next frame.
    _ = bindNonVirglTarget(win, true);
}

pub fn swapIntervalOSMesa(interval: c_int) callconv(.c) void {
    if (isVirgl()) {
        egl.swapIntervalEGL(interval);
    }
}

pub fn destroyContextOSMesa(w: ?*st.Window) callconv(.c) void {
    const win = w orelse return;

    if (win.ctx.buffer_locked and win.native != null) {
        _ = c.ANativeWindow_unlockAndPost(win.native);
    }
    win.ctx.buffer_locked = false;

    if (win.ctx.osmesa_handle != null and OS.DestroyContext != null and OS.handle != null) {
        OS.DestroyContext.?(win.ctx.osmesa_handle);
    }
    win.ctx.osmesa_handle = null;
    win.ctx.osmesa_buffer = null;

    if (win.ctx.backing) |b| {
        c.free(@ptrCast(b));
        win.ctx.backing = null;
    }
    win.ctx.backing_size = 0;
    win.ctx.osmesa_width = 0;
    win.ctx.osmesa_height = 0;

    if (win.ctx.egl_surface != null or win.ctx.egl_handle != null) {
        egl.destroyContextEGL(win);
    }

    if (st.getCurrentWindow() == win) {
        st.setCurrentWindow(null);
    }
}

fn putPair(arr: *[24]c_int, idx: *usize, a: c_int, b: c_int) void {
    if (idx.* + 2 >= arr.len) return;
    arr[idx.*] = a;
    arr[idx.* + 1] = b;
    idx.* += 2;
}

pub fn createContextOSMesa(window: *st.Window, ctxconfig: *const st.ContextConfig, fbconfig: *const st.FramebufferConfig) bool {
    if (OS.handle == null and !initOSMesa()) return false;
    if (OS.CreateContext == null) {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: OSMesaCreateContext is not available");
        return false;
    }

    const virgl = isVirgl();
    if (virgl) {
        if (!egl.initEGL() or egl.E.display == null) {
            st.setError(K.GLFW_API_UNAVAILABLE, "OSMesa: VirGL requires EGL");
            return false;
        }
        if (egl.E.ChooseConfig == null or
            egl.E.GetConfigAttrib == null or
            egl.E.BindAPI == null or
            egl.E.CreateWindowSurface == null or
            egl.E.CreateContext == null or
            egl.E.DestroyContext == null)
        {
            st.setError(K.GLFW_API_UNAVAILABLE, "OSMesa: VirGL EGL functions unavailable");
            return false;
        }
        if (window.native == null) {
            st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: VirGL native window is null");
            return false;
        }

        const attrs = [_]c.EGLint{
            egl.EGL_BLUE_SIZE,      8,
            egl.EGL_GREEN_SIZE,     8,
            egl.EGL_RED_SIZE,       8,
            egl.EGL_ALPHA_SIZE,     8,
            egl.EGL_DEPTH_SIZE,     24,
            egl.EGL_SURFACE_TYPE,   egl.EGL_WINDOW_BIT | egl.EGL_PIXMAP_BIT,
            egl.EGL_RENDERABLE_TYPE, egl.EGL_OPENGL_ES2_BIT,
            egl.EGL_NONE,
        };

        var config: c.EGLConfig = null;
        var num_configs: c.EGLint = 0;
        if (egl.E.ChooseConfig.?(egl.E.display, &attrs, &config, 1, &num_configs) != 1 or num_configs == 0 or config == null) {
            st.setError(K.GLFW_API_UNAVAILABLE, "OSMesa: VirGL eglChooseConfig found no matching config");
            return false;
        }

        var vid: c.EGLint = 0;
        if (egl.E.GetConfigAttrib.?(egl.E.display, config, egl.EGL_NATIVE_VISUAL_ID, &vid) != 1) {
            st.setError(K.GLFW_API_UNAVAILABLE, "OSMesa: VirGL eglGetConfigAttrib failed");
            return false;
        }

        if (vid != 0) _ = c.ANativeWindow_setBuffersGeometry(window.native, 0, 0, vid);

        if (egl.E.BindAPI.?(egl.EGL_OPENGL_ES_API) == 0) {
            st.setError(K.GLFW_API_UNAVAILABLE, "OSMesa: VirGL eglBindAPI failed");
            return false;
        }

        const surf = egl.E.CreateWindowSurface.?(egl.E.display, config, window.native, null);
        if (surf == null) {
            st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: VirGL failed to create window surface");
            return false;
        }
        window.ctx.egl_surface = surf;
        window.ctx.egl_config = config;

        const cattrs = [_]c.EGLint{ egl.EGL_CONTEXT_CLIENT_VERSION, 3, egl.EGL_NONE };
        const ectx = egl.E.CreateContext.?(egl.E.display, config, null, &cattrs);
        if (ectx == null) {
            egl.destroyContextEGL(window);
            st.setError(K.GLFW_VERSION_UNAVAILABLE, "OSMesa: VirGL failed to create EGL context");
            return false;
        }
        window.ctx.egl_handle = ectx;

        if (!ensureVtestStarted(window)) {
            egl.destroyContextEGL(window);
            return false;
        }
    }

    if (ctxconfig.client == K.GLFW_OPENGL_ES_API) {
        if (virgl) egl.destroyContextEGL(window);
        st.setError(K.GLFW_API_UNAVAILABLE, "OSMesa: OpenGL ES is not available on OSMesa");
        return false;
    }

    var share: ?*anyopaque = null;
    if (ctxconfig.share) |sh| share = sh.ctx.osmesa_handle;

    var ctxh: ?*anyopaque = null;
    if (OS.CreateContextAttribs) |cca| {
        var attribs: [24]c_int = undefined;
        var idx: usize = 0;
        putPair(&attribs, &idx, OSMESA_FORMAT, OSMESA_RGBA);
        putPair(&attribs, &idx, OSMESA_DEPTH_BITS, fbconfig.depthBits);
        putPair(&attribs, &idx, OSMESA_STENCIL_BITS, fbconfig.stencilBits);
        if (ctxconfig.profile != 0) {
            putPair(&attribs, &idx, OSMESA_PROFILE, if (ctxconfig.profile == K.GLFW_OPENGL_CORE_PROFILE) OSMESA_CORE_PROFILE else OSMESA_COMPAT_PROFILE);
        }
        if (ctxconfig.major > 1) {
            putPair(&attribs, &idx, OSMESA_CONTEXT_MAJOR_VERSION, ctxconfig.major);
            putPair(&attribs, &idx, OSMESA_CONTEXT_MINOR_VERSION, ctxconfig.minor);
        }
        if (idx >= attribs.len) idx = attribs.len - 1;
        attribs[idx] = 0;
        ctxh = cca(&attribs, share);
    }

    if (ctxh == null) {
        ctxh = OS.CreateContext.?(OSMESA_RGBA, share);
    }
    if (ctxh == null) {
        if (virgl) egl.destroyContextEGL(window);
        st.setError(K.GLFW_VERSION_UNAVAILABLE, "OSMesa: Failed to create context");
        return false;
    }

    window.ctx.osmesa_handle = ctxh;
    window.ctx.osmesa_buffer = null;
    window.ctx.osmesa_width = 0;
    window.ctx.osmesa_height = 0;
    window.ctx.backing = null;
    window.ctx.backing_size = 0;
    window.ctx.buffer_locked = false;
    window.ctx.stride = 0;

    window.ctx.makeCurrent = makeContextCurrentOSMesa;
    window.ctx.swapBuffers = swapBuffersOSMesa;
    window.ctx.swapInterval = swapIntervalOSMesa;
    window.ctx.extensionSupported = extensionSupportedOSMesa;
    window.ctx.getProcAddress = getProcAddressOSMesa;
    window.ctx.destroy = destroyContextOSMesa;

    return true;
}

// ---------------------------------------------------------------------------
// Public OSMesa accessor helpers (called by exports in main.zig)
// ---------------------------------------------------------------------------

pub fn getColorBufferImpl(handle: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int, format: [*c]c_int, buffer: [*c]?*anyopaque) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    const win = st.fromGlfw(handle) orelse return K.GLFW_FALSE;
    if (win.ctx.client == K.GLFW_NO_API or win.ctx.osmesa_handle == null or OS.GetColorBuffer == null) {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to retrieve color buffer");
        return K.GLFW_FALSE;
    }
    var mw: c_int = 0;
    var mh: c_int = 0;
    var mf: c_int = 0;
    var mb: ?*anyopaque = null;
    if (OS.GetColorBuffer.?(win.ctx.osmesa_handle, &mw, &mh, &mf, &mb) == 0) {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to retrieve color buffer");
        return K.GLFW_FALSE;
    }
    if (width != null) width.* = mw;
    if (height != null) height.* = mh;
    if (format != null) format.* = mf;
    if (buffer != null) buffer.* = mb;
    return K.GLFW_TRUE;
}

pub fn getDepthBufferImpl(handle: ?*gt.GLFWwindow, width: [*c]c_int, height: [*c]c_int, bytes_per_value: [*c]c_int, buffer: [*c]?*anyopaque) c_int {
    if (!st.requireInit()) return K.GLFW_FALSE;
    const win = st.fromGlfw(handle) orelse return K.GLFW_FALSE;
    if (win.ctx.client == K.GLFW_NO_API or win.ctx.osmesa_handle == null or OS.GetDepthBuffer == null) {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to retrieve depth buffer");
        return K.GLFW_FALSE;
    }
    var mw: c_int = 0;
    var mh: c_int = 0;
    var mbv: c_int = 0;
    var mb: ?*anyopaque = null;
    if (OS.GetDepthBuffer.?(win.ctx.osmesa_handle, &mw, &mh, &mbv, &mb) == 0) {
        st.setError(K.GLFW_PLATFORM_ERROR, "OSMesa: Failed to retrieve depth buffer");
        return K.GLFW_FALSE;
    }
    if (width != null) width.* = mw;
    if (height != null) height.* = mh;
    if (bytes_per_value != null) bytes_per_value.* = mbv;
    if (buffer != null) buffer.* = mb;
    return K.GLFW_TRUE;
}
