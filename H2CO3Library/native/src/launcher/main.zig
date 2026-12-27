//! libh2co3_launcher.so — JNI bridge, event queue/pipe, logger, exit trap, Vulkan info.
//! Exports exactly the 28 symbols listed in expected_exports.json.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const vk = @import("vk"); // module imported by build.zig; never reference vk externs

const jni = common.jni;
const logcat = common.log.logcat;

const state = @import("state.zig");
const events = @import("events.zig");
const logger = @import("logger.zig");
const exit_trap = @import("exit_trap.zig");
const vulkan_info = @import("vulkan_info.zig");

// Ensure module-level exports in sibling files (h2co3Launcher var, nominal_exit fn) are linked.
comptime {
    _ = state;
    _ = exit_trap;
    _ = vk;
}

// Re-export h2co3Launcher and nominal_exit are already `export` in state.zig/exit_trap.zig.
// Note: Zig only emits code/symbols from imported files if referenced (handled by comptime _ = above,
// plus runtime usage of state and exit_trap functions).

var injector_cb_bits: std.atomic.Value(usize) = .init(0);

fn attachToJvm() ?jni.AttachScope {
    const p = state.ensureInit() orelse return null;
    const vm = p.android_jvm;
    if (vm == null) return null;
    var sc = jni.AttachScope.init(vm);
    if (!sc.ok) {
        sc.deinit();
        return null;
    }
    return sc;
}

fn callBridgeVoidInt(name: [*:0]const u8, value: c_int) void {
    var sc = attachToJvm() orelse return;
    defer sc.deinit();
    const env = sc.env;

    const obj = state.getBridgeLocalRef(env) orelse return;
    defer jni.deleteLocal(env, obj);

    const cls_local = jni.t(env).GetObjectClass.?(env, obj);
    if (cls_local == null) return;
    defer jni.deleteLocal(env, cls_local);

    const mid = jni.getMethod(env, cls_local, name, "(I)V") orelse return;
    const args = [_]c.jvalue{.{ .i = value }};
    jni.t(env).CallVoidMethodA.?(env, obj, mid, &args);
    jni.clearExc(env);
}

fn getJavaVm(env: [*c]c.JNIEnv) [*c]c.JavaVM {
    if (env == null) return null;
    var vm: [*c]c.JavaVM = null;
    _ = jni.t(env).GetJavaVM.?(env, &vm);
    return vm;
}

