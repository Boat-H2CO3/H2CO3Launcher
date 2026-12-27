//! Vulkan loader discovery, instance/device extension queries and Android surface creation.
const std = @import("std");
const builtin = @import("builtin");
const st = @import("state.zig");
const c = st.c;
const K = st.K;
const gt = st.gt;
const vk = @import("vk");
const common = st.common;

pub const VulkanState = struct {
    handle: ?*anyopaque = null,
    available: bool = false,
    owns_handle: bool = false,
    KHR_surface: bool = false,
    KHR_android_surface: bool = false,
    GetInstanceProcAddr: vk.PFN_vkGetInstanceProcAddr = null,
};

pub var VK: VulkanState = .{};

var load_once: c.pthread_once_t = 0;
var load_mutex: c.pthread_mutex_t = undefined;
var cached_vulkan: ?*anyopaque = null;

fn initLoadMutex() callconv(.c) void {
    load_mutex = std.mem.zeroes(c.pthread_mutex_t);
    _ = c.pthread_mutex_init(&load_mutex, null);
}

fn lockLoad() void {
    _ = c.pthread_once(&load_once, initLoadMutex);
    _ = c.pthread_mutex_lock(&load_mutex);
}

fn unlockLoad() void {
    _ = c.pthread_mutex_unlock(&load_mutex);
}

fn setVulkanPtrEnv(p: ?*anyopaque) void {
    var buf: [64]u8 = undefined;
    const v: usize = if (p) |ptr| @intFromPtr(ptr) else 0;
    const s = std.fmt.bufPrint(&buf, "{x}", .{v}) catch return;
    buf[s.len] = 0;
    _ = c.setenv("VULKAN_PTR", &buf, 1);
}

fn loadVulkanInternal() void {
    var p: ?*anyopaque = null;

    if (c.getenv("VULKAN_DRIVER_SYSTEM") == null and
        c.android_get_device_api_level() >= 28 and
        builtin.target.cpu.arch == .aarch64)
    {
        p = common.abi.loadTurnipVulkan();
    }

    if (p == null) {
        p = st.xdlopen("libvulkan.so", c.RTLD_LAZY | c.RTLD_LOCAL);
    }

    cached_vulkan = p;
    setVulkanPtrEnv(p);
}

pub fn loadVulkanExport() void {
    lockLoad();
    defer unlockLoad();
    loadVulkanInternal();
}

pub fn maybeLoadVulkan() ?*anyopaque {
    lockLoad();
    defer unlockLoad();

    if (c.getenv("VULKAN_PTR") == null) {
        loadVulkanInternal();
    }
    const pz = c.getenv("VULKAN_PTR") orelse return cached_vulkan;
    const addr: usize = @intCast(c.strtoul(pz, null, 16));
    if (addr == 0) return null;
    return @ptrFromInt(addr);
}

pub fn terminateVulkan() void {
    if (VK.handle != null and VK.owns_handle) {
        _ = c.dlclose(VK.handle);
    }
    VK = .{};
}

fn extensionNameSlice(props: [*]vk.VkExtensionProperties, i: usize) []const u8 {
    const name_ptr: [*:0]const u8 = @ptrCast(&props[i].extensionName);
    return std.mem.span(name_ptr);
}

fn enumerateInstanceExtensions(gipa: vk.PFN_vkGetInstanceProcAddr, h: ?*anyopaque, want: []const u8) bool {
    const g = gipa orelse return false;
    var enum_fp = g(null, "vkEnumerateInstanceExtensionProperties");
    if (enum_fp == null) {
        if (h != null) {
            if (c.dlsym(h, "vkEnumerateInstanceExtensionProperties")) |raw| {
                enum_fp = @ptrFromInt(@intFromPtr(raw));
            }
        }
    }
    const ef = enum_fp orelse return false;
    const f_opt: vk.PFN_vkEnumerateInstanceExtensionProperties = @ptrFromInt(@intFromPtr(ef));
    const f = f_opt orelse return false;

    var count: u32 = 0;
    if (f(null, &count, null) != vk.VK_SUCCESS or count == 0 or count > 65536) return false;

    const raw = c.calloc(count, @sizeOf(vk.VkExtensionProperties)) orelse return false;
    defer c.free(raw);
    const props: [*]vk.VkExtensionProperties = @ptrCast(@alignCast(raw));

    if (f(null, &count, props) != vk.VK_SUCCESS) return false;
    const n = @min(count, 65536);
    var i: usize = 0;
    while (i < n) : (i += 1) {
        if (std.mem.eql(u8, extensionNameSlice(props, i), want)) return true;
    }
    return false;
}

