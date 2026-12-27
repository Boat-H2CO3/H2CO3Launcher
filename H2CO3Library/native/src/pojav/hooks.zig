//! Hooks and platform helpers: Vulkan loader caching, big-core affinity, forkAndExec interception,
//! LWJGL DynamicLinkLoader.ndlopen hook and EMUI dl_iterate_phdr mitigation.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const environ = @import("environ.zig");

const log = common.log;
const jni = common.jni;
const TAG: [*:0]const u8 = "pojavexec-hooks";

extern fn sched_getaffinity(pid: c_int, cpusetsize: usize, mask: [*]u8) callconv(.c) c_int;
extern fn sched_setaffinity(pid: c_int, cpusetsize: usize, mask: [*]const u8) callconv(.c) c_int;

// ---------------------------------------------------------------------------
// Vulkan dynamic loader
// ---------------------------------------------------------------------------

var vk_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);
var cached_vulkan_handle: ?*anyopaque = null;

fn setVulkanPtr(p: ?*anyopaque) void {
    cached_vulkan_handle = p;
    const addr: usize = if (p) |pp| @intFromPtr(pp) else 0;
    var buf: [40]u8 = undefined;
    const hex = std.fmt.bufPrintSentinel(&buf, "{x}", .{addr}, 0) catch return;
    _ = c.setenv("VULKAN_PTR", hex.ptr, 1);
}

fn loadVulkanLocked() void {
    if (c.getenv("VULKAN_DRIVER_SYSTEM") == null and c.android_get_device_api_level() >= 28) {
        if (common.abi.loadTurnipVulkan()) |turnip| {
            log.logcat(log.ANDROID_LOG_INFO, TAG, "Loaded Turnip Vulkan loader via driver_helper", .{});
            setVulkanPtr(turnip);
            return;
        }
    }

    const vp = c.dlopen("libvulkan.so", c.RTLD_LAZY | c.RTLD_LOCAL);
    if (vp == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "dlopen(libvulkan.so) failed", .{});
        return;
    }
    setVulkanPtr(vp);
    common.abi.printVulkanInfo(vp);
}

pub fn loadVulkanImpl() void {
    _ = c.pthread_mutex_lock(&vk_mutex);
    defer _ = c.pthread_mutex_unlock(&vk_mutex);
    loadVulkanLocked();
}

fn ptrToLong(p: ?*anyopaque) c.jlong {
    if (p) |pp| return @as(c.jlong, @bitCast(@as(u64, @intFromPtr(pp))));
    return 0;
}

pub fn maybeLoadVulkanImpl() ?*anyopaque {
    _ = c.pthread_mutex_lock(&vk_mutex);
    defer _ = c.pthread_mutex_unlock(&vk_mutex);

    if (cached_vulkan_handle == null and c.getenv("VULKAN_PTR") == null) {
        loadVulkanLocked();
    }
    if (cached_vulkan_handle) |h| return h;

    const s = c.getenv("VULKAN_PTR") orelse return null;
    if (s[0] == 0) return null;
    const val = c.strtoull(s, null, 16);
    if (val == 0) return null;
    const h: ?*anyopaque = @ptrFromInt(@as(usize, @truncate(val)));
    return h;
}

// ---------------------------------------------------------------------------
// Big-core affinity
// ---------------------------------------------------------------------------

const CPUSET_BYTES: usize = 128; // 1024 CPUs
var bigcore_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);
var bigcore_scanned: bool = false;
var cached_big_core: c_int = -1;
threadlocal var tls_bigcore_applied: bool = false;

fn cpuIsAllowed(allowed: *const [CPUSET_BYTES]u8, cpu: usize) bool {
    if (cpu >= CPUSET_BYTES * 8) return false;
    const byte_idx = cpu / 8;
    const shift: u3 = @intCast(cpu % 8);
    return ((allowed[byte_idx] >> shift) & 1) != 0;
}

