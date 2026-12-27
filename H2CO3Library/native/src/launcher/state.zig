//! Shared global state, mutex lifecycle, private .init_array ctor and JNI_OnLoad setup.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const jni = common.jni;

pub export var h2co3Launcher: ?*common.abi.H2CO3LauncherInternal = null;

var init_once: c.pthread_once_t = 0;
pub var g_mutex: c.pthread_mutex_t = undefined; // initialized in initOnceImpl
var log_state_mutex: c.pthread_mutex_t = undefined;

pub fn logMutex() *c.pthread_mutex_t {
    return &log_state_mutex;
}

fn envInitCtor() callconv(.c) void {
    _ = ensureInit();
}

// Private (non-exported) function-pointer entry placed in .init_array.
const env_init_entry: *const fn () callconv(.c) void linksection(".init_array") = &envInitCtor;
var ctor_entry_keep: usize = 0;

pub fn touchCtor() void {
    // Atomic store of the .init_array slot address creates a real LLVM reference so the
    // entry survives optimization + --gc-sections in ReleaseFast, without entering .dynsym.
    _ = @atomicRmw(usize, &ctor_entry_keep, .Xchg, @intFromPtr(&env_init_entry), .monotonic);
}

fn parseHexAddr(s_raw: [*:0]const u8) usize {
    const full: []const u8 = std.mem.span(s_raw);
    var s = std.mem.trim(u8, full, " \t\r\n");
    if (s.len >= 2 and s[0] == '0' and (s[1] == 'x' or s[1] == 'X')) s = s[2..];
    if (s.len == 0) return 0;
    return std.fmt.parseInt(usize, s, 16) catch 0;
}

fn initOnceImpl() callconv(.c) void {
    _ = c.pthread_mutex_init(&g_mutex, null);
    _ = c.pthread_mutex_init(&log_state_mutex, null);

    var created_fresh = false;
    var addr: usize = 0;
    const env_s = c.getenv("H2CO3LAUNCH_ENVIRON");
    if (env_s != null) {
        addr = parseHexAddr(env_s);
    }

    if (addr != 0) {
        // Honor existing cross-DSO environment pointer without zeroing its fields.
        h2co3Launcher = @ptrFromInt(addr);
    } else {
        const raw = c.calloc(1, @sizeOf(common.abi.H2CO3LauncherInternal));
        if (raw == null) return;
        const p: *common.abi.H2CO3LauncherInternal = @ptrCast(@alignCast(raw.?));
        h2co3Launcher = p;
        addr = @intFromPtr(p);
        created_fresh = true;

        var hex_buf: [32]u8 = undefined;
        const hex_slice = std.fmt.bufPrintSentinel(&hex_buf, "{x}", .{addr}, 0) catch {
            // Extremely unlikely; 32 bytes fits 16 hex chars + NUL.
            return;
        };
        _ = c.setenv("H2CO3LAUNCH_ENVIRON", hex_slice.ptr, 1);
    }

    const p = h2co3Launcher orelse return;
    // Ensure event-pipe sentinel fd defaults and queue fields are sane.
    if (created_fresh or p.has_event_pipe == 0) {
        p.event_pipe_fd = .{ -1, -1 };
        p.epoll_fd = -1;
        p.has_event_pipe = 0;
        p.event_queue = .{ .count = 0, .capacity = 0, .head = null, .tail = null };
    }
    p.fps = 0;

    // Initialized exactly once in the process thanks to pthread_once.
    _ = c.pthread_mutex_init(&p.event_queue_mutex, null);
}

pub fn ensureInit() ?*common.abi.H2CO3LauncherInternal {
    touchCtor();
    _ = c.pthread_once(&init_once, &initOnceImpl);
    return h2co3Launcher;
}

/// Returns a new local ref to object_H2CO3LauncherBridge (or null), safe to use outside locks.
pub fn getBridgeLocalRef(env: [*c]c.JNIEnv) c.jobject {
    if (env == null) return null;
    const p = ensureInit() orelse return null;
    _ = c.pthread_mutex_lock(&g_mutex);
    defer _ = c.pthread_mutex_unlock(&g_mutex);
    const gref = p.object_H2CO3LauncherBridge;
    if (gref == null) return null;
    return jni.t(env).NewLocalRef.?(env, gref);
}

/// Acquires a global-ref'd jclass for the bridge (for GetMethodID lookups outside locks).
/// The global class ref is never freed once installed, so returning it unlocked is safe.
pub fn getBridgeClassGlobal(env: [*c]c.JNIEnv) c.jclass {
    const p = ensureInit() orelse return null;
    _ = c.pthread_mutex_lock(&g_mutex);
    const existing = p.class_H2CO3LauncherBridge;
    _ = c.pthread_mutex_unlock(&g_mutex);
    if (existing != null) return existing;

    // Try creating it on demand.
    if (env == null) return null;
    const local = jni.findClass(env, "org/koishi/launcher/h2co3launcher/bridge/H2CO3LauncherBridge");
    if (local == null) return null;
    defer jni.deleteLocal(env, local);
    const gref = jni.t(env).NewGlobalRef.?(env, local);
    if (gref == null) return null;

    _ = c.pthread_mutex_lock(&g_mutex);
    if (p.class_H2CO3LauncherBridge == null) {
        p.class_H2CO3LauncherBridge = gref;
        _ = c.pthread_mutex_unlock(&g_mutex);
        return gref;
    }
    const winner = p.class_H2CO3LauncherBridge;
    _ = c.pthread_mutex_unlock(&g_mutex);
    jni.t(env).DeleteGlobalRef.?(env, gref);
    return winner;
}