pub fn initVulkan() bool {
    if (VK.available) return true;

    var h: ?*anyopaque = maybeLoadVulkan();
    var owns = false;
    if (h == null) {
        h = st.xdlopen("libvulkan.so", c.RTLD_LAZY | c.RTLD_LOCAL);
        owns = h != null;
    }
    if (h == null) {
        st.setError(K.GLFW_API_UNAVAILABLE, "Vulkan: Loader not found");
        return false;
    }

    const raw_gipa = c.dlsym(h, "vkGetInstanceProcAddr") orelse {
        st.setError(K.GLFW_API_UNAVAILABLE, "Vulkan: Loader does not export vkGetInstanceProcAddr");
        if (owns) _ = c.dlclose(h);
        return false;
    };
    const gipa: vk.PFN_vkGetInstanceProcAddr = @ptrCast(@alignCast(raw_gipa));

    const has_surface = enumerateInstanceExtensions(gipa, h, "VK_KHR_surface");
    const has_android = enumerateInstanceExtensions(gipa, h, "VK_KHR_android_surface");

    VK.handle = h;
    VK.owns_handle = owns;
    VK.GetInstanceProcAddr = gipa;
    VK.KHR_surface = has_surface;
    VK.KHR_android_surface = has_android;
    VK.available = true;
    return true;
}

var ext_names = [_][*:0]const u8{ "VK_KHR_surface", "VK_KHR_android_surface" };
pub var ext_ptrs: [2][*c]const u8 = .{ null, null };

pub fn getRequiredInstanceExtensions(count: [*c]c_uint) [*c][*c]const u8 {
    if (count != null) count.* = 0;
    if (!st.requireInit()) return null;
    if (count == null) {
        st.setError(K.GLFW_INVALID_VALUE, "count pointer is null");
        return null;
    }
    if (!initVulkan()) return null;
    if (!VK.KHR_surface or !VK.KHR_android_surface) {
        st.setError(K.GLFW_API_UNAVAILABLE, "Vulkan: Window surface creation extensions not found");
        return null;
    }
    ext_ptrs = .{ ext_names[0], ext_names[1] };
    count.* = 2;
    return &ext_ptrs;
}

fn fnPtrToVkproc(fp: vk.PFN_vkVoidFunction) gt.GLFWvkproc {
    if (fp) |f| return @ptrFromInt(@intFromPtr(f));
    return null;
}

pub fn getInstanceProcAddress(instance: vk.VkInstance, procname: [*c]const u8) gt.GLFWvkproc {
    if (!st.requireInit()) return null;
    if (procname == null) {
        st.setError(K.GLFW_INVALID_VALUE, "procname must not be NULL");
        return null;
    }
    if (!initVulkan()) return null;

    var proc: vk.PFN_vkVoidFunction = null;
    if (VK.GetInstanceProcAddr) |gipa| {
        proc = gipa(instance, procname);
    }
    if (proc == null and VK.handle != null) {
        if (c.dlsym(VK.handle, procname)) |raw| {
            proc = @ptrFromInt(@intFromPtr(raw));
        }
    }
    return fnPtrToVkproc(proc);
}

