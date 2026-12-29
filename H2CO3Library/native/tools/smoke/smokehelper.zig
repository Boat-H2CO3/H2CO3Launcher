//! Test-only JNI probe library for verifying H2CO3Launcher Zig native libraries
//! on a real Android runtime. Built by tools/run_smoke_test.py with `zig build`
//! and packaged ONLY into the temporary smoke-test APK (never into H2CO3 APK).
const std = @import("std");
const c = @import("c");
const common = @import("common");
const jni = common.jni;
const abi = common.abi;

const HEvent = abi.H2CO3LauncherEvent;

fn makeStr(env: [*c]c.JNIEnv, s: []const u8) c.jstring {
    return jni.utf8BytesToJavaString(env, s);
}

fn fmtJava(env: [*c]c.JNIEnv, comptime fmt: []const u8, args: anytype) c.jstring {
    var buf: [1024]u8 = undefined;
    const s = std.fmt.bufPrint(&buf, fmt, args) catch return makeStr(env, "FAIL:message formatting overflow");
    return makeStr(env, s);
}

fn dlerr() []const u8 {
    const e = c.dlerror();
    if (e == null) return "(null)";
    return std.mem.span(@as([*:0]const u8, @ptrCast(e)));
}

fn cstrSlice(p: [*c]const u8) []const u8 {
    if (p == null) return "(null)";
    return std.mem.span(@as([*:0]const u8, @ptrCast(p)));
}

fn symFn(comptime T: type, handle: ?*anyopaque, name: [*:0]const u8) ?T {
    if (handle == null) return null;
    const p = c.dlsym(handle, name);
    if (p == null) return null;
    return @ptrCast(@alignCast(p.?));
}

export fn Java_org_h2co3_smoketest_NativeProbe_checkLauncherState(
    env: [*c]c.JNIEnv,
    cls: c.jclass,
    mask: c.jint,
) callconv(.c) c.jstring {
    _ = cls;
    const h = c.dlopen("libh2co3_launcher.so", c.RTLD_NOW);
    if (h == null) {
        return fmtJava(env, "FAIL:dlopen launcher: {s}", .{dlerr()});
    }
    defer _ = c.dlclose(h);

    const pp_sym = c.dlsym(h, "h2co3Launcher");
    if (pp_sym == null) return makeStr(env, "FAIL:dlsym h2co3Launcher missing");
    const pp: *?*abi.H2CO3LauncherInternal = @ptrCast(@alignCast(pp_sym.?));
    const p = pp.* orelse return makeStr(env, "FAIL:h2co3Launcher is NULL");
    if (p.android_jvm == null) {
        return makeStr(env, "FAIL:android_jvm is NULL (JNI_OnLoad did not set it)");
    }
    if (p.class_H2CO3LauncherBridge == null) {
        return makeStr(env, "FAIL:class_H2CO3LauncherBridge is NULL");
    }
    if ((mask & 1) != 0 and p.logFile == null) {
        return makeStr(env, "FAIL:logFile still NULL after redirectStdio");
    }
    if ((mask & 2) != 0 and !(p.has_event_pipe != 0 and p.event_pipe_fd[0] >= 0 and p.event_pipe_fd[1] >= 0 and p.epoll_fd >= 0)) {
        return makeStr(env, "FAIL:event pipe not initialized properly");
    }
    if ((mask & 4) != 0 and p.object_H2CO3LauncherBridge == null) {
        return makeStr(env, "FAIL:object_H2CO3LauncherBridge still NULL");
    }
    return makeStr(env, "PASS");
}