fn findBigCoreLocked() c_int {
    if (bigcore_scanned) return cached_big_core;
    bigcore_scanned = true;
    cached_big_core = -1;

    var allowed = std.mem.zeroes([CPUSET_BYTES]u8);
    if (sched_getaffinity(0, CPUSET_BYTES, &allowed) != 0) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "bigcore: sched_getaffinity failed (errno={d})", .{c.__errno().*});
        return -1;
    }

    const ncpus = c.sysconf(c._SC_NPROCESSORS_CONF);
    var max_cpu: usize = 1024;
    if (ncpus > 0) max_cpu = @min(CPUSET_BYTES * 8, @as(usize, @intCast(ncpus)));

    var best_freq: c_ulong = 0;
    var best_cpu: ?usize = null;

    var cpu: usize = 0;
    while (cpu < max_cpu) : (cpu += 1) {
        var path_buf: [160]u8 = undefined;
        const path = std.fmt.bufPrintSentinel(&path_buf, "/sys/devices/system/cpu/cpu{d}/cpufreq/cpuinfo_max_freq", .{cpu}, 0) catch continue;
        const fd = c.open(path.ptr, c.O_RDONLY);
        if (fd < 0) continue; // skip missing nodes instead of aborting the whole scan

        var freq_buf = std.mem.zeroes([256]u8);
        const n = c.read(fd, &freq_buf, freq_buf.len - 1);
        _ = c.close(fd);
        if (n <= 0) continue;
        const un: usize = @intCast(n);
        if (un >= freq_buf.len) continue;
        freq_buf[un] = 0;

        if (!cpuIsAllowed(&allowed, cpu)) continue;
        const freq = c.strtoul(@ptrCast(&freq_buf), null, 10);
        if (freq > 0 and (best_cpu == null or freq >= best_freq)) {
            best_freq = freq;
            best_cpu = cpu;
        }
    }

    if (best_cpu) |bc| {
        cached_big_core = @intCast(bc);
    }
    return cached_big_core;
}

pub fn bigcoreSetAffinity() void {
    if (tls_bigcore_applied) return;
    _ = c.pthread_mutex_lock(&bigcore_mutex);
    const core = findBigCoreLocked();
    _ = c.pthread_mutex_unlock(&bigcore_mutex);

    if (core < 0) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "bigcore: no allowed big core with valid frequency found", .{});
        return;
    }
    var set = std.mem.zeroes([CPUSET_BYTES]u8);
    const cu: usize = @intCast(core);
    const shift: u3 = @intCast(cu % 8);
    set[cu / 8] |= (@as(u8, 1) << shift);

    if (sched_setaffinity(0, CPUSET_BYTES, &set) != 0) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "bigcore: sched_setaffinity(cpu {d}) failed (errno={d})", .{ core, c.__errno().* });
        return;
    }
    tls_bigcore_applied = true;
}

// ---------------------------------------------------------------------------
// Process forkAndExec hook
// ---------------------------------------------------------------------------

const ForkAndExecFn = *const fn (
    [*c]c.JNIEnv,
    c.jobject,
    c.jint,
    c.jbyteArray,
    c.jbyteArray,
    c.jbyteArray,
    c.jint,
    c.jbyteArray,
    c.jint,
    c.jbyteArray,
    c.jintArray,
    c.jboolean,
) callconv(.c) c.jint;

var orig_fork_and_exec: ?ForkAndExecFn = null;

const ByteCopy = struct {
    ptr: [*]u8,
    len: usize,
};

fn readByteArrayAlloc(env: [*c]c.JNIEnv, arr: c.jbyteArray) ?ByteCopy {
    if (env == null or arr == null) return null;
    const jlen = jni.arrayLength(env, arr);
    if (jlen <= 0) return null;
    const len: usize = @intCast(jlen);
    const raw = c.malloc(len + 1) orelse return null;
    if (jni.t(env).GetByteArrayRegion) |gr| {
        gr(env, arr, 0, jlen, @ptrCast(raw));
    } else {
        c.free(raw);
        return null;
    }
    if (jni.hasExc(env)) {
        jni.clearExc(env);
        c.free(raw);
        return null;
    }
    const p: [*]u8 = @ptrCast(raw);
    p[len] = 0;
    return .{ .ptr = p, .len = len };
}

fn openUrlOnDalvik(url: []const u8) void {
    const p = environ.pojav_environ orelse return;
    if (p.dalvikJavaVMPtr == null or p.bridgeClazz == null or p.method_accessAndroidClipboard == null) return;

    var scope = jni.AttachScope.init(p.dalvikJavaVMPtr);
    defer scope.deinit();
    if (!scope.ok or scope.env == null) return;
    const denv = scope.env;

    const url_jstr = jni.utf8BytesToJavaString(denv, url);
    defer jni.deleteLocal(denv, url_jstr);
    if (url_jstr == null) return;

    var args = [_]c.jvalue{
        .{ .i = 2002 }, // CLIPBOARD_OPEN -> H2CO3LauncherBridge.openLink(copy)
        .{ .l = url_jstr },
    };
    if (jni.t(denv).CallStaticObjectMethodA) |call| {
        const ret = call(denv, p.bridgeClazz, p.method_accessAndroidClipboard, &args);
        jni.deleteLocal(denv, ret);
    }
    jni.clearExc(denv);
}

