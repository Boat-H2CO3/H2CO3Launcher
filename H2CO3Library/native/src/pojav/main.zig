//! `libpojavexec.so` root module: owns the 51 exported functions and orchestrates the
//! GL4ES / OSMesa (Zink, Freedreno, custom gallium) / VirGL / Vulkan render bridges,
//! dual-VM JNI setup, V3 input bridge and JLI JVM launcher.
const std = @import("std");
const c = @import("c");
const common = @import("common");

const environ = @import("environ.zig");
const egl_loader = @import("egl_loader.zig");
const osmesa_loader = @import("osmesa_loader.zig");
const gl_bridge = @import("gl_bridge.zig");
const osm_bridge = @import("osm_bridge.zig");
const virgl = @import("virgl.zig");
const input_bridge = @import("input_bridge.zig");
const hooks = @import("hooks.zig");
const jre_launcher = @import("jre_launcher.zig");

const log = common.log;
const jni = common.jni;
const TAG: [*:0]const u8 = "pojavexec";

// Keep explicit references to loader modules that provide exported vars / globals.
comptime {
    _ = osmesa_loader;
}

// Exported variables (`config`, `pojav_environ`, `potatoBridge`) live in their modules:
//   egl_loader.zig -> config
//   environ.zig    -> pojav_environ
//   virgl.zig      -> potatoBridge

// ---------------------------------------------------------------------------
// Render bridge dispatch table
// ---------------------------------------------------------------------------

const BridgeTable = struct {
    init: ?*const fn () bool = null,
    init_context: ?*const fn (?*anyopaque) ?*anyopaque = null,
    make_current: ?*const fn (?*anyopaque) void = null,
    get_current: ?*const fn () ?*anyopaque = null,
    swap_buffers: ?*const fn () void = null,
    setup_window: ?*const fn () void = null,
    swap_interval: ?*const fn (c_int) void = null,
};

const gl_bridge_tbl = BridgeTable{
    .init = gl_bridge.gl_init,
    .init_context = gl_bridge.gl_init_context,
    .make_current = gl_bridge.gl_make_current,
    .get_current = gl_bridge.gl_get_current,
    .swap_buffers = gl_bridge.gl_swap_buffers,
    .setup_window = gl_bridge.gl_setup_window,
    .swap_interval = gl_bridge.gl_swap_interval,
};

const osm_bridge_tbl = BridgeTable{
    .init = osm_bridge.osm_init,
    .init_context = osm_bridge.osm_init_context,
    .make_current = osm_bridge.osm_make_current,
    .get_current = osm_bridge.osm_get_current,
    .swap_buffers = osm_bridge.osm_swap_buffers,
    .setup_window = osm_bridge.osm_setup_window,
    .swap_interval = osm_bridge.osm_swap_interval,
};

var br: BridgeTable = .{};
var bridge_tbl_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);
var jni_onload_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

fn setGlBridgeTbl() void {
    _ = c.pthread_mutex_lock(&bridge_tbl_mutex);
    br = gl_bridge_tbl;
    _ = c.pthread_mutex_unlock(&bridge_tbl_mutex);
}

fn setOsmBridgeTbl() void {
    _ = c.pthread_mutex_lock(&bridge_tbl_mutex);
    br = osm_bridge_tbl;
    _ = c.pthread_mutex_unlock(&bridge_tbl_mutex);
}

fn snapshotBridge() BridgeTable {
    _ = c.pthread_mutex_lock(&bridge_tbl_mutex);
    defer _ = c.pthread_mutex_unlock(&bridge_tbl_mutex);
    return br;
}

var fps_counter = std.atomic.Value(u32).init(0);

// ---------------------------------------------------------------------------
// JNI_OnLoad (dual-VM: first VM is Dalvik/Android, second distinct VM is JRE)
// ---------------------------------------------------------------------------

fn globalClassRef(env: [*c]c.JNIEnv, name: [*:0]const u8) c.jclass {
    const tmp = jni.findClass(env, name) orelse return null;
    defer jni.deleteLocal(env, tmp);
    if (jni.t(env).NewGlobalRef) |ngr| {
        const g = ngr(env, tmp);
        if (jni.hasExc(env)) jni.clearExc(env);
        return @ptrCast(g);
    }
    return null;
}

