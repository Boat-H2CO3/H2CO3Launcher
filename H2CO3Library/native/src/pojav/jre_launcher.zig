//! JLI JVM launcher (`Java_com_oracle_dalvik_VMLauncher_launchJVM`) with robust argv lifetime,
//! $JAVA_HOME/release version extraction, clean sigaction reset and SIGABRT pipe waiter.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const environ = @import("environ.zig");

const log = common.log;
const jni = common.jni;
const TAG: [*:0]const u8 = "pojavexec-JRE";

const JLI_LaunchFn = *const fn (
    c_int,
    [*c][*c]u8,
    c_int,
    [*c]const [*c]const u8,
    c_int,
    [*c]const [*c]const u8,
    [*:0]const u8,
    [*:0]const u8,
    [*:0]const u8,
    [*:0]const u8,
    c.jboolean,
    c.jboolean,
    c.jboolean,
    c.jint,
) callconv(.c) c.jint;

var full_version_buf: [64]u8 = std.mem.zeroes([64]u8);
var dot_version_buf: [64]u8 = std.mem.zeroes([64]u8);
var version_bufs_ready: bool = false;

fn copySentinelInto(dst: *[64]u8, src: []const u8, fallback: [*:0]const u8) [*:0]const u8 {
    if (src.len > 0 and src.len < dst.len) {
        @memcpy(dst[0..src.len], src);
        dst[src.len] = 0;
        return @ptrCast(dst);
    }
    const fb = std.mem.span(fallback);
    @memcpy(dst[0..fb.len], fb);
    dst[fb.len] = 0;
    return @ptrCast(dst);
}

fn computeVersions(full_dst: *[64]u8, dot_dst: *[64]u8) void {
    const full_fallback: [*:0]const u8 = "1.8.0-internal";
    const dot_fallback: [*:0]const u8 = "1.8";

    const jh_raw = c.getenv("JAVA_HOME") orelse {
        _ = copySentinelInto(full_dst, "", full_fallback);
        _ = copySentinelInto(dot_dst, "", dot_fallback);
        return;
    };
    const jh = std.mem.span(@as([*:0]const u8, @ptrCast(jh_raw)));
    if (jh.len == 0 or jh.len > 3800) {
        _ = copySentinelInto(full_dst, "", full_fallback);
        _ = copySentinelInto(dot_dst, "", dot_fallback);
        return;
    }

    var path_buf: [4096]u8 = undefined;
    const path = std.fmt.bufPrintSentinel(&path_buf, "{s}/release", .{jh}, 0) catch {
        _ = copySentinelInto(full_dst, "", full_fallback);
        _ = copySentinelInto(dot_dst, "", dot_fallback);
        return;
    };

    const fd = c.open(path.ptr, c.O_RDONLY);
    if (fd < 0) {
        _ = copySentinelInto(full_dst, "", full_fallback);
        _ = copySentinelInto(dot_dst, "", dot_fallback);
        return;
    }
    defer _ = c.close(fd);

    var file_buf: [8192]u8 = undefined;
    var total: usize = 0;
    while (total < file_buf.len) {
        const n = c.read(fd, file_buf[total..].ptr, file_buf.len - total);
        if (n <= 0) break;
        total += @intCast(n);
    }

    const content = file_buf[0..total];
    const key = "JAVA_VERSION=\"";
    const key_pos = std.mem.indexOf(u8, content, key) orelse {
        _ = copySentinelInto(full_dst, "", full_fallback);
        _ = copySentinelInto(dot_dst, "", dot_fallback);
        return;
    };
    const val_start = key_pos + key.len;
    const rest = content[val_start..];
    const end_rel = std.mem.indexOfScalar(u8, rest, '"') orelse {
        _ = copySentinelInto(full_dst, "", full_fallback);
        _ = copySentinelInto(dot_dst, "", dot_fallback);
        return;
    };
    const ver = rest[0..end_rel];
    if (ver.len == 0 or ver.len >= full_dst.len) {
        _ = copySentinelInto(full_dst, "", full_fallback);
        _ = copySentinelInto(dot_dst, "", dot_fallback);
        return;
    }

    const full_ptr = copySentinelInto(full_dst, ver, full_fallback);

    var dot_end = ver.len;
    if (std.mem.startsWith(u8, ver, "1.")) {
        // Legacy "1.8.0_..." -> dot version "1.8"
        if (std.mem.indexOfScalarPos(u8, ver, 2, '.')) |second_dot| {
            dot_end = second_dot;
        } else if (std.mem.indexOfAny(u8, ver, "-+_")) |sep| {
            dot_end = sep;
        }
    } else {
        // Modern "17.0.12+7" -> strip build/suffix separators
        if (std.mem.indexOfAny(u8, ver, "-+_")) |sep| {
            dot_end = sep;
        }
    }
    _ = copySentinelInto(dot_dst, ver[0..dot_end], dot_fallback);
    _ = full_ptr;
}

var version_full_ptr: [*:0]const u8 = "1.8.0-internal";
var version_dot_ptr: [*:0]const u8 = "1.8";

var version_once: c.pthread_once_t = 0;

