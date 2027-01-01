//
// Created by mio on 2024/8/22.
//
#include <vulkan/vulkan.h>
#include <dlfcn.h>
#include <stdlib.h>
#include "utils.h"
#include "h2co3_launcher_internal.h"

void printVulkanInfo(void *handle) {
    if (handle == NULL) return;
    PFN_vkCreateInstance vkCreateInstance = (PFN_vkCreateInstance) dlsym(handle, "vkCreateInstance");
    PFN_vkDestroyInstance vkDestroyInstance = (PFN_vkDestroyInstance) dlsym(handle, "vkDestroyInstance");
    PFN_vkEnumeratePhysicalDevices vkEnumeratePhysicalDevices =
            (PFN_vkEnumeratePhysicalDevices) dlsym(handle, "vkEnumeratePhysicalDevices");
    PFN_vkGetPhysicalDeviceProperties vkGetPhysicalDeviceProperties =
            (PFN_vkGetPhysicalDeviceProperties) dlsym(handle, "vkGetPhysicalDeviceProperties");
    if (vkCreateInstance == NULL || vkDestroyInstance == NULL || vkEnumeratePhysicalDevices == NULL ||
        vkGetPhysicalDeviceProperties == NULL) {
        H2CO3LAUNCHER_INTERNAL_LOG("Vulkan entry points unavailable");
        return;
    }

    VkInstanceCreateInfo instanceCreateInfo = {0};
    instanceCreateInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    VkInstance instance = VK_NULL_HANDLE;
    if (vkCreateInstance(&instanceCreateInfo, NULL, &instance) != VK_SUCCESS) {
        H2CO3LAUNCHER_INTERNAL_LOG("vkCreateInstance error");
        return;
    }

    uint32_t gpu_count = 0;
    VkResult result = vkEnumeratePhysicalDevices(instance, &gpu_count, NULL);
    if (result != VK_SUCCESS || gpu_count == 0) {
        H2CO3LAUNCHER_INTERNAL_LOG("vkEnumeratePhysicalDevices error");
        vkDestroyInstance(instance, NULL);
        return;
    }
    VkPhysicalDevice *gpus = (VkPhysicalDevice *) calloc(gpu_count, sizeof(*gpus));
    if (gpus == NULL) {
        vkDestroyInstance(instance, NULL);
        return;
    }
    result = vkEnumeratePhysicalDevices(instance, &gpu_count, gpus);
    if (result == VK_SUCCESS && gpu_count > 0) {
        VkPhysicalDeviceProperties gpuProperties = {0};
        vkGetPhysicalDeviceProperties(gpus[0], &gpuProperties);
        H2CO3LAUNCHER_INTERNAL_LOG("Vulkan api version:%u.%u.%u",
                         VK_VERSION_MAJOR(gpuProperties.apiVersion),
                         VK_VERSION_MINOR(gpuProperties.apiVersion),
                         VK_VERSION_PATCH(gpuProperties.apiVersion));
    } else {
        H2CO3LAUNCHER_INTERNAL_LOG("vkEnumeratePhysicalDevices error");
    }
    free(gpus);
    vkDestroyInstance(instance, NULL);
}