fn cacheDirectBufferField(env: [*c]c.JNIEnv, cls: c.jclass, field_name: [*:0]const u8, is_key: bool) void {
    if (cls == null) return;
    const fid = jni.getStaticField(env, cls, field_name, "Ljava/nio/ByteBuffer;") orelse return;
    const get_obj = jni.t(env).GetStaticObjectField orelse return;
    const buf_obj = get_obj(env, cls, fid);
    if (buf_obj == null) {
        jni.clearExc(env);
        return;
    }
    defer jni.deleteLocal(env, buf_obj);

    if (is_key) {
        environ.pojav_environ.?.keyDownBuffer = null;
    } else {
        environ.pojav_environ.?.mouseDownBuffer = null;
    }
    if (jni.t(env).GetDirectBufferAddress) |ga| {
        if (ga(env, buf_obj)) |addr| {
            if (is_key) {
                environ.pojav_environ.?.keyDownBuffer = @ptrCast(@alignCast(addr));
            } else {
                environ.pojav_environ.?.mouseDownBuffer = @ptrCast(@alignCast(addr));
            }
        }
    }
    if (jni.t(env).GetDirectBufferCapacity) |gc| {
        const cap = gc(env, buf_obj);
        if (is_key) input_bridge.setKeyDownCapacity(cap) else input_bridge.setMouseDownCapacity(cap);
    }
    jni.clearExc(env);
}

export fn JNI_OnLoad(vm: [*c]c.JavaVM, reserved: ?*anyopaque) callconv(.c) c.jint {
    _ = reserved;
    if (vm == null) return -1;

    const p = environ.ensureEnviron() orelse {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "JNI_OnLoad: pojav_environ unavailable", .{});
        return -1;
    };

    var envp: [*c]c.JNIEnv = null;
    const get_env = jni.jvmTbl(vm).GetEnv orelse return -1;
    if (get_env(vm, @ptrCast(&envp), c.JNI_VERSION_1_4) != c.JNI_OK or envp == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "JNI_OnLoad: GetEnv failed", .{});
        return -1;
    }
    const local_env = envp;

    _ = c.pthread_mutex_lock(&jni_onload_mutex);

    if (p.dalvikJavaVMPtr == null) {
        log.logcat(log.ANDROID_LOG_INFO, TAG, "JNI_OnLoad: saving Dalvik VM environment", .{});
        p.dalvikJavaVMPtr = vm;
        p.dalvikJNIEnvPtr_ANDROID = local_env;
        p.isUseStackQueueCall = false;

        p.bridgeClazz = globalClassRef(local_env, "org/lwjgl/glfw/CallbackBridge");
        if (p.bridgeClazz != null) {
            p.method_accessAndroidClipboard = jni.getStaticMethod(local_env, p.bridgeClazz, "accessAndroidClipboard", "(ILjava/lang/String;)Ljava/lang/String;");
            p.method_onGrabStateChanged = jni.getStaticMethod(local_env, p.bridgeClazz, "onGrabStateChanged", "(Z)V");
        } else {
            log.logcat(log.ANDROID_LOG_WARN, TAG, "JNI_OnLoad: CallbackBridge class not found on Dalvik VM", .{});
        }
    }

    const is_dalvik = (p.dalvikJavaVMPtr == vm);
    var setup_jre = false;
    if (!is_dalvik and p.runtimeJavaVMPtr == null) {
        setup_jre = true;
        p.runtimeJavaVMPtr = vm;
        p.runtimeJNIEnvPtr_JRE = local_env;
    }

    _ = c.pthread_mutex_unlock(&jni_onload_mutex);

    if (is_dalvik) {
        // Runs on every Dalvik load (re-registers natives on re-entry).
        input_bridge.registerDalvikInputNatives(local_env);
    } else if (setup_jre) {
        log.logcat(log.ANDROID_LOG_INFO, TAG, "JNI_OnLoad: saving JRE VM environment and installing hooks", .{});
        p.vmGlfwClass = globalClassRef(local_env, "org/lwjgl/glfw/GLFW");
        if (p.vmGlfwClass != null) {
            p.method_glftSetWindowAttrib = jni.getStaticMethod(local_env, p.vmGlfwClass, "glfwSetWindowAttrib", "(JII)V");
            p.method_internalWindowSizeChanged = jni.getStaticMethod(local_env, p.vmGlfwClass, "internalWindowSizeChanged", "(JII)V");
            cacheDirectBufferField(local_env, p.vmGlfwClass, "keyDownBuffer", true);
            cacheDirectBufferField(local_env, p.vmGlfwClass, "mouseDownBuffer", false);
        } else {
            log.logcat(log.ANDROID_LOG_WARN, TAG, "JNI_OnLoad: GLFW class not found on JRE VM", .{});
        }
        jni.clearExc(local_env);

        hooks.installHookExec(local_env);
        hooks.installLwjglDlopenHook(local_env);
        hooks.installEmuiMitigation(local_env);
    }

    @atomicStore(c.jboolean, &p.isGrabbing, 0, .monotonic);
    return c.JNI_VERSION_1_4;
}

