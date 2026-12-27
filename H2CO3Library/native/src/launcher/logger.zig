//! Safe stdio redirection, logger thread with line framing + raw file tee, and writeLog.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const state = @import("state.zig");

const jni = common.jni;
const logcat = common.log.logcat;

var log_file_fd: c_int = -1; // owned file fd (O_APPEND|O_CLOEXEC), written via write()
var log_file_fp: ?*c.FILE = null; // valid FILE* stored in h.logFile for ABI compatibility
var log_pipe_read_fd: c_int = -1; // owned pipe read fd (CLOEXEC)
var log_method_id: c.jmethodID = null;
var log_vm: [*c]c.JavaVM = null;
var logger_claimed: bool = false; // guards first-time setup from concurrent redirectStdio
var logger_thread_running: bool = false;
var stdio_pipe_active: bool = false;

fn writeAllFd(fd: c_int, bytes: []const u8) void {
    if (fd < 0 or bytes.len == 0) return;
    var off: usize = 0;
    while (off < bytes.len) {
        const n = c.write(fd, bytes.ptr + off, bytes.len - off);
        if (n < 0) {
            if (c.__errno().* == c.EINTR) continue;
            return;
        }
        if (n == 0) return;
        off += @intCast(n);
    }
}

fn emitLine(env: [*c]c.JNIEnv, raw_line: []const u8) void {
    if (env == null) return;
    var line = raw_line;
    while (line.len > 0 and (line[line.len - 1] == '\r' or line[line.len - 1] == 0)) {
        line = line[0 .. line.len - 1];
    }
    if (line.len == 0) return;

    const jstr = jni.utf8BytesToJavaString(env, line) orelse return;
    defer jni.deleteLocal(env, jstr);

    const mid = blk: {
        _ = c.pthread_mutex_lock(state.logMutex());
        const m = log_method_id;
        _ = c.pthread_mutex_unlock(state.logMutex());
        break :blk m;
    } orelse return;

    const obj = state.getBridgeLocalRef(env);
    defer jni.deleteLocal(env, obj);
    if (obj != null) {
        const args = [_]c.jvalue{.{ .l = jstr }};
        jni.t(env).CallVoidMethodA.?(env, obj, mid, &args);
        jni.clearExc(env);
    }
}

fn loggerThreadMain(arg: ?*anyopaque) callconv(.c) ?*anyopaque {
    _ = arg;
    _ = c.pthread_mutex_lock(state.logMutex());
    const vm = log_vm;
    const read_fd = log_pipe_read_fd;
    _ = c.pthread_mutex_unlock(state.logMutex());

    if (vm == null or read_fd < 0) {
        return null;
    }

    var sc = jni.AttachScope.init(vm);
    defer sc.deinit(); // detaches ONLY if this thread attached (should_detach)
    if (!sc.ok) return null;

    var line_buf: [8192]u8 = undefined;
    var line_len: usize = 0;

    while (true) {
        var chunk: [8192]u8 = undefined;
        const n = c.read(read_fd, &chunk, chunk.len);
        if (n < 0) {
            if (c.__errno().* == c.EINTR) continue;
            break; // fatal read error: exit cleanly without touching stdout/fd 1
        }
        if (n == 0) break; // EOF: exit cleanly (never busy-spin on EOF)

        const bytes = chunk[0..@intCast(n)];

        // 1) Tee raw bytes directly into the log file fd (if opened).
        _ = c.pthread_mutex_lock(state.logMutex());
        const ffd = log_file_fd;
        if (ffd >= 0) writeAllFd(ffd, bytes);
        _ = c.pthread_mutex_unlock(state.logMutex());

        // 2) Frame lines and forward complete lines (plus trailing fragment) to Java.
        for (bytes) |b| {
            if (b == '\n') {
                emitLine(sc.env, line_buf[0..line_len]);
                line_len = 0;
            } else {
                if (line_len >= line_buf.len) {
                    emitLine(sc.env, line_buf[0..line_len]);
                    line_len = 0;
                }
                line_buf[line_len] = b;
                line_len += 1;
            }
        }
        // Flush trailing partial line at end of read batch so no-newline writes are delivered.
        if (line_len > 0) {
            emitLine(sc.env, line_buf[0..line_len]);
            line_len = 0;
        }
    }

    return null;
}