fn basenameOf(prog: []const u8) []const u8 {
    var base = prog;
    if (std.mem.indexOfScalar(u8, base, 0)) |z| base = base[0..z];
    var i: usize = base.len;
    while (i > 0) : (i -= 1) {
        if (base[i - 1] == '/' or base[i - 1] == '\\') {
            return base[i..];
        }
    }
    return base;
}

const EnvBlockOverride = struct {
    arr: c.jbyteArray,
    envc: c.jint,
};

fn buildFfmpegEnvBlock(env: [*c]c.JNIEnv, envBlock: c.jbyteArray, envc: c.jint, ff_dir: []const u8) ?EnvBlockOverride {
    const ac_opt = readByteArrayAlloc(env, envBlock);
    defer if (ac_opt) |ac| c.free(ac.ptr);

    const src: []const u8 = if (ac_opt) |ac| ac.ptr[0..ac.len] else &[_]u8{};
    const max_entries: usize = if (envc > 0) @min(@as(usize, @intCast(envc)), 4096) else 4096;

    // Pass 1: measure kept entries and locate existing PATH / LD_LIBRARY_PATH values.
    var old_path: []const u8 = "";
    var old_ld: []const u8 = "";
    var kept_bytes: usize = 0;
    var out_count: usize = 2; // + LD_LIBRARY_PATH and PATH

    var pos: usize = 0;
    var seen: usize = 0;
    while (pos < src.len and seen < max_entries) : (seen += 1) {
        var end = pos;
        while (end < src.len and src[end] != 0) : (end += 1) {}
        const entry = src[pos..end];
        pos = if (end >= src.len) src.len else end + 1;
        if (entry.len == 0) continue;

        if (std.mem.startsWith(u8, entry, "PATH=")) {
            if (old_path.len == 0) old_path = entry[5..];
        } else if (std.mem.startsWith(u8, entry, "LD_LIBRARY_PATH=")) {
            if (old_ld.len == 0) old_ld = entry[16..];
        } else {
            kept_bytes += entry.len + 1;
            out_count += 1;
        }
    }

    const ld_prefix = "LD_LIBRARY_PATH=";
    const p_prefix = "PATH=";
    const ld_val_extra: usize = if (old_ld.len > 0) 1 + old_ld.len else 0;
    const p_val_extra: usize = if (old_path.len > 0) 1 + old_path.len else 0;
    const total_bytes = kept_bytes + (ld_prefix.len + ff_dir.len + ld_val_extra + 1) + (p_prefix.len + ff_dir.len + p_val_extra + 1);
    if (total_bytes == 0 or total_bytes > 1024 * 1024 or total_bytes > std.math.maxInt(c.jsize)) return null;

    // Pass 2: fill buffer while `ac_opt` is still owned by this frame.
    const raw = c.malloc(total_bytes) orelse return null;
    defer c.free(raw);
    const dst: [*]u8 = @ptrCast(raw);
    var w: usize = 0;

    pos = 0;
    seen = 0;
    while (pos < src.len and seen < max_entries) : (seen += 1) {
        var end = pos;
        while (end < src.len and src[end] != 0) : (end += 1) {}
        const entry = src[pos..end];
        pos = if (end >= src.len) src.len else end + 1;
        if (entry.len == 0) continue;
        const is_path = std.mem.startsWith(u8, entry, "PATH=");
        const is_ld = std.mem.startsWith(u8, entry, "LD_LIBRARY_PATH=");
        if (is_path or is_ld) continue;
        @memcpy(dst[w..][0..entry.len], entry);
        w += entry.len;
        dst[w] = 0;
        w += 1;
    }

    @memcpy(dst[w..][0..ld_prefix.len], ld_prefix);
    w += ld_prefix.len;
    @memcpy(dst[w..][0..ff_dir.len], ff_dir);
    w += ff_dir.len;
    if (old_ld.len > 0) {
        dst[w] = ':';
        w += 1;
        @memcpy(dst[w..][0..old_ld.len], old_ld);
        w += old_ld.len;
    }
    dst[w] = 0;
    w += 1;

    @memcpy(dst[w..][0..p_prefix.len], p_prefix);
    w += p_prefix.len;
    @memcpy(dst[w..][0..ff_dir.len], ff_dir);
    w += ff_dir.len;
    if (old_path.len > 0) {
        dst[w] = ':';
        w += 1;
        @memcpy(dst[w..][0..old_path.len], old_path);
        w += old_path.len;
    }
    dst[w] = 0;
    w += 1;
    std.debug.assert(w == total_bytes);

    const jlen: c.jsize = @intCast(w);
    const new_arr: c.jbyteArray = jni.t(env).NewByteArray.?(env, jlen) orelse {
        jni.clearExc(env);
        return null;
    };
    jni.t(env).SetByteArrayRegion.?(env, new_arr, 0, jlen, @ptrCast(dst));
    if (jni.hasExc(env)) {
        jni.clearExc(env);
        jni.deleteLocal(env, new_arr);
        return null;
    }
    return .{ .arr = new_arr, .envc = @intCast(out_count) };
}