// ---------------------------------------------------------------------------
// JRE launcher and bridge window lifecycle JNI
// ---------------------------------------------------------------------------

export fn Java_com_oracle_dalvik_VMLauncher_launchJVM(env: [*c]c.JNIEnv, cls: c.jclass, args_array: c.jobjectArray) callconv(.c) c.jint {
    return jre_launcher.launchJVMImpl(env, cls, args_array);
}

export fn Java_net_kdt_pojavlaunch_utils_JREUtils_releaseBridgeWindow(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void {
    _ = env;
    _ = cls;
    environ.lockBridge();
    var taken: ?*c.ANativeWindow = null;
    if (environ.pojav_environ) |p| {
        taken = p.pojavWindow;
        p.pojavWindow = null;
    }
    environ.unlockBridge();
    if (taken) |w| c.ANativeWindow_release(w);
}

export fn Java_org_lwjgl_glfw_CallbackBridge_setupBridgeWindow(env: [*c]c.JNIEnv, cls: c.jclass, surface: c.jobject) callconv(.c) void {
    _ = cls;
    const new_win: ?*c.ANativeWindow = if (env != null and surface != null) c.ANativeWindow_fromSurface(env, surface) else null;
    if (environ.ensureEnviron() != null) {
        environ.swapPojavWindow(new_win);
    } else if (new_win) |w| {
        c.ANativeWindow_release(w);
    }

    const tbl = snapshotBridge();
    if (tbl.setup_window) |f| f();
}

export fn Java_org_lwjgl_glfw_CallbackBridge_getFps(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) c.jint {
    _ = env;
    _ = cls;
    return @intCast(fps_counter.swap(0, .acq_rel) & 0x7fffffff);
}

// ---------------------------------------------------------------------------
// CallbackBridge JNI exports
// ---------------------------------------------------------------------------

export fn Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard(env: [*c]c.JNIEnv, cls: c.jclass, action: c.jint, copy_src: c.jbyteArray) callconv(.c) c.jstring {
    _ = cls;
    return input_bridge.nativeClipboardImpl(env, action, copy_src);
}

export fn Java_org_lwjgl_glfw_CallbackBridge_nativeSendData(env: [*c]c.JNIEnv, cls: c.jclass, is_android: c.jboolean, event_type: c.jint, data: c.jstring) callconv(.c) void {
    _ = cls;
    input_bridge.nativeSendDataImpl(is_android, event_type, data, env);
}

export fn Java_org_lwjgl_glfw_CallbackBridge_nativeSetGrabbing(env: [*c]c.JNIEnv, cls: c.jclass, grabbing: c.jboolean) callconv(.c) void {
    _ = env;
    _ = cls;
    input_bridge.nativeSetGrabbingImpl(grabbing);
}

export fn Java_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(env: [*c]c.JNIEnv, cls: c.jclass, input_ready: c.jboolean) callconv(.c) c.jboolean {
    _ = env;
    _ = cls;
    return input_bridge.setInputReadyImpl(input_ready);
}

export fn Java_org_lwjgl_glfw_CallbackBridge_nativeSetWindowAttrib(env: [*c]c.JNIEnv, cls: c.jclass, attrib: c.jint, value: c.jint) callconv(.c) void {
    input_bridge.nativeSetWindowAttribImpl(env, cls, attrib, value);
}

// ---------------------------------------------------------------------------
// GLFW JNI exports (LWJGL-POJAV VM)
// ---------------------------------------------------------------------------

export fn Java_org_lwjgl_glfw_GLFW_glfwSetCursorPos(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, xpos: c.jdouble, ypos: c.jdouble) callconv(.c) void {
    _ = env;
    _ = cls;
    _ = window;
    input_bridge.glfwSetCursorPosImpl(xpos, ypos);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwGetCursorPos(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, xpos: c.jobject, ypos: c.jobject) callconv(.c) void {
    _ = cls;
    _ = window;
    input_bridge.nglfwGetCursorPosImpl(env, xpos, ypos);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwGetCursorPosA(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, xpos: c.jdoubleArray, ypos: c.jdoubleArray) callconv(.c) void {
    _ = cls;
    _ = window;
    input_bridge.nglfwGetCursorPosAImpl(env, xpos, ypos);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetCharCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setCharCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetCharModsCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setCharModsCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetCursorEnterCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setCursorEnterCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetCursorPosCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setCursorPosCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetFramebufferSizeCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setFramebufferSizeCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetKeyCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setKeyCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetMouseButtonCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setMouseButtonCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetScrollCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setScrollCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetWindowSizeCallback(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong, ptr: c.jlong) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    _ = window;
    return input_bridge.setWindowSizeCallbackImpl(ptr);
}

export fn Java_org_lwjgl_glfw_GLFW_nglfwSetShowingWindow(env: [*c]c.JNIEnv, cls: c.jclass, window: c.jlong) callconv(.c) void {
    _ = env;
    _ = cls;
    input_bridge.setShowingWindowImpl(window);
}

// ---------------------------------------------------------------------------
// JavaCritical JNI exports (3; no JavaCritical_...nglfwGetCursorPos non-A variant)
// ---------------------------------------------------------------------------

export fn JavaCritical_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(input_ready: c.jboolean) callconv(.c) c.jboolean {
    return input_bridge.setInputReadyImpl(input_ready);
}

export fn JavaCritical_org_lwjgl_glfw_GLFW_glfwSetCursorPos(window: c.jlong, xpos: c.jdouble, ypos: c.jdouble) callconv(.c) void {
    _ = window;
    input_bridge.glfwSetCursorPosImpl(xpos, ypos);
}

export fn JavaCritical_org_lwjgl_glfw_GLFW_nglfwGetCursorPosA(window: c.jlong, lengthx: c.jint, xpos: [*c]c.jdouble, lengthy: c.jint, ypos: [*c]c.jdouble) callconv(.c) void {
    input_bridge.nglfwGetCursorPosACriticalImpl(window, lengthx, xpos, lengthy, ypos);
}

// ---------------------------------------------------------------------------
// RendererInit / Vulkan JNI exports
// ---------------------------------------------------------------------------

export fn Java_org_lwjgl_opengl_RendererInit_nativeInitGl4esInternals(env: [*c]c.JNIEnv, cls: c.jclass, function_provider: c.jobject) callconv(.c) void {
    _ = cls;
    gl_bridge.initGl4esInternalsImpl(env, function_provider);
}

export fn Java_org_lwjgl_vulkan_VK_getVulkanDriverHandle(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    if (hooks.maybeLoadVulkanImpl()) |h| {
        return @as(c.jlong, @bitCast(@as(u64, @intFromPtr(h))));
    }
    return 0;
}

// ---------------------------------------------------------------------------
// Vulkan loader C exports
// ---------------------------------------------------------------------------

export fn load_vulkan() callconv(.c) void {
    hooks.loadVulkanImpl();
}

export fn maybe_load_vulkan() callconv(.c) ?*anyopaque {
    return hooks.maybeLoadVulkanImpl();
}

// ---------------------------------------------------------------------------
// Pojav rendering bridge C exports
// ---------------------------------------------------------------------------

fn isZRenderRenderer() bool {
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

export fn pojavInitOpenGL() callconv(.c) c_int {
    const p = environ.ensureEnviron() orelse return 0;

    if (c.getenv("FORCE_VSYNC")) |fv| {
        if (std.mem.eql(u8, std.mem.span(@as([*:0]const u8, @ptrCast(fv))), "true")) {
            @atomicStore(bool, &p.force_vsync, true, .monotonic);
        }
    }

    const zrender_mode = isZRenderRenderer();
    const r_raw = c.getenv("POJAV_RENDERER");
    if (r_raw == null and !zrender_mode) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "POJAV_RENDERER is not set; cannot initialize OpenGL bridge", .{});
        return 0;
    }
    const renderer: [:0]const u8 = if (r_raw) |r| std.mem.span(@as([*:0]const u8, @ptrCast(r))) else "zrender";

    if (zrender_mode) {
        log.logcat(log.ANDROID_LOG_INFO, TAG, "ZRender renderer active: initializing native EGL bridge", .{});
        environ.setConfigRenderer(environ.RENDERER_GL4ES);
        setGlBridgeTbl();
    } else if (std.mem.startsWith(u8, renderer, "opengles")) {
        environ.setConfigRenderer(environ.RENDERER_GL4ES);
        setGlBridgeTbl();
    } else if (std.mem.eql(u8, renderer, "gallium_virgl")) {
        environ.setConfigRenderer(environ.RENDERER_VIRGL);
        _ = c.setenv("GALLIUM_DRIVER", "virpipe", 1);
        _ = virgl.loadSymbolsVirGL();
        return if (virgl.virglInitImpl() != 0) 1 else 0;
    } else if (std.mem.eql(u8, renderer, "vulkan_zink")) {
        environ.setConfigRenderer(environ.RENDERER_VK_ZINK);
        hooks.loadVulkanImpl();
        _ = c.setenv("GALLIUM_DRIVER", "zink", 1);
        setOsmBridgeTbl();
    } else if (std.mem.eql(u8, renderer, "gallium_freedreno")) {
        environ.setConfigRenderer(environ.RENDERER_VK_ZINK);
        hooks.loadVulkanImpl();
        _ = c.setenv("GALLIUM_DRIVER", "freedreno", 1);
        _ = c.setenv("MESA_LOADER_DRIVER_OVERRIDE", "kgsl", 1);
        setOsmBridgeTbl();
    } else if (std.mem.eql(u8, renderer, "custom_gallium")) {
        environ.setConfigRenderer(environ.RENDERER_VK_ZINK);
        hooks.loadVulkanImpl();
        setOsmBridgeTbl();
    } else {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "Unknown POJAV_RENDERER '{s}'; refusing to init bridge", .{renderer});
        return 0;
    }

    const tbl = snapshotBridge();
    if (tbl.init) |init_fn| {
        if (init_fn()) {
            if (tbl.setup_window) |setup_fn| setup_fn();
            return 1;
        }
    }
    log.logcat(log.ANDROID_LOG_ERROR, TAG, "Render bridge init failed for renderer '{s}'", .{renderer});
    return 0;
}

export fn pojavInit() callconv(.c) c_int {
    const p = environ.ensureEnviron() orelse return 0;

    if (environ.acquirePojavWindowRef()) |win| {
        defer c.ANativeWindow_release(win);
        const w = c.ANativeWindow_getWidth(win);
        const h = c.ANativeWindow_getHeight(win);
        @atomicStore(c_int, &p.savedWidth, w, .monotonic);
        @atomicStore(c_int, &p.savedHeight, h, .monotonic);
        _ = c.ANativeWindow_setBuffersGeometry(win, w, h, c.AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM);
    }

    return pojavInitOpenGL();
}

export fn pojavTerminate() callconv(.c) void {
    const p = environ.pojav_environ orelse return;
    const r = environ.getConfigRenderer();
    switch (r) {
        environ.RENDERER_GL4ES => {
            gl_bridge.gl_terminate();
            if (egl_loader.loadEgl()) {
                if (egl_loader.g_EglDisplay) |dpy| {
                    if (egl_loader.eglMakeCurrent_p) |mc| _ = mc(dpy, null, null, null);
                    if (egl_loader.eglTerminate_p) |et| _ = et(dpy);
                }
                if (egl_loader.eglReleaseThread_p) |rt| _ = rt();
            }
            egl_loader.g_EglDisplay = null;
            virgl.potatoBridge.eglContext = null;
            virgl.potatoBridge.eglDisplay = null;
            virgl.potatoBridge.eglSurface = null;
        },
        environ.RENDERER_VK_ZINK => {
            osm_bridge.osm_terminate();
        },
        environ.RENDERER_VIRGL => {
            virgl.virglTerminateImpl();
        },
        else => {},
    }
    p.mainWindowBundle = null;
}

export fn pojavSetWindowHint(hint: c_int, value: c_int) callconv(.c) void {
    const GLFW_CLIENT_API: c_int = 0x22001;
    if (hint != GLFW_CLIENT_API) return;
    _ = environ.ensureEnviron() orelse return;

    if (value == 0) {
        // GLFW_NO_API -> Vulkan (initialized Java-side)
        environ.setConfigRenderer(environ.RENDERER_VULKAN);
    } else if (value == 0x30001 or value == 0x30002) {
        // GLFW_OPENGL_API / GLFW_OPENGL_ES_API -> restore GL bridge if previously set to NO_API
        if (environ.getConfigRenderer() == environ.RENDERER_VULKAN) {
            environ.setConfigRenderer(environ.RENDERER_GL4ES);
            setGlBridgeTbl();
        }
    } else {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "pojavSetWindowHint: unimplemented client API 0x{x} ignored (no abort)", .{value});
    }
}

