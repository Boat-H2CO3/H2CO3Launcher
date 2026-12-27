//! printVulkanInfo — Vulkan physical-device info via dynamically resolved vkCreateInstance etc.
//! Never references libvulkan externs directly (libvulkan.so is not in DT_NEEDED).
const std = @import("std");
const c = @import("c");
const vk = @import("vk");
const logger = @import("logger.zig");

const CreateFn = *const fn ([*c]const vk.VkInstanceCreateInfo, [*c]const vk.VkAllocationCallbacks, [*c]vk.VkInstance) callconv(.c) vk.VkResult;
const DestroyFn = *const fn (vk.VkInstance, [*c]const vk.VkAllocationCallbacks) callconv(.c) void;
const EnumDevsFn = *const fn (vk.VkInstance, [*c]u32, [*c]vk.VkPhysicalDevice) callconv(.c) vk.VkResult;
const GetPropsFn = *const fn (vk.VkPhysicalDevice, [*c]vk.VkPhysicalDeviceProperties) callconv(.c) void;

fn resolveFn(comptime T: type, lib: ?*anyopaque, name: [*:0]const u8) ?T {
    if (lib == null) return null;
    _ = c.dlerror();
    const sym = c.dlsym(lib, name);
    if (sym == null) return null;
    return @ptrCast(@alignCast(sym.?));
}

pub fn printVulkanInfo(handle: ?*anyopaque) callconv(.c) void {
    var tmp_lib: ?*anyopaque = null;
    defer if (tmp_lib != null) {
        _ = c.dlclose(tmp_lib);
    };

    const lib: ?*anyopaque = if (handle != null) handle else blk: {
        tmp_lib = c.dlopen("libvulkan.so", c.RTLD_NOW | c.RTLD_LOCAL);
        break :blk tmp_lib;
    };
    if (lib == null) {
        logger.logf("printVulkanInfo: no Vulkan library handle available", .{});
        return;
    }

    const vkCreateInstance = resolveFn(CreateFn, lib, "vkCreateInstance") orelse {
        logger.logf("printVulkanInfo: missing vkCreateInstance", .{});
        return;
    };
    const vkDestroyInstance = resolveFn(DestroyFn, lib, "vkDestroyInstance") orelse {
        logger.logf("printVulkanInfo: missing vkDestroyInstance", .{});
        return;
    };
    const vkEnumeratePhysicalDevices = resolveFn(EnumDevsFn, lib, "vkEnumeratePhysicalDevices") orelse {
        logger.logf("printVulkanInfo: missing vkEnumeratePhysicalDevices", .{});
        return;
    };
    const vkGetPhysicalDeviceProperties = resolveFn(GetPropsFn, lib, "vkGetPhysicalDeviceProperties") orelse {
        logger.logf("printVulkanInfo: missing vkGetPhysicalDeviceProperties", .{});
        return;
    };

    var app_info: vk.VkApplicationInfo = .{
        .sType = @intCast(vk.VK_STRUCTURE_TYPE_APPLICATION_INFO),
        .pNext = null,
        .pApplicationName = "H2CO3Launcher",
        .applicationVersion = 0,
        .pEngineName = "H2CO3",
        .engineVersion = 0,
        .apiVersion = vk.VK_API_VERSION_1_0,
    };
    var create_info: vk.VkInstanceCreateInfo = .{
        .sType = @intCast(vk.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO),
        .pNext = null,
        .flags = 0,
        .pApplicationInfo = &app_info,
    };

    var instance: vk.VkInstance = null;
    const cr = vkCreateInstance(&create_info, null, &instance);
    if (cr != vk.VK_SUCCESS or instance == null) {
        logger.logf("printVulkanInfo: vkCreateInstance failed ({d})", .{cr});
        return;
    }
    defer vkDestroyInstance(instance, null);

    var retry: usize = 0;
    while (retry < 8) : (retry += 1) {
        var count: u32 = 0;
        const r0 = vkEnumeratePhysicalDevices(instance, &count, null);
        if (r0 != vk.VK_SUCCESS and r0 != vk.VK_INCOMPLETE) {
            logger.logf("printVulkanInfo: vkEnumeratePhysicalDevices(count) failed ({d})", .{r0});
            return;
        }
        if (count == 0) {
            logger.logf("printVulkanInfo: no Vulkan physical devices found", .{});
            return;
        }

        const alloc_count: usize = count;
        const raw = c.malloc(alloc_count * @sizeOf(vk.VkPhysicalDevice)) orelse {
            logger.logf("printVulkanInfo: OOM allocating gpu list", .{});
            return;
        };
        defer c.free(raw);
        const gpus: [*]vk.VkPhysicalDevice = @ptrCast(@alignCast(raw));

        var got: u32 = count;
        const r1 = vkEnumeratePhysicalDevices(instance, &got, gpus);
        if (r1 == vk.VK_INCOMPLETE) continue;
        if (r1 != vk.VK_SUCCESS) {
            logger.logf("printVulkanInfo: vkEnumeratePhysicalDevices(list) failed ({d})", .{r1});
            return;
        }

        const n = @min(@as(usize, got), alloc_count);
        logger.logf("printVulkanInfo: found {d} Vulkan physical device(s)", .{n});
        for (gpus[0..n]) |gpu| {
            if (gpu == null) continue;
            var props: vk.VkPhysicalDeviceProperties = std.mem.zeroes(vk.VkPhysicalDeviceProperties);
            vkGetPhysicalDeviceProperties(gpu, &props);
            const name_slice = std.mem.sliceTo(props.deviceName[0..], 0);
            logger.logf("Vulkan device '{s}': api={d}.{d}.{d} driver={d} vendor=0x{x} device=0x{x}", .{
                name_slice,
                vk.VK_VERSION_MAJOR(props.apiVersion),
                vk.VK_VERSION_MINOR(props.apiVersion),
                vk.VK_VERSION_PATCH(props.apiVersion),
                props.driverVersion,
                props.vendorID,
                props.deviceID,
            });
        }
        return;
    }
}
