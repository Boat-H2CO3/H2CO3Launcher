//! liblinkerhook.so — Vulkan loader / namespace dlopen redirection hooks.
//!
//! Invariants:
//! - Exports exactly the 8 symbols in expected_exports.json.
//! - Links only libc/libm/libdl: never call __android_log_print or libh2co3_launcher here.
//! - Never call c.android_dlopen_ext from inside this library (it is our own exported
//!   symbol, so doing so would infinitely recurse). Use the saved real dlopen_ext pointer
//!   passed via set_handles or plain c.dlopen() fallback.
const std = @import("std");
const c = @import("c");

const DlopenExtImplFn = *const fn ([*c]const u8, c_int, [*c]const c.android_dlextinfo, ?*const anyopaque) callconv(.c) ?*anyopaque;
const GetNamespaceFn = *const fn ([*c]const u8) callconv(.c) ?*anyopaque;

// Function pointers and handle pointers stored as atomic usize for lock-free,
// race-free cross-thread reads/writes without data races.
var ready_handle_atomic: std.atomic.Value(usize) = .init(0);
var dlopen_ext_impl_atomic: std.atomic.Value(usize) = .init(0);
var get_ns_impl_atomic: std.atomic.Value(usize) = .init(0);

const supported_namespaces = [_][:0]const u8{ "sphal", "vendor", "default" };

fn setHandles(handle: ?*anyopaque, dlopen_ext_fn: ?*anyopaque, get_namespace: ?*anyopaque) void {
    // Store function pointers before publishing the ready handle with release ordering.
    dlopen_ext_impl_atomic.store(@intFromPtr(dlopen_ext_fn), .release);
    get_ns_impl_atomic.store(@intFromPtr(get_namespace), .release);
    ready_handle_atomic.store(@intFromPtr(handle), .release);
}

fn containsVulkanDot(filename: [*c]const u8) bool {
    if (filename == null) return false;
    const s = std.mem.span(@as([*:0]const u8, @ptrCast(filename)));
    return std.mem.indexOf(u8, s, "vulkan.") != null;
}

fn callRealDlopenExt(filename: [*c]const u8, flags: c_int, extinfo: [*c]const c.android_dlextinfo) ?*anyopaque {
    const impl_addr = dlopen_ext_impl_atomic.load(.acquire);
    if (impl_addr != 0) {
        const impl: DlopenExtImplFn = @ptrFromInt(impl_addr);
        // Use an address inside liblinkerhook.so (which lives in the driver namespace)
        // as caller_addr so bionic resolves the caller namespace to the driver namespace,
        // matching the original hook design.
        const caller_addr: ?*const anyopaque = @ptrCast(&dlopen_ext);
        return impl(filename, flags, extinfo, caller_addr);
    }
    // dlopen_ext_impl not registered yet: fall back to plain dlopen (never self-recurse).
    return c.dlopen(filename, flags);
}

fn redirectVulkanOrFallback(filename: [*c]const u8, flags: c_int, extinfo: [*c]const c.android_dlextinfo) ?*anyopaque {
    if (containsVulkanDot(filename)) {
        const ready = ready_handle_atomic.load(.acquire);
        if (ready != 0) {
            return @ptrFromInt(ready);
        }
        // Ready handle not set: do not return NULL for vulkan blindly; fall through to
        // real loading so the system Vulkan loader can still work.
    }
    return callRealDlopenExt(filename, flags, extinfo);
}

fn doLoadSphalLibrary(filename: [*c]const u8, flags: c_int) ?*anyopaque {
    if (containsVulkanDot(filename)) {
        const ready = ready_handle_atomic.load(.acquire);
        if (ready != 0) {
            return @ptrFromInt(ready);
        }
    }

    var extinfo: c.android_dlextinfo = std.mem.zeroes(c.android_dlextinfo);
    var extinfo_ptr: [*c]const c.android_dlextinfo = null;
    var ns: ?*anyopaque = null;

    const get_ns_addr = get_ns_impl_atomic.load(.acquire);
    if (get_ns_addr != 0) {
        const get_ns: GetNamespaceFn = @ptrFromInt(get_ns_addr);
        for (supported_namespaces) |ns_name| {
            ns = get_ns(ns_name.ptr);
            if (ns != null) break;
        }
    }

    if (ns != null) {
        extinfo.flags = @as(u64, @intCast(c.ANDROID_DLEXT_USE_NAMESPACE));
        extinfo.library_namespace = @ptrCast(ns);
        extinfo_ptr = &extinfo;
    }
    // When no exported namespace could be found, extinfo_ptr stays NULL so we never
    // pass ANDROID_DLEXT_USE_NAMESPACE together with a NULL namespace.

    const result = callRealDlopenExt(filename, flags, extinfo_ptr);
    if (result == null and extinfo_ptr != null) {
        // Namespace-restricted load failed: retry without namespace constraint.
        return callRealDlopenExt(filename, flags, null);
    }
    return result;
}

export fn linker_hook_set_handles(handle: ?*anyopaque, dlopen_ext_fn: ?*anyopaque, get_namespace: ?*anyopaque) callconv(.c) void {
    setHandles(handle, dlopen_ext_fn, get_namespace);
}

export fn set_handles(handle: ?*anyopaque, dlopen_ext_fn: ?*anyopaque, get_namespace: ?*anyopaque) callconv(.c) void {
    setHandles(handle, dlopen_ext_fn, get_namespace);
}

export fn android_dlopen_ext(filename: [*c]const u8, flags: c_int, extinfo: [*c]const c.android_dlextinfo) callconv(.c) ?*anyopaque {
    return redirectVulkanOrFallback(filename, flags, extinfo);
}

export fn dlopen_ext(filename: [*c]const u8, flags: c_int, extinfo: [*c]const c.android_dlextinfo) callconv(.c) ?*anyopaque {
    return redirectVulkanOrFallback(filename, flags, extinfo);
}

export fn load_sphal_library(filename: [*c]const u8, flags: c_int) callconv(.c) ?*anyopaque {
    return doLoadSphalLibrary(filename, flags);
}

export fn android_load_sphal_library(filename: [*c]const u8, flags: c_int) callconv(.c) ?*anyopaque {
    return doLoadSphalLibrary(filename, flags);
}

export fn hook_atrace_get_enabled_tags() callconv(.c) u64 {
    return 0;
}

export fn atrace_get_enabled_tags() callconv(.c) u64 {
    return hook_atrace_get_enabled_tags();
}
