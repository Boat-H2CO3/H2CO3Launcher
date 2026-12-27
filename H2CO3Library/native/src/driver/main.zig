//! libdriver_helper.so — Turnip Vulkan loader, linker namespace helper, Adreno probe.
//! Exports exactly the 6 symbols in expected_exports.json.
const std = @import("std");
const builtin = @import("builtin");
const c = @import("c");
const common = @import("common");
const nsbypass = @import("nsbypass.zig");
const adreno = @import("adreno.zig");

const PassHandlesFn = *const fn (?*anyopaque, ?*anyopaque, ?*anyopaque) callconv(.c) void;

var turnip_once: c.pthread_once_t = 0;
var turnip_mutex: c.pthread_mutex_t = undefined;
var cached_vulkan_handle: ?*anyopaque = null;

// Kept loaded for the lifetime of the process on success (libvulkan depends on them).
var keep_linkerhook: ?*anyopaque = null;
var keep_turnip_driver: ?*anyopaque = null;
var keep_dl_android: ?*anyopaque = null;

fn initTurnipMutex() callconv(.c) void {
    _ = c.pthread_mutex_init(&turnip_mutex, null);
}

export fn linker_ns_load(lib_search_path: [*c]const u8) callconv(.c) bool {
    if (builtin.target.cpu.arch != .aarch64) return false;
    return nsbypass.nsLoad(lib_search_path);
}

export fn linker_ns_dlopen(name: [*c]const u8, flag: c_int) callconv(.c) ?*anyopaque {
    if (builtin.target.cpu.arch != .aarch64) return null;
    return nsbypass.nsDlopen(name, flag);
}

export fn linker_ns_dlopen_unique(tmpdir: [*c]const u8, name: [*c]const u8, flags: c_int) callconv(.c) ?*anyopaque {
    if (builtin.target.cpu.arch != .aarch64) return null;
    return nsbypass.nsDlopenUnique(tmpdir, name, flags);
}

export fn patch_elf_soname(patchfd: c_int, realfd: c_int, patchid: u16) callconv(.c) bool {
    return nsbypass.patchElfSoname(patchfd, realfd, patchid);
}

export fn checkAdrenoGraphics() callconv(.c) bool {
    return adreno.checkAdreno();
}

export fn loadTurnipVulkan() callconv(.c) ?*anyopaque {
    if (builtin.target.cpu.arch != .aarch64) {
        return null;
    }

    _ = c.pthread_once(&turnip_once, &initTurnipMutex);
    _ = c.pthread_mutex_lock(&turnip_mutex);
    defer _ = c.pthread_mutex_unlock(&turnip_mutex);

    if (cached_vulkan_handle != null) return cached_vulkan_handle;

    if (!adreno.checkAdreno()) {
        common.log.logcat(common.log.ANDROID_LOG_INFO, "driver_helper", "loadTurnipVulkan: not an Adreno GPU, skipping Turnip", .{});
        return null;
    }

    const native_dir = c.getenv("DRIVER_PATH");
    if (native_dir == null or native_dir[0] == 0) {
        common.log.logcat(common.log.ANDROID_LOG_WARN, "driver_helper", "loadTurnipVulkan: DRIVER_PATH unset", .{});
        return null;
    }

    var cache_dir: [*c]const u8 = c.getenv("TMPDIR");
    if (cache_dir == null or cache_dir[0] == 0) cache_dir = "/data/local/tmp";

    if (!nsbypass.nsLoad(native_dir)) {
        common.log.logcat(common.log.ANDROID_LOG_ERROR, "driver_helper", "loadTurnipVulkan: linker_ns_load failed", .{});
        return null;
    }

    // RTLD_GLOBAL | RTLD_NOW per spec so linkerhook enters namespace global symbol group.
    const linkerhook = nsbypass.nsDlopen("liblinkerhook.so", c.RTLD_GLOBAL | c.RTLD_NOW);
    if (linkerhook == null) {
        common.log.logcat(common.log.ANDROID_LOG_ERROR, "driver_helper", "loadTurnipVulkan: failed to load liblinkerhook.so: {s}", .{errStr()});
        return null;
    }

    const turnip_driver = nsbypass.nsDlopen("libvulkan_freedreno.so", c.RTLD_LOCAL | c.RTLD_NOW);
    if (turnip_driver == null) {
        common.log.logcat(common.log.ANDROID_LOG_ERROR, "driver_helper", "loadTurnipVulkan: failed to load libvulkan_freedreno.so: {s}", .{errStr()});
        _ = c.dlclose(linkerhook);
        return null;
    }

    const dl_android = nsbypass.nsDlopen("libdl_android.so", c.RTLD_LOCAL | c.RTLD_LAZY);
    if (dl_android == null) {
        _ = c.dlclose(turnip_driver);
        _ = c.dlclose(linkerhook);
        return null;
    }

    _ = c.dlerror();
    var get_ns_sym = c.dlsym(dl_android, "android_get_exported_namespace");
    if (get_ns_sym == null) {
        _ = c.dlerror();
        get_ns_sym = c.dlsym(dl_android, "__loader_android_get_exported_namespace");
    }
    _ = c.dlerror();
    const pass_sym = c.dlsym(linkerhook, "linker_hook_set_handles");

    if (pass_sym == null or get_ns_sym == null) {
        _ = c.dlclose(dl_android);
        _ = c.dlclose(turnip_driver);
        _ = c.dlclose(linkerhook);
        return null;
    }

    const pass_handles: PassHandlesFn = @ptrCast(@alignCast(pass_sym.?));
    // Pass the REAL bionic android_dlopen_ext address (driver exports no symbol of that name).
    pass_handles(turnip_driver, @ptrCast(@constCast(&c.android_dlopen_ext)), get_ns_sym);

    const libvulkan = nsbypass.nsDlopenUnique(cache_dir, "libvulkan.so", c.RTLD_LOCAL | c.RTLD_NOW);
    if (libvulkan == null) {
        common.log.logcat(common.log.ANDROID_LOG_ERROR, "driver_helper", "loadTurnipVulkan: unique libvulkan.so load failed: {s}", .{errStr()});
        // Best-effort cleanup of failed chain (linkerhook handle reset is not possible without
        // extra exports, but dlclose avoids leaking mappings).
        _ = c.dlclose(dl_android);
        _ = c.dlclose(turnip_driver);
        _ = c.dlclose(linkerhook);
        return null;
    }

    keep_linkerhook = linkerhook;
    keep_turnip_driver = turnip_driver;
    keep_dl_android = dl_android;
    _ = keep_linkerhook;
    _ = keep_turnip_driver;
    _ = keep_dl_android;
    cached_vulkan_handle = libvulkan;
    common.log.logcat(common.log.ANDROID_LOG_INFO, "driver_helper", "loadTurnipVulkan: loaded Turnip libvulkan successfully", .{});
    return libvulkan;
}

fn errStr() []const u8 {
    const e = c.dlerror();
    if (e == null) return "(no dlerror)";
    return std.mem.span(@as([*:0]const u8, @ptrCast(e)));
}