pub fn redirectStdio(env: [*c]c.JNIEnv, path: c.jstring) c.jint {
    _ = state.ensureInit();

    _ = c.setvbuf(c.stdout, null, c._IOLBF, 0);
    _ = c.setvbuf(c.stderr, null, c._IONBF, 0);

    // Open the target log file (append + CLOEXEC). Failure does NOT block redirection.
    var new_fd: c_int = -1;
    var new_fp: ?*c.FILE = null;
    if (path != null) {
        var plen: usize = 0;
        const path_c = jni.javaStringToUtf8Alloc(env, path, &plen);
        if (path_c != null) {
            defer c.free(path_c);
            if (plen > 0) {
                const fd = c.open64(path_c, c.O_CREAT | c.O_WRONLY | c.O_APPEND | c.O_CLOEXEC, @as(c.mode_t, 0o644));
                if (fd >= 0) {
                    const fp = c.fdopen(fd, "ab");
                    if (fp != null) {
                        new_fd = fd;
                        new_fp = fp;
                    } else {
                        _ = c.close(fd);
                    }
                }
            }
        }
    }

    _ = c.pthread_mutex_lock(state.logMutex());
    if (logger_thread_running) {
        // Idempotent repeat call: only update log file target, keep pipe/thread running.
        const old_fp = log_file_fp;
        const old_fd = log_file_fd;
        if (new_fp != null) {
            log_file_fd = new_fd;
            log_file_fp = new_fp;
        }
        const cur_fp = log_file_fp;
        if (old_fp != null and old_fd != log_file_fd) {
            _ = c.fclose(old_fp);
        }
        _ = c.pthread_mutex_unlock(state.logMutex());

        // Store a valid non-NULL FILE* in h.logFile.
        if (state.h2co3Launcher) |p| {
            _ = c.pthread_mutex_lock(&state.g_mutex);
            if (cur_fp) |f| p.logFile = @ptrCast(f);
            if (p.logFile == null) p.logFile = @ptrCast(c.stdout);
            _ = c.pthread_mutex_unlock(&state.g_mutex);
        }
        return 0;
    }

    if (logger_claimed) {
        _ = c.pthread_mutex_unlock(state.logMutex());
        if (new_fp != null) _ = c.fclose(new_fp) else if (new_fd >= 0) _ = c.close(new_fd);
        return 0; // another thread is currently setting up stdio redirection
    }
    logger_claimed = true;
    _ = c.pthread_mutex_unlock(state.logMutex());

    // First-time setup (outside log_mutex while calling JNI/Java).
    const failCleanup = struct {
        fn run(nfp: ?*c.FILE, nfd: c_int, a: c_int, b: c_int) void {
            if (nfp) |f| _ = c.fclose(f) else if (nfd >= 0) _ = c.close(nfd);
            if (a >= 0) _ = c.close(a);
            if (b >= 0) _ = c.close(b);
            _ = c.pthread_mutex_lock(state.logMutex());
            logger_claimed = false;
            _ = c.pthread_mutex_unlock(state.logMutex());
        }
    }.run;

    var pipe_fds: [2]c_int = .{ -1, -1 };
    if (c.pipe2(&pipe_fds, c.O_CLOEXEC) != 0) {
        if (c.pipe(&pipe_fds) != 0) {
            failCleanup(new_fp, new_fd, -1, -1);
            logcat(common.log.ANDROID_LOG_ERROR, "H2CO3Launcher", "redirectStdio: pipe failed", .{});
            return 1;
        }
        _ = c.fcntl(pipe_fds[0], c.F_SETFD, c.FD_CLOEXEC);
        _ = c.fcntl(pipe_fds[1], c.F_SETFD, c.FD_CLOEXEC);
    }

    // Resolve receiveLog method BEFORE dup2 so failures don't lose error output.
    const cls = jni.findClass(env, "org/koishi/launcher/h2co3launcher/bridge/H2CO3LauncherBridge");
    if (cls == null) {
        failCleanup(new_fp, new_fd, pipe_fds[0], pipe_fds[1]);
        return 4;
    }
    const mid = jni.getMethod(env, cls, "receiveLog", "(Ljava/lang/String;)V");
    jni.deleteLocal(env, cls);
    if (mid == null) {
        failCleanup(new_fp, new_fd, pipe_fds[0], pipe_fds[1]);
        return 4;
    }

    // Execute dup2 for stdout and stderr SEPARATELY, then check both results.
    const d_out = c.dup2(pipe_fds[1], c.STDOUT_FILENO);
    const d_err = c.dup2(pipe_fds[1], c.STDERR_FILENO);
    if (d_out != c.STDOUT_FILENO or d_err != c.STDERR_FILENO) {
        failCleanup(new_fp, new_fd, pipe_fds[0], pipe_fds[1]);
        return 2;
    }
    // Close extra original write-end fd; stdout(1) and stderr(2) keep the pipe open (no CLOEXEC).
    _ = c.close(pipe_fds[1]);
    _ = c.fcntl(pipe_fds[0], c.F_SETFD, c.FD_CLOEXEC);

    var vm: [*c]c.JavaVM = null;
    _ = jni.t(env).GetJavaVM.?(env, &vm);

    _ = c.pthread_mutex_lock(state.logMutex());
    log_file_fd = new_fd;
    log_file_fp = new_fp;
    log_pipe_read_fd = pipe_fds[0];
    log_method_id = mid;
    log_vm = vm;
    stdio_pipe_active = true;
    _ = c.pthread_mutex_unlock(state.logMutex());

    // Set h.logFile to a valid non-NULL FILE* under g_mutex.
    if (state.h2co3Launcher) |p| {
        _ = c.pthread_mutex_lock(&state.g_mutex);
        if (new_fp) |f| {
            p.logFile = @ptrCast(f);
        } else {
            p.logFile = @ptrCast(c.stdout);
        }
        _ = c.pthread_mutex_unlock(&state.g_mutex);
    }

    var tid: c.pthread_t = 0;
    const rc = c.pthread_create(&tid, null, &loggerThreadMain, null);
    if (rc != 0) {
        // Leave pipe open so writers on fd 1/2 never block; mark running false.
        _ = c.pthread_mutex_lock(state.logMutex());
        logger_claimed = false;
        _ = c.pthread_mutex_unlock(state.logMutex());
        return 5;
    }
    _ = c.pthread_detach(tid);

    _ = c.pthread_mutex_lock(state.logMutex());
    logger_thread_running = true;
    _ = c.pthread_mutex_unlock(state.logMutex());

    // Never call h2co3LauncherWriteLog from the logger thread itself.
    writeLogMessage("redirectStdio: logger pipe ready");
    return 0;
}