export fn Java_org_h2co3_smoketest_NativeProbe_pollOneEvent(
    env: [*c]c.JNIEnv,
    cls: c.jclass,
    timeout_ms: c.jint,
) callconv(.c) c.jstring {
    _ = cls;
    const h = c.dlopen("libh2co3_launcher.so", c.RTLD_NOW);
    if (h == null) return makeStr(env, "FAIL:launcher not loaded");
    defer _ = c.dlclose(h);

    const WaitFn = *const fn (c_int) callconv(.c) c_int;
    const PollFn = *const fn ([*c]HEvent) callconv(.c) c_int;
    const wait_fn = symFn(WaitFn, h, "h2co3LauncherWaitForEvent");
    const poll_fn = symFn(PollFn, h, "h2co3LauncherPollEvent");
    if (wait_fn == null or poll_fn == null) {
        return makeStr(env, "FAIL:wait/poll C exports missing");
    }

    const w = wait_fn.?(timeout_ms);
    var ev = std.mem.zeroes(HEvent);
    const r = poll_fn.?(&ev);
    return fmtJava(
        env,
        "ret={d};wait={d};type={d};state={d};button={d};message={d};x={d};y={d};keycode={d};keychar={d};width={d};height={d}",
        .{ r, w, ev.type, ev.state, ev.button, ev.message, ev.x, ev.y, ev.keycode, ev.keychar, ev.width, ev.height },
    );
}

export fn Java_org_h2co3_smoketest_NativeProbe_checkGlfw(
    env: [*c]c.JNIEnv,
    cls: c.jclass,
) callconv(.c) c.jstring {
    _ = cls;
    const h = c.dlopen("libglfw.so", c.RTLD_NOW);
    if (h == null) {
        return fmtJava(env, "FAIL:dlopen glfw: {s}", .{dlerr()});
    }
    defer _ = c.dlclose(h);

    const GetPlatformFn = *const fn () callconv(.c) c_int;
    const GetVersionFn = *const fn ([*c]c_int, [*c]c_int, [*c]c_int) callconv(.c) void;
    const GetStrFn = *const fn () callconv(.c) [*c]const u8;
    const GetTimeFn = *const fn () callconv(.c) f64;

    const get_platform = symFn(GetPlatformFn, h, "glfwGetPlatform");
    const get_version = symFn(GetVersionFn, h, "glfwGetVersion");
    const get_version_string = symFn(GetStrFn, h, "glfwGetVersionString");
    const get_time = symFn(GetTimeFn, h, "glfwGetTime");

    if (get_platform == null or get_version == null or get_version_string == null or get_time == null) {
        return makeStr(env, "FAIL:basic glfw C functions missing from dlsym");
    }
    const extra_syms = [_][*:0]const u8{
        "glfwGetEGLConfig", "glfwGetEGLContext", "glfwGetEGLDisplay", "glfwGetEGLSurface",
        "glfwInit",           "glfwTerminate",      "glfwCreateWindow",   "glfwSetKeyCallback",
    };
    for (extra_syms) |sym| {
        if (c.dlsym(h, sym) == null) {
            return fmtJava(env, "FAIL:glfw symbol missing: {s}", .{std.mem.span(sym)});
        }
    }
    const plat = get_platform.?();
    var maj: c_int = 0;
    var min: c_int = 0;
    var rev: c_int = 0;
    get_version.?(&maj, &min, &rev);
    const vs = get_version_string.?();
    const t1 = get_time.?();
    const t2 = get_time.?();
    if (plat != 0x60004) {
        return fmtJava(env, "FAIL:glfwGetPlatform expected 0x60004 got 0x{x}", .{@as(u32, @bitCast(plat))});
    }
    if (maj != 3 or vs == null or t1 < 0.0 or t2 < t1) {
        return fmtJava(env, "FAIL:glfw version/time unexpected: {d}.{d}.{d} t1={d} t2={d}", .{ maj, min, rev, t1, t2 });
    }
    return fmtJava(env, "PASS;platform=0x{x};version={d}.{d}.{d};str={s}", .{ @as(u32, @bitCast(plat)), maj, min, rev, cstrSlice(vs) });
}