export fn pojavGetCurrentContext() callconv(.c) ?*anyopaque {
    if (environ.getConfigRenderer() == environ.RENDERER_VIRGL) {
        return virgl.virglGetCurrentContextImpl();
    }
    const tbl = snapshotBridge();
    if (tbl.get_current) |f| return f();
    return null;
}

export fn pojavCreateContext(context_src: ?*anyopaque) callconv(.c) ?*anyopaque {
    const r = environ.getConfigRenderer();
    if (r == environ.RENDERER_VULKAN) {
        if (environ.pojav_environ) |p| return @ptrCast(p.pojavWindow);
        return null;
    }
    if (r == environ.RENDERER_VIRGL) {
        return virgl.virglCreateContextImpl(context_src);
    }
    const tbl = snapshotBridge();
    if (tbl.init_context) |f| return f(context_src);
    return null;
}

export fn pojavMakeCurrent(window: ?*anyopaque) callconv(.c) void {
    if (c.getenv("POJAV_BIG_CORE_AFFINITY") != null) {
        hooks.bigcoreSetAffinity();
    }
    if (environ.getConfigRenderer() == environ.RENDERER_VIRGL) {
        virgl.virglMakeCurrentImpl(window);
        return;
    }
    const tbl = snapshotBridge();
    if (tbl.make_current) |f| f(window);
}