fn writeLogMessage(msg: []const u8) void {
    var stack_buf: [2048]u8 = undefined;
    const copy_n = @min(msg.len, stack_buf.len - 1);
    const line = stack_buf[0 .. copy_n + 1];
    @memcpy(line[0..copy_n], msg[0..copy_n]);
    line[copy_n] = '\n';

    _ = c.pthread_mutex_lock(state.logMutex());
    const piped = stdio_pipe_active;
    const ffd = log_file_fd;
    _ = c.pthread_mutex_unlock(state.logMutex());

    if (piped) {
        // Single write syscall to stdout (pipe write end) -> logger thread + file tee.
        // Never called from logger thread, so no feedback loop.
        writeAllFd(c.STDOUT_FILENO, line);
    } else if (ffd >= 0) {
        _ = c.pthread_mutex_lock(state.logMutex());
        writeAllFd(log_file_fd, line);
        _ = c.pthread_mutex_unlock(state.logMutex());
    } else {
        var tmp: [2049]u8 = undefined;
        const n = @min(line.len, tmp.len - 1);
        @memcpy(tmp[0..n], line[0..n]);
        tmp[n] = 0;
        _ = c.__android_log_print(common.log.ANDROID_LOG_INFO, "H2CO3Launcher", "%s", &tmp);
    }
}

pub fn writeLog(msg: [*c]const u8) void {
    _ = state.ensureInit();
    if (msg == null) return;
    const s = std.mem.span(@as([*:0]const u8, @ptrCast(msg)));
    writeLogMessage(s);
}

pub fn logf(comptime fmt: []const u8, args: anytype) void {
    var buf: [1536]u8 = undefined;
    const s = std.fmt.bufPrint(&buf, fmt, args) catch return;
    writeLogMessage(s);
}