fn computeVersionsOnce() callconv(.c) void {
    computeVersions(&full_version_buf, &dot_version_buf);
    // Buffers are NUL-terminated inside computeVersions; persist through JLI_Launch.
    version_full_ptr = @ptrCast(&full_version_buf);
    version_dot_ptr = @ptrCast(&dot_version_buf);
    version_bufs_ready = true;
}

fn ensureVersions() void {
    _ = c.pthread_once(&version_once, &computeVersionsOnce);
}

// ---------------------------------------------------------------------------
// SIGABRT pipe waiter (runs once; async-signal-safe handler)
// ---------------------------------------------------------------------------

var abort_once: c.pthread_once_t = 0;
var pipe_fds: [2]c_int = .{ -1, -1 };
var tracked_set: c.sigset_t = std.mem.zeroes(c.sigset_t);

fn abortHandler(sig: c_int) callconv(.c) void {
    const u: u32 = @bitCast(sig);
    const buf = [4]u8{
        @truncate(u),
        @truncate(u >> 8),
        @truncate(u >> 16),
        @truncate(u >> 24),
    };
    const wfd = pipe_fds[1];
    if (wfd >= 0) {
        var written: usize = 0;
        while (written < buf.len) {
            const n = c.write(wfd, buf[written..].ptr, buf.len - written);
            if (n > 0) {
                written += @intCast(n);
            } else if (n < 0 and c.__errno().* == c.EINTR) {
                continue;
            } else {
                break;
            }
        }
    }
    // Suspend the faulting thread without busy-waiting until the waiter exits the process.
    while (true) {
        _ = c.pause();
    }
}

fn abortWaiterThread(unused: ?*anyopaque) callconv(.c) ?*anyopaque {
    _ = unused;
    _ = c.pthread_sigmask(c.SIG_BLOCK, &tracked_set, null);

    var buf: [4]u8 = undefined;
    var got: usize = 0;
    while (got < buf.len) {
        const n = c.read(pipe_fds[0], buf[got..].ptr, buf.len - got);
        if (n > 0) {
            got += @intCast(n);
        } else if (n < 0 and c.__errno().* == c.EINTR) {
            continue;
        } else {
            // EOF (writer closed/crashed without handler running) or error: exit quietly.
            return null;
        }
    }

    const u32_val: u32 = @as(u32, buf[0]) |
        (@as(u32, buf[1]) << 8) |
        (@as(u32, buf[2]) << 16) |
        (@as(u32, buf[3]) << 24);
    const sig_val: c_int = @bitCast(u32_val);
    common.abi.nominal_exit(sig_val);
}

fn abortWaiterOnce() callconv(.c) void {
    _ = c.sigemptyset(&tracked_set);
    _ = c.sigaddset(&tracked_set, c.SIGABRT);

    if (c.pipe2(&pipe_fds, c.O_CLOEXEC) != 0) {
        pipe_fds[0] = -1;
        pipe_fds[1] = -1;
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "abort waiter pipe2 failed (errno={d})", .{c.__errno().*});
        return;
    }

    var tid: c.pthread_t = 0;
    const rc = c.pthread_create(&tid, null, &abortWaiterThread, null);
    if (rc != 0) {
        _ = c.close(pipe_fds[0]);
        _ = c.close(pipe_fds[1]);
        pipe_fds[0] = -1;
        pipe_fds[1] = -1;
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "abort waiter pthread_create failed ({d})", .{rc});
        return;
    }
    _ = c.pthread_detach(tid);

    var sa = std.mem.zeroes(c.struct_sigaction);
    sa.sa_flags = 0;
    _ = c.sigemptyset(&sa.sa_mask);
    sa.unnamed_0.sa_handler = &abortHandler;
    if (c.sigaction(c.SIGABRT, &sa, null) != 0) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "sigaction(SIGABRT) failed (errno={d})", .{c.__errno().*});
    }
}

fn sigIgnoreHandler() c.sighandler_t {
    // translate-c's c.SIG_IGN fails @ptrFromInt alignment on (sighandler_t)1; reinterpret via extern union.
    const U = extern union { addr: usize, handler: c.sighandler_t };
    var u: U = undefined;
    u.addr = 1;
    return u.handler;
}

fn resetSignalsForJvm() void {
    var clean_sa = std.mem.zeroes(c.struct_sigaction);
    clean_sa.sa_flags = 0;
    _ = c.sigemptyset(&clean_sa.sa_mask);

    var sigid: c_int = c.SIGHUP;
    while (sigid < c.NSIG) : (sigid += 1) {
        if (sigid == c.SIGKILL or sigid == c.SIGSTOP) continue;
        clean_sa.unnamed_0.sa_handler = if (sigid == c.SIGSEGV) sigIgnoreHandler() else c.SIG_DFL;
        _ = c.sigaction(sigid, &clean_sa, null);
    }

    _ = c.pthread_once(&abort_once, &abortWaiterOnce);
}

