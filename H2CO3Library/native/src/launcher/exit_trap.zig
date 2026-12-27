//! Exit trap via ByteHook on exit() (fallback atexit), nominal_exit, and setupExitTrap JNI.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const state = @import("state.zig");

const jni = common.jni;
const logcat = common.log.logcat;

// ByteHook C ABI bindings (linked from libbytehook.so via DT_NEEDED).
extern fn bytehook_init(mode: c_int, debug: bool) c_int;
extern fn bytehook_hook_all(callee_path_name: [*c]const u8, sym_name: [*:0]const u8, new_func: ?*anyopaque, hooked: ?*anyopaque, hooked_arg: ?*anyopaque) ?*anyopaque;
extern fn bytehook_get_prev_func(func: ?*anyopaque) ?*anyopaque;
extern fn bytehook_get_mode() c_int;
extern fn bytehook_pop_stack(return_address: ?*anyopaque) void;

const BYTEHOOK_STATUS_CODE_OK: c_int = 0;
const BYTEHOOK_MODE_AUTOMATIC: c_int = 0;

const ExitFn = *const fn (c_int) callconv(.c) void;

var exit_trap_bridge: c.jobject = null; // global ref
var exit_trap_method: c.jmethodID = null;
var exit_trap_jvm: [*c]c.JavaVM = null;
var exit_hook_installed: bool = false;
var exit_tripped: std.atomic.Value(bool) = .init(false);

fn customExit(code: c_int) callconv(.c) void {
    logcat(if (code == 0) common.log.ANDROID_LOG_INFO else common.log.ANDROID_LOG_ERROR, "H2CO3Launcher", "JVM exit with code {d}.", .{code});

    if (exit_tripped.load(.acquire)) {
        const prev_raw = bytehook_get_prev_func(@ptrCast(@constCast(&customExit)));
        if (prev_raw != null) {
            const prev_fn: ExitFn = @ptrCast(@alignCast(prev_raw.?));
            prev_fn(code); // real exit() is _Noreturn; returns only if non-standard
        } else {
            c._exit(code);
        }
        // Matches BYTEHOOK_POP_STACK(): must be evaluated inside customExit itself.
        if (bytehook_get_mode() == BYTEHOOK_MODE_AUTOMATIC) {
            bytehook_pop_stack(@ptrFromInt(@returnAddress()));
        }
        return;
    }

    exit_tripped.store(true, .release);
    nominalExitImpl(code);
}

fn customAtexit() callconv(.c) void {
    if (exit_tripped.load(.acquire)) return;
    exit_tripped.store(true, .release);
    nominalExitImpl(0);
}

export fn nominal_exit(code: c_int) callconv(.c) noreturn {
    nominalExitImpl(code);
}

fn nominalExitImpl(code: c_int) noreturn {
    _ = state.ensureInit();

    _ = c.pthread_mutex_lock(&state.g_mutex);
    const saved_vm = exit_trap_jvm;
    const bridge = exit_trap_bridge;
    const method = exit_trap_method;
    _ = c.pthread_mutex_unlock(&state.g_mutex);

    var vm = saved_vm;
    if (vm == null and state.h2co3Launcher != null) {
        vm = state.h2co3Launcher.?.android_jvm;
    }

    if (vm != null) {
        var sc = jni.AttachScope.init(vm);
        // No defer in noreturn helper: deinit explicitly before fallback below.
        if (sc.ok and sc.env != null) {
            const env = sc.env;
            if (code != 0 and bridge != null and method != null) {
                const args = [_]c.jvalue{.{ .i = code }};
                jni.t(env).CallVoidMethodA.?(env, bridge, method, &args);
                jni.clearExc(env);
            }

            // System.exit(code) -> triggers shutdown hooks and real exit (caught by hook).
            const sys_cls = jni.findClass(env, "java/lang/System");
            if (sys_cls != null) {
                const exit_mid = jni.getStaticMethod(env, sys_cls, "exit", "(I)V");
                if (exit_mid != null) {
                    const sargs = [_]c.jvalue{.{ .i = code }};
                    jni.t(env).CallStaticVoidMethodA.?(env, sys_cls, exit_mid, &sargs);
                    jni.clearExc(env);
                }
                jni.deleteLocal(env, sys_cls);
            }
        }
        sc.deinit();
    }

    // Fallback when System.exit returned or JNI attach failed: signal group and block in pause()
    // (never burn CPU in an unbounded busy loop).
    _ = c.killpg(c.getpgrp(), c.SIGTERM);
    while (true) {
        _ = c.pause();
    }
}

pub fn setupExitTrap(env: [*c]c.JNIEnv, bridge: c.jobject) void {
    _ = state.ensureInit();

    const target = bridge;
    const new_gref: c.jobject = if (target != null) jni.t(env).NewGlobalRef.?(env, target) else null;

    var vm: [*c]c.JavaVM = null;
    _ = jni.t(env).GetJavaVM.?(env, &vm);

    // Get method ID from bridge's actual class (works for subclasses and smoke bridge too).
    var method: c.jmethodID = null;
    if (target != null) {
        const cls_local = jni.t(env).GetObjectClass.?(env, target);
        if (cls_local != null) {
            method = jni.getMethod(env, cls_local, "onExit", "(I)V");
            jni.deleteLocal(env, cls_local);
        }
    }

    _ = c.pthread_mutex_lock(&state.g_mutex);
    const old_bridge = exit_trap_bridge;
    if (new_gref != null) exit_trap_bridge = new_gref;
    if (method != null) exit_trap_method = method;
    exit_trap_jvm = vm;
    const already = exit_hook_installed;
    _ = c.pthread_mutex_unlock(&state.g_mutex);

    if (old_bridge != null and old_bridge != new_gref) {
        jni.t(env).DeleteGlobalRef.?(env, old_bridge);
    }

    if (already) return;

    _ = c.pthread_mutex_lock(&state.g_mutex);
    if (exit_hook_installed) {
        _ = c.pthread_mutex_unlock(&state.g_mutex);
        return;
    }
    exit_hook_installed = true;
    _ = c.pthread_mutex_unlock(&state.g_mutex);

    if (bytehook_init(BYTEHOOK_MODE_AUTOMATIC, false) == BYTEHOOK_STATUS_CODE_OK) {
        _ = bytehook_hook_all(null, "exit", @ptrCast(@constCast(&customExit)), null, null);
    } else {
        _ = c.atexit(&customAtexit);
    }
}
