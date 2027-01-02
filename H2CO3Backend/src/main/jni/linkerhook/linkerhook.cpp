//
// Created by Vera-Firefly on 17.01.2025.
//

#include <android/dlext.h>
#include <cstring>
#include <cstdio>
#include <cstdlib>
#include <atomic>
#include <array>
#include <dlfcn.h>

#include <androidnsbypass/nsbypass_t.h>
#include <androidnsbypass/nsbypass.h>

#include "linkerhook.h"

#define LINKERHOOK_EXPORT __attribute__((visibility("default"), used))

static void* (*dlopen_ext_impl)(const char* filename, int flags, const android_dlextinfo* extinfo, const void* caller_addr) = nullptr;
static struct android_namespace_t* (*get_exported_namespace_impl)(const char* name) = nullptr;

static void* ready_handle = nullptr;
static std::atomic<void*> global_ready_handle{nullptr};

static void* driverHandle = nullptr;
static struct android_namespace_t* driverNs = nullptr;

/* 驱动加载状态：0 未尝试，1 成功，2 失败（与 FCL fcl_linkerhook_driver_state 语义一致）。
 * 加载器句柄可用不代表自定义驱动已生效，检测侧据此判定实际使用的驱动 */
static std::atomic<int> driverLoadState{0};

static const std::array<const char*, 3> supported_namespaces = {"sphal", "vendor", "default"};

extern "C" LINKERHOOK_EXPORT int fcl_linkerhook_driver_state(void) {
    return driverLoadState.load();
}

extern "C" LINKERHOOK_EXPORT void set_handles(void* handle, void* dlopen_ext, void* get_namespace) {
    ready_handle = handle;
    global_ready_handle.store(handle);
    dlopen_ext_impl = reinterpret_cast<decltype(dlopen_ext_impl)>(dlopen_ext);
    get_exported_namespace_impl = reinterpret_cast<decltype(get_exported_namespace_impl)>(get_namespace);
    if (handle != nullptr) {
        driverLoadState.store(1);
    }
}

static void* checkIfGlobalReadyHandle() {
    void* handle = global_ready_handle.load();
    if (handle == nullptr) {
        fprintf(stderr, "Global ready handle is null, falling back to ready_handle.\n");
        return ready_handle;
    }
    return handle;
}

/* FCL 懒加载路径：未经 set_handles 注入时（如 vulkan_check 检测链路），
 * 由 hook 自行创建隔离命名空间并按 DRIVER_PATH/DRIVER_LIB 加载驱动 */
static void* lazyLoadDriver(const android_dlextinfo* extinfo) {
    if (driverHandle != nullptr) {
        return driverHandle;
    }
    // 此命名空间必须隔离，避免污染其他库
    driverNs = private_create_namespace(
            "custom-driver-NS",
            nullptr,
            getenv("DRIVER_PATH"),
            ANDROID_NAMESPACE_TYPE_SHARED_ISOLATED,
            nullptr,
            // libvulkan 加载器自身所在命名空间，其已加载的 NEEDED 即驱动的 NEEDED
            extinfo != nullptr ? extinfo->library_namespace : nullptr,
            __builtin_return_address(0));
    const char* driverLib = getenv("DRIVER_LIB");
    if (driverLib == nullptr || !*driverLib) {
        driverLib = "libvulkan_freedreno.so";
    }
    if (driverNs != nullptr) {
        // 等价于 linker_ns_dlopen，但经 private_dlopen_ext 直调解析出的加载器入口：
        // nsbypass 内部的公共 android_dlopen_ext 调用会绑定到本库自身的 hook，造成递归
        android_dlextinfo info = {};
        info.flags = ANDROID_DLEXT_USE_NAMESPACE;
        info.library_namespace = driverNs;
        driverHandle = private_dlopen_ext(driverLib, RTLD_LOCAL | RTLD_NOW, &info, __builtin_return_address(0));
    }
    if (driverHandle == nullptr) {
        driverLoadState.store(2);
        fprintf(stderr, "DriverSupp: Failed to load %s!\n%s\n", driverLib, dlerror());
        return nullptr;
    }
    driverLoadState.store(1);
    return driverHandle;
}

extern "C" LINKERHOOK_EXPORT void* dlopen_ext(const char* filename, int flags, const android_dlextinfo* extinfo) {
    if (strstr(filename, "vulkan.")) {
        void* handle = checkIfGlobalReadyHandle();
        if (handle != nullptr) {
            return handle;
        }
        return lazyLoadDriver(extinfo);
    }

    if (dlopen_ext_impl) {
        return dlopen_ext_impl(filename, flags, extinfo, reinterpret_cast<const void*>(&dlopen_ext));
    }
    return private_dlopen_ext(filename, flags, extinfo, reinterpret_cast<const void*>(&dlopen_ext));
}

extern "C" LINKERHOOK_EXPORT void* load_sphal_library(const char* filename, int flags) {
    if (strstr(filename, "vulkan.")) {
        void* handle = checkIfGlobalReadyHandle();
        if (handle != nullptr) {
            return handle;
        }
    }

    struct android_namespace_t* androidNamespace = nullptr;
    for (const auto& namespace_name : supported_namespaces) {
        androidNamespace = get_exported_namespace_impl
                ? get_exported_namespace_impl(namespace_name)
                : private_get_exported_namespace(namespace_name);
        if (androidNamespace != nullptr) break;
    }

    android_dlextinfo extinfo = {};
    extinfo.flags = ANDROID_DLEXT_USE_NAMESPACE;
    extinfo.library_namespace = androidNamespace;

    return dlopen_ext(filename, flags, &extinfo);
}

static uint64_t (*atrace_get_enabled_tags_p)() = nullptr;

// Android 部分版本不导出该函数，需手动从 libcutils 解析（FCL 实现）
extern "C" LINKERHOOK_EXPORT uint64_t hook_atrace_get_enabled_tags() {
    if (!atrace_get_enabled_tags_p) {
        dlerror();
        void* cutilsHandle = private_dlopen("libcutils.so", RTLD_LOCAL | RTLD_LAZY, reinterpret_cast<const void*>(&dlopen));
        if (!cutilsHandle) {
            fprintf(stderr, "Unable to load libcutils in liblinkerhook, are we in an escape namespace? Assuming atrace tags to be ATRACE_TAG_NEVER. dlopen error: %s\n", dlerror());
            return 0; // ATRACE_TAG_NEVER
        }
        atrace_get_enabled_tags_p = reinterpret_cast<decltype(atrace_get_enabled_tags_p)>(
                private_dlsym(cutilsHandle, "atrace_get_enabled_tags", reinterpret_cast<const void*>(&dlopen)));
        if (!atrace_get_enabled_tags_p) {
            fprintf(stderr, "Unable to get atrace_get_enabled_tags from libcutils, dlsym error: %s\n", dlerror());
            return 0; // ATRACE_TAG_NEVER
        }
    }
    return atrace_get_enabled_tags_p();
}