fn hookedForkAndExec(
    env: [*c]c.JNIEnv,
    process: c.jobject,
    mode: c.jint,
    helperpath: c.jbyteArray,
    prog: c.jbyteArray,
    argBlock: c.jbyteArray,
    argc: c.jint,
    envBlock: c.jbyteArray,
    envc: c.jint,
    dir: c.jbyteArray,
    std_fds: c.jintArray,
    redirectErrorStream: c.jboolean,
) callconv(.c) c.jint {
    const orig = orig_fork_and_exec orelse return -1;
    if (env == null) return -1;

    if (readByteArrayAlloc(env, prog)) |pc| {
        defer c.free(pc.ptr);
        const base = basenameOf(pc.ptr[0..pc.len]);

        if (std.mem.eql(u8, base, "xdg-open")) {
            if (readByteArrayAlloc(env, argBlock)) |ac| {
                defer c.free(ac.ptr);
                var limit: usize = 64;
                if (argc > 0) limit = @min(limit, @as(usize, @intCast(argc)));

                var segs: [64][]const u8 = undefined;
                var nseg: usize = 0;
                var pos: usize = 0;
                while (pos <= ac.len and nseg < limit and nseg < segs.len) {
                    var end = pos;
                    while (end < ac.len and ac.ptr[end] != 0) : (end += 1) {}
                    segs[nseg] = ac.ptr[pos..end];
                    nseg += 1;
                    if (end >= ac.len) break;
                    pos = end + 1;
                }

                var url: ?[]const u8 = null;
                if (nseg > 1 and segs[1].len > 0) {
                    url = segs[1];
                } else {
                    for (segs[0..nseg]) |s| {
                        if (s.len == 0) continue;
                        if (std.mem.eql(u8, s, "xdg-open")) continue;
                        if (std.mem.endsWith(u8, s, "/xdg-open")) continue;
                        url = s;
                        break;
                    }
                }
                if (url) |u| {
                    openUrlOnDalvik(u);
                    return 0;
                }
            }
        } else if (std.mem.eql(u8, base, "ffmpeg")) {
            if (c.getenv("POJAV_FFMPEG_PATH")) |ff_env| {
                const ff_path = std.mem.span(@as([*:0]const u8, @ptrCast(ff_env)));
                if (ff_path.len > 0 and ff_path.len < 4096) {
                    // Directory containing the ffmpeg binary/libs, used to extend PATH & LD_LIBRARY_PATH.
                    var ff_dir: []const u8 = ".";
                    if (std.mem.lastIndexOfScalar(u8, ff_path, '/')) |slash| {
                        if (slash > 0) ff_dir = ff_path[0..slash];
                    }

                    const total: c.jsize = @intCast(ff_path.len + 1); // include trailing NUL for C exec
                    const new_prog: c.jbyteArray = jni.t(env).NewByteArray.?(env, total);
                    if (new_prog != null) {
                        jni.t(env).SetByteArrayRegion.?(env, new_prog, 0, @intCast(ff_path.len), @ptrCast(ff_path.ptr));

                        var use_env_block = envBlock;
                        var use_envc = envc;
                        var env_override: ?EnvBlockOverride = null;
                        if (buildFfmpegEnvBlock(env, envBlock, envc, ff_dir)) |ov| {
                            env_override = ov;
                            use_env_block = ov.arr;
                            use_envc = ov.envc;
                        }
                        defer if (env_override) |ov| jni.deleteLocal(env, ov.arr);

                        const res = orig(env, process, mode, helperpath, new_prog, argBlock, argc, use_env_block, use_envc, dir, std_fds, redirectErrorStream);
                        jni.deleteLocal(env, new_prog);
                        return res;
                    }
                    jni.clearExc(env);
                }
            }
        }
    }

    return orig(env, process, mode, helperpath, prog, argBlock, argc, envBlock, envc, dir, std_fds, redirectErrorStream);
}