export fn JNI_OnLoad(vm: [*c]c.JavaVM, reserved: ?*anyopaque) callconv(.c) c.jint {
    _ = reserved;
    state.touchCtor();
    const p = state.ensureInit();
    if (p != null and p.?.android_jvm == null) {
        p.?.android_jvm = vm;
    }

    if (vm != null) {
        var sc = jni.AttachScope.init(vm);
        defer sc.deinit();
        if (sc.ok) {
            // Ensure android_jvm is set even if struct already existed.
            if (p != null) {
                _ = c.pthread_mutex_lock(&state.g_mutex);
                if (p.?.android_jvm == null) p.?.android_jvm = vm;
                _ = c.pthread_mutex_unlock(&state.g_mutex);
            }
            _ = state.getBridgeClassGlobal(sc.env);
        }
    }
    return c.JNI_VERSION_1_2;
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setH2CO3LauncherBridge(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    bridge_arg: c.jobject,
) callconv(.c) void {
    const p = state.ensureInit() orelse return;
    const target = if (bridge_arg != null) bridge_arg else thiz;
    if (target == null or env == null) return;

    // Create new global refs BEFORE taking the lock.
    const new_gref = jni.t(env).NewGlobalRef.?(env, target);
    var new_cls_gref: c.jclass = null;
    const cls_local = jni.t(env).GetObjectClass.?(env, target);
    if (cls_local != null) {
        new_cls_gref = jni.t(env).NewGlobalRef.?(env, cls_local);
        jni.deleteLocal(env, cls_local);
    }

    _ = c.pthread_mutex_lock(&state.g_mutex);
    const old_gref = p.object_H2CO3LauncherBridge;
    if (new_gref != null) p.object_H2CO3LauncherBridge = new_gref;
    const prev_cls = p.class_H2CO3LauncherBridge;
    if (prev_cls == null and new_cls_gref != null) {
        p.class_H2CO3LauncherBridge = new_cls_gref;
        new_cls_gref = null;
    }
    _ = c.pthread_mutex_unlock(&state.g_mutex);

    if (old_gref != null and old_gref != new_gref) {
        jni.t(env).DeleteGlobalRef.?(env, old_gref);
    }
    if (new_cls_gref != null) {
        // Duplicate class ref or class already cached: drop the extra global ref.
        jni.t(env).DeleteGlobalRef.?(env, new_cls_gref);
    }
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_chdir(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    path: c.jstring,
) callconv(.c) c.jint {
    _ = thiz;
    _ = state.ensureInit();
    if (path == null or env == null) return -1;
    var len: usize = 0;
    const path_c = jni.javaStringToUtf8Alloc(env, path, &len);
    if (path_c == null) return -1;
    defer c.free(path_c); // always freed before returning
    return @intCast(c.chdir(path_c));
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setenv(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    key: c.jstring,
    value: c.jstring,
) callconv(.c) void {
    _ = thiz;
    _ = state.ensureInit();
    if (key == null or env == null) return;

    var klen: usize = 0;
    const key_c = jni.javaStringToUtf8Alloc(env, key, &klen);
    if (key_c == null) return;
    defer c.free(key_c);
    if (klen == 0) return; // setenv rejects empty names

    var vlen: usize = 0;
    const val_c = if (value != null) jni.javaStringToUtf8Alloc(env, value, &vlen) else null;
    defer if (val_c != null) c.free(val_c);

    if (val_c != null) {
        _ = c.setenv(key_c, val_c, 1);
    } else {
        _ = c.unsetenv(key_c);
    }
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_dlopen(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    path: c.jstring,
) callconv(.c) c.jlong {
    _ = thiz;
    _ = state.ensureInit();
    _ = c.dlerror();
    if (path == null or env == null) return 0;

    var len: usize = 0;
    const path_c = jni.javaStringToUtf8Alloc(env, path, &len);
    if (path_c == null) return 0;
    defer c.free(path_c); // runs on every path before return (fixes legacy leak)

    _ = c.dlerror();
    const handle = c.dlopen(path_c, c.RTLD_GLOBAL | c.RTLD_LAZY);
    const err = c.dlerror();

    const err_slice: []const u8 = if (err != null) std.mem.span(@as([*:0]const u8, @ptrCast(err))) else "none";
    const name_slice: []const u8 = if (len > 0) std.mem.span(@as([*:0]const u8, @ptrCast(path_c))) else "";
    logcat(if (handle != null) common.log.ANDROID_LOG_INFO else common.log.ANDROID_LOG_WARN, "H2CO3Launcher", "DLOPEN: loading {s} -> handle={*} (error={s})", .{ name_slice, handle, err_slice });

    // Free UTF-8 buffer before returning: defer executes here on return.
    return @as(c.jlong, @bitCast(@as(u64, @intFromPtr(handle))));
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setLdLibraryPath(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    path: c.jstring,
) callconv(.c) void {
    _ = thiz;
    _ = state.ensureInit();
    if (path == null or env == null) return;

    var len: usize = 0;
    const path_c = jni.javaStringToUtf8Alloc(env, path, &len);
    if (path_c == null) return;
    defer c.free(path_c);

    const UpdateFn = *const fn ([*c]const u8) callconv(.c) void;
    var update_fn: ?UpdateFn = null;

    const libdl = c.dlopen("libdl.so", c.RTLD_LAZY | c.RTLD_LOCAL);
    if (libdl != null) {
        defer _ = c.dlclose(libdl);
        _ = c.dlerror();
        var sym = c.dlsym(libdl, "android_update_LD_LIBRARY_PATH");
        if (sym == null) {
            _ = c.dlerror();
            sym = c.dlsym(libdl, "__loader_android_update_LD_LIBRARY_PATH");
        }
        if (sym != null) update_fn = @ptrCast(@alignCast(sym.?));
    }

    if (update_fn) |uf| {
        // Only update the linker namespace search path, never the LD_LIBRARY_PATH env var.
        // libjli.so's CreateExecutionEnvironment() inspects getenv("LD_LIBRARY_PATH"): if it
        // contains a lib/server or lib/client entry with libjvm.so that is not the prefix,
        // it sets mustsetenv=TRUE and re-execs <JAVA_HOME>/bin/java via execve(), which fails
        // with EACCES on Android (bin/java has no exec bit and /data/data exec is blocked).
        uf(path_c);
    } else {
        // Safe fallback when neither private symbol is present (never call NULL).
        logcat(common.log.ANDROID_LOG_WARN, "H2CO3Launcher", "setLdLibraryPath: android_update_LD_LIBRARY_PATH symbol not found", .{});
    }
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_nativeGetFps(
    env: [*c]c.JNIEnv,
    clazz: c.jobject,
) callconv(.c) c.jint {
    _ = env;
    _ = clazz;
    const p = state.ensureInit() orelse return 0;
    return @atomicRmw(c_int, &p.fps, .Xchg, 0, .seq_cst);
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setEventPipe(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
) callconv(.c) void {
    _ = env;
    _ = thiz;
    events.setEventPipe();
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_pushEvent(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    time: c.jlong,
    type_: c.jint,
    p1: c.jint,
    p2: c.jint,
) callconv(.c) void {
    _ = env;
    _ = thiz;
    events.pushEvent(time, type_, p1, p2);
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_redirectStdio(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    path: c.jstring,
) callconv(.c) c.jint {
    _ = thiz;
    return logger.redirectStdio(env, path);
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setupExitTrap(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    bridge: c.jobject,
) callconv(.c) void {
    _ = thiz;
    exit_trap.setupExitTrap(env, bridge);
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_refreshHitResultType(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
) callconv(.c) void {
    _ = env;
    _ = thiz;
    _ = state.ensureInit();
    const bits = injector_cb_bits.load(.acquire);
    if (bits != 0) {
        const cb: *const fn () callconv(.c) void = @ptrFromInt(bits);
        cb();
    }
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setH2CO3LauncherNativeWindow(
    env: [*c]c.JNIEnv,
    thiz: c.jobject,
    surface: c.jobject,
) callconv(.c) void {
    _ = thiz;
    const p = state.ensureInit() orelse return;

    var new_win: ?*c.ANativeWindow = null;
    if (surface != null and env != null) {
        new_win = c.ANativeWindow_fromSurface(env, surface);
    }

    _ = c.pthread_mutex_lock(&state.g_mutex);
    const old_win = p.window;
    p.window = new_win;
    _ = c.pthread_mutex_unlock(&state.g_mutex);

    if (old_win != null) {
        c.ANativeWindow_release(old_win); // release previous surface reference outside lock
    }

    if (new_win != null) {
        const w = c.ANativeWindow_getWidth(new_win);
        const h = c.ANativeWindow_getHeight(new_win);
        logcat(common.log.ANDROID_LOG_INFO, "H2CO3Launcher", "setH2CO3LauncherNativeWindow: win={*} size={d}x{d}", .{ new_win, w, h });
    }
}

// ---------------- C exports for cross-DSO consumers ----------------

export fn h2co3LauncherGetNativeWindow() callconv(.c) ?*c.ANativeWindow {
    const p = state.ensureInit() orelse return null;
    _ = c.pthread_mutex_lock(&state.g_mutex);
    defer _ = c.pthread_mutex_unlock(&state.g_mutex);
    return p.window; // borrowed reference (consumers do not release)
}

export fn h2co3LauncherWaitForEvent(timeout_ms: c_int) callconv(.c) c_int {
    return events.waitForEvent(timeout_ms);
}

export fn h2co3LauncherPollEvent(event: [*c]common.abi.H2CO3LauncherEvent) callconv(.c) c_int {
    return events.pollEvent(event);
}

export fn h2co3LauncherGetEventFd() callconv(.c) c_int {
    return events.getEventFd();
}

export fn h2co3LauncherPostEmptyEvent() callconv(.c) void {
    events.postEmptyEvent();
}

export fn h2co3LauncherIncrFps() callconv(.c) void {
    const p = state.ensureInit() orelse return;
    _ = @atomicRmw(c_int, &p.fps, .Add, 1, .monotonic);
}

export fn h2co3LauncherSetCursorMode(mode: c_int) callconv(.c) void {
    _ = state.ensureInit();
    if (!events.hasEventPipe()) return; // matches legacy guard
    callBridgeVoidInt("setCursorMode", mode);
}

export fn h2co3LauncherSetHitResultType(t: c_int) callconv(.c) void {
    _ = state.ensureInit();
    callBridgeVoidInt("setHitResultType", t);
}

export fn h2co3LauncherSetInjectorCallback(cb: common.abi.H2CO3LauncherInjectorfun) callconv(.c) void {
    _ = state.ensureInit();
    const bits: usize = if (cb) |f| @intFromPtr(f) else 0;
    injector_cb_bits.store(bits, .release);
}

export fn h2co3LauncherSetPrimaryClipString(s: [*c]const u8) callconv(.c) void {
    _ = state.ensureInit();
    if (s == null) return;

    var sc = attachToJvm() orelse return;
    defer sc.deinit();
    const env = sc.env;

    const jstr = jni.newJavaStringFromCString(env, @ptrCast(s));
    if (jstr == null) return;
    defer jni.deleteLocal(env, jstr);

    const obj = state.getBridgeLocalRef(env) orelse return;
    defer jni.deleteLocal(env, obj);

    const cls_local = jni.t(env).GetObjectClass.?(env, obj);
    if (cls_local == null) return;
    defer jni.deleteLocal(env, cls_local);

    const mid = jni.getMethod(env, cls_local, "setPrimaryClipString", "(Ljava/lang/String;)V") orelse return;
    const args = [_]c.jvalue{.{ .l = jstr }};
    jni.t(env).CallVoidMethodA.?(env, obj, mid, &args);
    jni.clearExc(env);
}

export fn h2co3LauncherGetPrimaryClipString() callconv(.c) [*c]const u8 {
    const p = state.ensureInit() orelse return null;

    const readCached = struct {
        fn get(h: *common.abi.H2CO3LauncherInternal) [*c]const u8 {
            _ = c.pthread_mutex_lock(&state.g_mutex);
            defer _ = c.pthread_mutex_unlock(&state.g_mutex);
            return h.clipboard_string;
        }
    }.get;

    if (p.android_jvm == null) return readCached(p);

    const sc_opt = attachToJvm();
    if (sc_opt == null) return readCached(p);
    var sc = sc_opt.?;
    defer sc.deinit();
    const env = sc.env;

    var result: [*c]const u8 = readCached(p);

    if (state.getBridgeLocalRef(env)) |obj| {
        defer jni.deleteLocal(env, obj);
        const cls_local = jni.t(env).GetObjectClass.?(env, obj);
        if (cls_local != null) {
            defer jni.deleteLocal(env, cls_local);
            if (jni.getMethod(env, cls_local, "getPrimaryClipString", "()Ljava/lang/String;")) |mid| {
                const dummy = [_]c.jvalue{.{ .i = 0 }};
                const res = jni.t(env).CallObjectMethodA.?(env, obj, mid, &dummy);
                jni.clearExc(env);
                if (res != null) {
                    const jstr: c.jstring = @ptrCast(res);
                    var ulen: usize = 0;
                    const new_cstr = jni.javaStringToUtf8Alloc(env, jstr, &ulen);
                    if (new_cstr != null) {
                        _ = c.pthread_mutex_lock(&state.g_mutex);
                        const old_c = p.clipboard_string;
                        p.clipboard_string = new_cstr;
                        result = new_cstr;
                        _ = c.pthread_mutex_unlock(&state.g_mutex);
                        if (old_c != null) c.free(old_c);
                    }
                }
            }
        }
    }

    if (result == null) return null;
    return result;
}

export fn h2co3LauncherWriteLog(msg: [*c]const u8) callconv(.c) void {
    logger.writeLog(msg);
}

export fn printVulkanInfo(handle: ?*anyopaque) callconv(.c) void {
    vulkan_info.printVulkanInfo(handle);
}