const ArgStorage = struct {
    argc: c_int,
    argv_raw: ?*anyopaque,
    rows_raw: ?*anyopaque,

    fn cleanup(self: *ArgStorage, env: [*c]c.JNIEnv) void {
        if (self.rows_raw) |rr| {
            const rows: [*]c.jstring = @ptrCast(@alignCast(rr));
            const argv: [*][*c]u8 = if (self.argv_raw) |ar| @ptrCast(@alignCast(ar)) else undefined;
            const n: usize = if (self.argc > 0) @intCast(self.argc) else 0;
            var i: usize = 0;
            while (i < n) : (i += 1) {
                if (rows[i]) |r| {
                    if (self.argv_raw != null and argv[i] != null) {
                        if (jni.t(env).ReleaseStringUTFChars) |rel| rel(env, r, argv[i]);
                        argv[i] = null;
                    }
                    jni.deleteLocal(env, r);
                    rows[i] = null;
                }
            }
            c.free(self.rows_raw);
            self.rows_raw = null;
        }
        if (self.argv_raw) |ar| {
            c.free(ar);
            self.argv_raw = null;
        }
    }
};

pub fn launchJVMImpl(env: [*c]c.JNIEnv, cls: c.jclass, args_array: c.jobjectArray) c.jint {
    _ = cls;

    if (env == null or args_array == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "launchJVM: null env or argsArray", .{});
        if (env != null) {
            if (jni.findClass(env, "java/lang/IllegalArgumentException")) |icls| {
                if (jni.t(env).ThrowNew) |tn| {
                    _ = tn(env, icls, "launchJVM arguments array must not be null");
                }
                jni.deleteLocal(env, icls);
            }
            // Leave the IllegalArgumentException pending so Java perceives the failure.
        }
        return -1;
    }

    const argc_jsize = if (jni.t(env).GetArrayLength) |f| f(env, args_array) else -1;
    if (jni.hasExc(env)) {
        jni.clearExc(env);
        return -1;
    }
    if (argc_jsize < 0) return -1;
    const argc: c_int = argc_jsize;

    ensureVersions();

    const ptr_slots: usize = @as(usize, @intCast(argc)) + 1;
    const argv_raw = c.calloc(ptr_slots, @sizeOf([*c]u8)) orelse return -1;
    const argv_slice_ptr: [*][*c]u8 = @ptrCast(@alignCast(argv_raw));
    argv_slice_ptr[@intCast(argc)] = null; // C ABI argv[argc] = NULL

    const rows_count: usize = if (argc > 0) @intCast(argc) else 1;
    const rows_raw = c.calloc(rows_count, @sizeOf(c.jstring)) orelse {
        c.free(argv_raw);
        return -1;
    };

    var storage = ArgStorage{ .argc = argc, .argv_raw = argv_raw, .rows_raw = rows_raw };
    const rows: [*]c.jstring = @ptrCast(@alignCast(rows_raw));

    var i: usize = 0;
    const total_args: usize = @intCast(argc);
    while (i < total_args) : (i += 1) {
        const jidx: c.jint = @intCast(i);
        const row_obj = if (jni.t(env).GetObjectArrayElement) |g| g(env, args_array, jidx) else null;
        if (jni.hasExc(env)) {
            storage.cleanup(env);
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "launchJVM: GetObjectArrayElement exception at {d}", .{jidx});
            return -1;
        }
        if (row_obj == null) {
            rows[i] = null;
            argv_slice_ptr[i] = @ptrCast(@constCast(""));
            continue;
        }
        const jstr: c.jstring = @ptrCast(row_obj);
        rows[i] = jstr;
        const chars: [*c]const u8 = if (jni.t(env).GetStringUTFChars) |g| g(env, jstr, null) else null;
        if (chars == null or jni.hasExc(env)) {
            storage.cleanup(env);
            log.logcat(log.ANDROID_LOG_ERROR, TAG, "launchJVM: GetStringUTFChars failed at {d}", .{jidx});
            return -1;
        }
        argv_slice_ptr[i] = @constCast(chars);
    }

    const libjli = c.dlopen("libjli.so", c.RTLD_LAZY | c.RTLD_GLOBAL);
    if (libjli == null) {
        storage.cleanup(env);
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "dlopen(libjli.so) failed: {s}", .{
            if (c.dlerror()) |e| std.mem.span(@as([*:0]const u8, @ptrCast(e))) else "unknown error",
        });
        return -1;
    }

    const sym = c.dlsym(libjli, "JLI_Launch") orelse {
        storage.cleanup(env);
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "dlsym(JLI_Launch) failed", .{});
        return -1;
    };
    const pJLI: JLI_LaunchFn = @ptrCast(@alignCast(sym));

    // Only touch signal handlers after libjli and JLI_Launch are resolved.
    resetSignalsForJvm();

    log.logcat(log.ANDROID_LOG_INFO, TAG, "Calling JLI_Launch (argc={d}, version={s})", .{ argc, version_full_ptr });
    const res = pJLI(
        argc,
        argv_slice_ptr,
        0,
        null,
        0,
        null,
        version_full_ptr,
        version_dot_ptr,
        "java",
        "openjdk",
        c.JNI_FALSE,
        c.JNI_TRUE,
        c.JNI_FALSE,
        0,
    );

    storage.cleanup(env);
    return res;
}