export fn Java_org_h2co3_smoketest_NativeProbe_checkDriverHelper(
    env: [*c]c.JNIEnv,
    cls: c.jclass,
    do_egl_check: c.jint,
) callconv(.c) c.jstring {
    _ = cls;
    const h = c.dlopen("libdriver_helper.so", c.RTLD_NOW);
    if (h == null) {
        return fmtJava(env, "FAIL:dlopen driver_helper: {s}", .{dlerr()});
    }
    defer _ = c.dlclose(h);

    const syms = [_][*:0]const u8{
        "checkAdrenoGraphics", "loadTurnipVulkan", "linker_ns_load",
        "linker_ns_dlopen",    "linker_ns_dlopen_unique", "patch_elf_soname",
    };
    for (syms) |sym| {
        if (c.dlsym(h, sym) == null) {
            return fmtJava(env, "FAIL:driver_helper symbol missing: {s}", .{std.mem.span(sym)});
        }
    }
    var adreno: c_int = -1;
    if (do_egl_check != 0) {
        const AdrenoFn = *const fn () callconv(.c) bool;
        const check_adreno = symFn(AdrenoFn, h, "checkAdrenoGraphics") orelse {
            return makeStr(env, "FAIL:checkAdrenoGraphics missing");
        };
        adreno = if (check_adreno()) 1 else 0;
    }
    return fmtJava(env, "PASS;adreno={d}", .{adreno});
}

fn patchSonameImpl(
    src_c: [*c]const u8,
    dst_c: [*c]const u8,
    patch_id: c.jint,
    needle_c: [*c]const u8,
    needle_len: usize,
    out: []u8,
) []const u8 {
    const PatchFn = *const fn (c_int, c_int, u16) callconv(.c) bool;
    const h = c.dlopen("libdriver_helper.so", c.RTLD_NOW);
    defer {
        if (h != null) _ = c.dlclose(h);
    }
    const patch = symFn(PatchFn, h, "patch_elf_soname") orelse {
        return std.fmt.bufPrint(out, "FAIL:patch_elf_soname not found", .{}) catch "FAIL:patch_elf_soname not found";
    };

    const rfd = c.open(src_c, c.O_RDONLY);
    if (rfd < 0) {
        return std.fmt.bufPrint(out, "FAIL:cannot open src {s}", .{cstrSlice(src_c)}) catch "FAIL:cannot open src";
    }
    defer _ = c.close(rfd);

    const pfd = c.open(dst_c, c.O_CREAT | c.O_RDWR | c.O_TRUNC, @as(c.mode_t, 0o600));
    if (pfd < 0) {
        return std.fmt.bufPrint(out, "FAIL:cannot open dst {s}", .{cstrSlice(dst_c)}) catch "FAIL:cannot open dst";
    }
    defer {
        _ = c.close(pfd);
        _ = c.unlink(dst_c);
    }

    const id: u16 = @truncate(@as(u32, @bitCast(patch_id)));
    if (!patch(pfd, rfd, id)) {
        return std.fmt.bufPrint(out, "FAIL:patch_elf_soname returned false", .{}) catch "FAIL:patch returned false";
    }
    _ = c.close(pfd);

    const vfd = c.open(dst_c, c.O_RDONLY);
    if (vfd < 0) {
        return std.fmt.bufPrint(out, "FAIL:cannot reopen patched output", .{}) catch "FAIL:cannot reopen patched output";
    }
    defer _ = c.close(vfd);

    const cap: usize = 16 * 1024 * 1024;
    const raw = c.malloc(cap) orelse {
        return std.fmt.bufPrint(out, "FAIL:oom reading patched output", .{}) catch "FAIL:oom reading patched output";
    };
    defer c.free(raw);
    const buf: [*]u8 = @ptrCast(@alignCast(raw));
    var total: usize = 0;
    while (total < cap) {
        const got = c.read(vfd, buf + total, cap - total);
        if (got <= 0) break;
        total += @intCast(got);
    }

    const needle = if (needle_c == null) "" else needle_c[0..needle_len];
    const found = total >= needle.len and std.mem.indexOf(u8, buf[0..total], needle) != null;
    if (found) return std.fmt.bufPrint(out, "PASS", .{}) catch "PASS";
    return std.fmt.bufPrint(out, "FAIL:needle '{s}' not found in patched ELF (read {d} bytes)", .{ needle, total }) catch "FAIL:needle not found";
}