pub fn getPhysicalDevicePresentationSupport(instance: vk.VkInstance, device: vk.VkPhysicalDevice, queuefamily: u32) c_int {
    _ = queuefamily;
    if (!st.requireInit()) return K.GLFW_FALSE;
    if (instance == null or device == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Vulkan: Invalid instance or physical device");
        return K.GLFW_FALSE;
    }
    if (!initVulkan() or VK.GetInstanceProcAddr == null) return K.GLFW_FALSE;

    if (!VK.KHR_android_surface) {
        st.setError(K.GLFW_API_UNAVAILABLE, "Vulkan: Window surface creation extensions not found");
        return K.GLFW_FALSE;
    }

    const ef = VK.GetInstanceProcAddr.?(instance, "vkEnumerateDeviceExtensionProperties") orelse return K.GLFW_FALSE;
    const f: vk.PFN_vkEnumerateDeviceExtensionProperties = @ptrFromInt(@intFromPtr(ef));
    const ff = f orelse return K.GLFW_FALSE;

    var count: u32 = 0;
    if (ff(device, null, &count, null) != vk.VK_SUCCESS or count == 0 or count > 65536) return K.GLFW_FALSE;

    const raw = c.calloc(count, @sizeOf(vk.VkExtensionProperties)) orelse return K.GLFW_FALSE;
    defer c.free(raw);
    const props: [*]vk.VkExtensionProperties = @ptrCast(@alignCast(raw));

    if (ff(device, null, &count, props) != vk.VK_SUCCESS) return K.GLFW_FALSE;
    const n = @min(count, 65536);
    var i: usize = 0;
    while (i < n) : (i += 1) {
        if (std.mem.eql(u8, extensionNameSlice(props, i), "VK_KHR_swapchain")) return K.GLFW_TRUE;
    }
    return K.GLFW_FALSE;
}

pub fn createWindowSurface(
    instance: vk.VkInstance,
    window_h: ?*gt.GLFWwindow,
    allocator: [*c]const vk.VkAllocationCallbacks,
    surface: [*c]vk.VkSurfaceKHR,
) vk.VkResult {
    if (surface != null) surface.* = std.mem.zeroes(vk.VkSurfaceKHR);
    if (!st.requireInit()) return vk.VK_ERROR_INITIALIZATION_FAILED;

    const win = st.fromGlfw(window_h) orelse {
        st.setError(K.GLFW_INVALID_VALUE, "Vulkan: Window handle is null");
        return vk.VK_ERROR_INITIALIZATION_FAILED;
    };

    if (win.ctx.client != K.GLFW_NO_API) {
        st.setError(K.GLFW_INVALID_VALUE, "Vulkan: Window surface creation requires the window to have the client API set to GLFW_NO_API");
        return vk.VK_ERROR_NATIVE_WINDOW_IN_USE_KHR;
    }

    if (!initVulkan()) return vk.VK_ERROR_INITIALIZATION_FAILED;
    if (!VK.KHR_surface or !VK.KHR_android_surface or VK.GetInstanceProcAddr == null) {
        st.setError(K.GLFW_API_UNAVAILABLE, "Vulkan: Window surface creation extensions not found");
        return vk.VK_ERROR_EXTENSION_NOT_PRESENT;
    }
    if (instance == null or surface == null) {
        st.setError(K.GLFW_INVALID_VALUE, "Vulkan: Invalid instance or surface pointer");
        return vk.VK_ERROR_INITIALIZATION_FAILED;
    }
    if (win.native == null) {
        st.setError(K.GLFW_PLATFORM_ERROR, "Vulkan: Native window is null");
        return vk.VK_ERROR_INITIALIZATION_FAILED;
    }

    const raw_f = VK.GetInstanceProcAddr.?(instance, "vkCreateAndroidSurfaceKHR") orelse {
        st.setError(K.GLFW_API_UNAVAILABLE, "Vulkan: vkCreateAndroidSurfaceKHR is not available");
        return vk.VK_ERROR_EXTENSION_NOT_PRESENT;
    };
    const f_opt: vk.PFN_vkCreateAndroidSurfaceKHR = @ptrFromInt(@intFromPtr(raw_f));
    const f = f_opt orelse {
        st.setError(K.GLFW_API_UNAVAILABLE, "Vulkan: vkCreateAndroidSurfaceKHR is null");
        return vk.VK_ERROR_EXTENSION_NOT_PRESENT;
    };

    var sci: vk.VkAndroidSurfaceCreateInfoKHR = std.mem.zeroes(vk.VkAndroidSurfaceCreateInfoKHR);
    sci.sType = @intCast(vk.VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR);
    sci.pNext = null;
    sci.flags = 0;
    sci.window = @ptrCast(@alignCast(win.native));

    const err = f(instance, &sci, allocator, surface);
    if (err != vk.VK_SUCCESS) {
        st.setErrorFmt(K.GLFW_PLATFORM_ERROR, "Vulkan: Failed to create window surface: {d}", .{err});
    }
    return err;
}