pub fn installHookExec(env: [*c]c.JNIEnv) void {
    if (env == null) return;
    var cls_name: [*:0]const u8 = "java/lang/ProcessImpl";
    var sym = c.dlsym(null, "Java_java_lang_UNIXProcess_forkAndExec");
    if (sym != null) {
        cls_name = "java/lang/UNIXProcess";
    } else {
        sym = c.dlsym(null, "Java_java_lang_ProcessImpl_forkAndExec");
    }
    if (sym == null) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "forkAndExec symbol not found; skipping hook", .{});
        return;
    }
    orig_fork_and_exec = @ptrCast(@alignCast(sym));

    const cls = jni.findClass(env, cls_name) orelse {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "Process class not found; skipping forkAndExec registration", .{});
        return;
    };
    defer jni.deleteLocal(env, cls);

    var methods = [_]c.JNINativeMethod{.{
        .name = "forkAndExec",
        .signature = "(I[B[B[BI[BI[B[IZ)I",
        .fnPtr = @ptrCast(@constCast(&hookedForkAndExec)),
    }};
    if (jni.registerNatives(env, cls, &methods)) {
        log.logcat(log.ANDROID_LOG_INFO, TAG, "Registered hooked forkAndExec", .{});
    }
}

// ---------------------------------------------------------------------------
// LWJGL DynamicLinkLoader.ndlopen hook
// ---------------------------------------------------------------------------

fn ndlopenHook(env: [*c]c.JNIEnv, cls: c.jclass, filename_ptr: c.jlong, jmode: c.jint) callconv(.c) c.jlong {
    _ = env;
    _ = cls;
    const mode: c_int = jmode;

    if (filename_ptr == 0) {
        return ptrToLong(c.dlopen(null, mode));
    }

    const faddr: usize = @truncate(@as(u64, @bitCast(filename_ptr)));
    const filename: [*:0]const u8 = @ptrFromInt(faddr);
    const fname_slice = std.mem.span(filename);

    if (std.mem.startsWith(u8, fname_slice, "libvulkan.so")) {
        if (maybeLoadVulkanImpl()) |vp| return ptrToLong(vp);
    }

    if (c.getenv("RENDERER_HANDLE")) |rh| {
        if (std.mem.indexOf(u8, fname_slice, "plugin") != null) {
            const val = c.strtoull(rh, null, 0);
            return @bitCast(val);
        }
    }

    return ptrToLong(c.dlopen(filename, mode));
}

pub fn installLwjglDlopenHook(env: [*c]c.JNIEnv) void {
    if (env == null) return;
    const cls = jni.findClass(env, "org/lwjgl/system/linux/DynamicLinkLoader") orelse {
        log.logcat(log.ANDROID_LOG_INFO, TAG, "DynamicLinkLoader class not found; skipping ndlopen hook", .{});
        return;
    };
    defer jni.deleteLocal(env, cls);

    var methods = [_]c.JNINativeMethod{.{
        .name = "ndlopen",
        .signature = "(JI)J",
        .fnPtr = @ptrCast(@constCast(&ndlopenHook)),
    }};
    if (!jni.registerNatives(env, cls, &methods)) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "Failed to register ndlopen hook", .{});
    }
}

// ---------------------------------------------------------------------------
// EMUI iterator hang mitigation
// ---------------------------------------------------------------------------

fn getLibraryPathFix(env: [*c]c.JNIEnv, cls: c.jclass, pLibAddress: c.jlong, sOutAddress: c.jlong, bufSize: c.jint) callconv(.c) c.jint {
    _ = env;
    _ = cls;
    _ = pLibAddress;
    _ = sOutAddress;
    _ = bufSize;
    return 0;
}

pub fn installEmuiMitigation(env: [*c]c.JNIEnv) void {
    if (c.getenv("POJAV_EMUI_ITERATOR_MITIGATE") == null) return;
    if (env == null) return;

    const cls = jni.findClass(env, "org/lwjgl/system/SharedLibraryUtil") orelse {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "EMUIIteratorFix: SharedLibraryUtil not found", .{});
        return;
    };
    defer jni.deleteLocal(env, cls);

    var methods = [_]c.JNINativeMethod{.{
        .name = "getLibraryPath",
        .signature = "(JJI)I",
        .fnPtr = @ptrCast(@constCast(&getLibraryPathFix)),
    }};
    if (!jni.registerNatives(env, cls, &methods)) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "EMUIIteratorFix: failed to register mitigation", .{});
    }
}