export fn Java_org_h2co3_smoketest_NativeProbe_patchSoname(
    env: [*c]c.JNIEnv,
    cls: c.jclass,
    src_path: c.jstring,
    dst_path: c.jstring,
    patch_id: c.jint,
    needle: c.jstring,
) callconv(.c) c.jstring {
    _ = cls;
    var src_len: usize = 0;
    var dst_len: usize = 0;
    var needle_len: usize = 0;
    const src_c = jni.javaStringToUtf8Alloc(env, src_path, &src_len);
    defer {
        if (src_c != null) c.free(src_c);
    }
    const dst_c = jni.javaStringToUtf8Alloc(env, dst_path, &dst_len);
    defer {
        if (dst_c != null) c.free(dst_c);
    }
    const needle_c = jni.javaStringToUtf8Alloc(env, needle, &needle_len);
    defer {
        if (needle_c != null) c.free(needle_c);
    }

    if (src_c == null or dst_c == null or needle_c == null) {
        return makeStr(env, "FAIL:could not convert path/needle jstring");
    }
    var result_buf: [512]u8 = undefined;
    const result = patchSonameImpl(src_c, dst_c, patch_id, needle_c, needle_len, &result_buf);
    return makeStr(env, result);
}

export fn Java_org_h2co3_smoketest_NativeProbe_writeStdoutProbe(
    env: [*c]c.JNIEnv,
    cls: c.jclass,
) callconv(.c) void {
    _ = env;
    _ = cls;
    const msg = "ZIG_STDIO_PIPE_PROBE_123";
    _ = c.write(c.STDOUT_FILENO, msg.ptr, msg.len);
}

export fn Java_org_h2co3_smoketest_NativeProbe_checkXawt(
    env: [*c]c.JNIEnv,
    cls: c.jclass,
) callconv(.c) c.jstring {
    _ = cls;
    const hh = c.dlopen("libawt_headless.so", c.RTLD_NOW);
    if (hh == null) {
        return fmtJava(env, "FAIL:dlopen awt_headless: {s}", .{dlerr()});
    }
    defer _ = c.dlclose(hh);
    const hx = c.dlopen("libawt_xawt.so", c.RTLD_NOW);
    if (hx == null) {
        return fmtJava(env, "FAIL:dlopen awt_xawt: {s}", .{dlerr()});
    }
    defer _ = c.dlclose(hx);

    const GetGtkVerFn = *const fn ([*c]c.JNIEnv, c.jclass) callconv(.c) c.jint;
    const CheckGtkFn = *const fn ([*c]c.JNIEnv, c.jclass, c.jint) callconv(.c) c.jboolean;
    const InitIdsFn = *const fn ([*c]c.JNIEnv, c.jclass) callconv(.c) void;

    const get_ver = symFn(GetGtkVerFn, hx, "Java_sun_awt_UNIXToolkit_get_1gtk_1version");
    const check_gtk = symFn(CheckGtkFn, hx, "Java_sun_awt_UNIXToolkit_check_1gtk");
    const init_ids = symFn(InitIdsFn, hx, "Java_java_awt_Component_initIDs");
    if (get_ver == null or check_gtk == null or init_ids == null) {
        return makeStr(env, "FAIL:awt_xawt JNI symbols missing via dlsym");
    }
    const v = get_ver.?(env, null);
    const has_gtk = check_gtk.?(env, null, 2);
    init_ids.?(env, null);
    if (v != 1 or has_gtk != c.JNI_FALSE) {
        return fmtJava(env, "FAIL:awt_xawt unexpected return: get_gtk_version={d} check_gtk={d}", .{ v, has_gtk });
    }
    return makeStr(env, "PASS");
}