export fn pojavSwapBuffers() callconv(.c) void {
    _ = fps_counter.fetchAdd(1, .monotonic);
    if (environ.getConfigRenderer() == environ.RENDERER_VIRGL) {
        virgl.virglSwapBuffersImpl();
        return;
    }
    const tbl = snapshotBridge();
    if (tbl.swap_buffers) |f| f();
}

export fn pojavSwapInterval(interval: c_int) callconv(.c) void {
    if (environ.getConfigRenderer() == environ.RENDERER_VIRGL) {
        virgl.virglSwapIntervalImpl(interval);
        return;
    }
    const tbl = snapshotBridge();
    if (tbl.swap_interval) |f| f(interval);
}

export fn pojavSetInjectorCallback(cb: common.abi.H2CO3LauncherInjectorfun) callconv(.c) void {
    common.abi.h2co3LauncherSetInjectorCallback(cb);
}

export fn pojavSetHitResultType(t: c_int) callconv(.c) void {
    common.abi.h2co3LauncherSetHitResultType(t);
}

export fn pojavStartPumping() callconv(.c) void {
    input_bridge.startPumpingImpl();
}

export fn pojavStopPumping() callconv(.c) void {
    input_bridge.stopPumpingImpl();
}

export fn pojavPumpEvents(window: ?*anyopaque) callconv(.c) void {
    input_bridge.pumpEventsImpl(window);
}

// ---------------------------------------------------------------------------
// Other C ABI exports
// ---------------------------------------------------------------------------

export fn setNativeWindowSwapInterval(native_window: ?*c.ANativeWindow, swap_interval: c_int) callconv(.c) void {
    osm_bridge.setNativeWindowSwapIntervalImpl(native_window, swap_interval);
}

// ---------------------------------------------------------------------------
// VirGL C exports (loadSymbolsVirGL intentionally NOT exported)
// ---------------------------------------------------------------------------

export fn virglInit() callconv(.c) c_int {
    return virgl.virglInitImpl();
}

export fn virglMakeCurrent(window: ?*anyopaque) callconv(.c) void {
    virgl.virglMakeCurrentImpl(window);
}

export fn virglCreateContext(context_src: ?*anyopaque) callconv(.c) ?*anyopaque {
    return virgl.virglCreateContextImpl(context_src);
}

export fn virglGetCurrentContext() callconv(.c) ?*anyopaque {
    return virgl.virglGetCurrentContextImpl();
}

export fn virglSwapBuffers() callconv(.c) void {
    virgl.virglSwapBuffersImpl();
}

export fn virglSwapInterval(interval: c_int) callconv(.c) void {
    virgl.virglSwapIntervalImpl(interval);
}
