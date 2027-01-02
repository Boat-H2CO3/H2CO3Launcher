LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE            := h2co3
LOCAL_SHARED_LIBRARIES  := bytehook driver_helper
LOCAL_SRC_FILES         := h2co3/jni_entry.c \
                           h2co3/core/h2co3_launcher_bridge.c \
                           h2co3/core/h2co3_launcher_event.c \
                           h2co3/core/h2co3_launcher_loader.c \
                           h2co3/core/utils.c \
                           h2co3/runtime/bigcoreaffinity.c \
                           h2co3/runtime/egl_bridge.c \
                           h2co3/runtime/ctxbridges/loader_dlopen.c \
                           h2co3/runtime/ctxbridges/gl_bridge.c \
                           h2co3/runtime/ctxbridges/osm_bridge.c \
                           h2co3/runtime/ctxbridges/egl_loader.c \
                           h2co3/runtime/ctxbridges/osmesa_loader.c \
                           h2co3/runtime/ctxbridges/swap_interval_no_egl.c \
                           h2co3/runtime/environ/environ.c \
                           h2co3/runtime/input_bridge_v3.c \
                           h2co3/runtime/virgl/virgl.c \
                           h2co3/runtime/lwjgl_dlopen_hook.c \
                           h2co3/runtime/sdl_hook.c \
                           h2co3/runtime/sdl_dlopen_hook.c \
                           h2co3/runtime/java_exec_hooks.c \
                           h2co3/runtime/emui_iterator_fix_hook.c \
                           h2co3/runtime/chmod_hook.c \
                           h2co3/runtime/crash_log_hook.c \
                           osshim/osshim.c \
                           h2co3/runtime/jre_launcher.c
LOCAL_C_INCLUDES        := $(LOCAL_PATH)/h2co3/include \
                           $(LOCAL_PATH)/h2co3/runtime
LOCAL_LDLIBS            := -ldl -llog -landroid
ifeq ($(TARGET_ARCH_ABI), arm64-v8a)
LOCAL_CFLAGS            += -DADRENO_POSSIBLE
LOCAL_LDLIBS            += -lEGL -lGLESv2
endif
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE            := glfw
LOCAL_SHARED_LIBRARIES  := h2co3 driver_helper
LOCAL_SRC_FILES         := glfw/context.c \
                           glfw/init.c \
                           glfw/input.c \
                           glfw/monitor.c \
                           glfw/vulkan.c \
                           glfw/window.c \
                           glfw/h2co3_launcher_init.c \
                           glfw/h2co3_launcher_monitor.c \
                           glfw/h2co3_launcher_window.c \
                           glfw/egl_context.c \
                           glfw/osmesa_context.c \
                           glfw/platform.c \
                           glfw/posix_thread.c \
                           glfw/posix_time.c \
                           glfw/lwjgl_dlopen_hook.c
LOCAL_C_INCLUDES        := $(LOCAL_PATH)/h2co3/include \
                           $(LOCAL_PATH)/h2co3/include/GL \
                           $(LOCAL_PATH)/glfw/include
LOCAL_CFLAGS            := -Wall
LOCAL_LDLIBS            := -llog -ldl -landroid
ifeq ($(TARGET_ARCH_ABI), arm64-v8a)
LOCAL_CFLAGS            += -DADRENO_POSSIBLE
LOCAL_LDLIBS            += -lEGL -lGLESv2
endif
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_LDLIBS := -ldl -llog -landroid
LOCAL_MODULE := driver_helper
LOCAL_SRC_FILES := \
    driver_helper/driver_helper.c \
    driver_helper/nsbypass.c
LOCAL_C_INCLUDES := $(LOCAL_PATH)/h2co3/include
LOCAL_CFLAGS += -rdynamic
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -DADRENO_POSSIBLE
LOCAL_LDLIBS += -lEGL -lGLESv2
endif
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := linkerhook
LOCAL_SRC_FILES := \
    linkerhook/linkerhook.cpp \
    linkerhook/linkerns.c \
    androidnsbypass/nsbypass.c \
    androidnsbypass/nsbypass_dlfcn.c \
    androidnsbypass/elf_soname_patcher.c \
    androidnsbypass/utils.c
LOCAL_C_INCLUDES := $(LOCAL_PATH)/androidnsbypass/include
# androidnsbypass 符号隐藏，避免与 driver_helper 旧版两参数 linker_ns_dlopen 互相抢占；
# linkerhook 自身导出经源码内 visibility("default") 显式保留
LOCAL_CFLAGS := -fvisibility=hidden
LOCAL_LDLIBS := -ldl -llog
LOCAL_LDFLAGS := -z global
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := osshim
LOCAL_SRC_FILES := osshim/osshim.c
LOCAL_CFLAGS := -fvisibility=default
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE            := awt_headless
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE            := awt_xawt
LOCAL_EXPORT_C_INCLUDES := $(LOCAL_PATH)/awt_xawt
LOCAL_SHARED_LIBRARIES  := awt_headless
LOCAL_SRC_FILES         := awt_xawt/xawt_fake.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE            := h2co3exec_awt
LOCAL_SHARED_LIBRARIES  := h2co3
LOCAL_SRC_FILES         := awt/awt_bridge.c
LOCAL_C_INCLUDES        := $(LOCAL_PATH)/h2co3/include
include $(BUILD_SHARED_LIBRARY)

# OpenJDK javax.sound.sampled native core bridged to OpenAL.
include $(CLEAR_VARS)
LOCAL_MODULE            := jsound
LOCAL_SRC_FILES         := jsound/Utilities.c \
                           jsound/Platform.c \
                           jsound/DirectAudioDevice.c \
                           jsound/DirectAudioDeviceProvider.c \
                           jsound/PortMixer.c \
                           jsound/PortMixerProvider.c \
                           jsound/MidiOutDevice.c \
                           jsound/MidiOutDeviceProvider.c \
                           jsound/MidiInDevice.c \
                           jsound/MidiInDeviceProvider.c \
                           jsound/PlatformMidi.c \
                           jsound/jsound_openal.c \
                           jsound/jdk8_compat.c
LOCAL_C_INCLUDES        := $(LOCAL_PATH)/jsound
LOCAL_CFLAGS            := -DX_PLATFORM=X_LINUX -D_LITTLE_ENDIAN -DUSE_DAUDIO=TRUE -DUSE_PORTS=FALSE -DUSE_PLATFORM_MIDI_OUT=FALSE -DUSE_PLATFORM_MIDI_IN=FALSE
LOCAL_LDLIBS            := -llog -ldl
include $(BUILD_SHARED_LIBRARY)

# ============================================================================
# FCL main 对齐：新增独立 native 库（源码取自 FCL-Team/FoldCraftLauncher main @
# 37b9b1a9e50e21b5442c512d3578d0f9c2981f5f，保留各文件原有来源/许可注释）。
# 以上 H2CO3 既有模块定义保持不变。
# ============================================================================

# vulkan_check：Vulkan 设备能力检测。
# FCL CMake 中 vulkan_check 链接 FCL 自有 androidnsbypass 库。H2CO3 既有的 libdriver_helper.so
# 导出的是旧版两参数 linker_ns_dlopen（与 FCL androidnsbypass 的三参数 ABI 不兼容），
# 因此将 androidnsbypass 的 C 核心随 vulkan_check 同库编译；-fvisibility=hidden 隐藏
# 其全局符号（仅 JNIEXPORT 入口保持导出），避免与 H2CO3 driver_helper 同名符号互相抢占。
include $(CLEAR_VARS)
LOCAL_MODULE            := vulkan_check
LOCAL_SRC_FILES         := vulkan_check/vulkan_checker.c \
                           androidnsbypass/nsbypass.c \
                           androidnsbypass/nsbypass_dlfcn.c \
                           androidnsbypass/elf_soname_patcher.c \
                           androidnsbypass/utils.c
LOCAL_C_INCLUDES        := $(LOCAL_PATH)/androidnsbypass/include
LOCAL_CFLAGS            := -std=gnu11 -fvisibility=hidden
LOCAL_LDLIBS            := -ldl -llog
ifeq ($(TARGET_ARCH_ABI), arm64-v8a)
LOCAL_CFLAGS            += -DCUSTOM_VKDRIVER_POSSIBLE
LOCAL_LDLIBS            += -lEGL -lGLESv2
endif
include $(BUILD_SHARED_LIBRARY)

# vkshim：系统 Vulkan 加载器包装层（合成 VK_EXT_vertex_attribute_divisor）。
# log.h 为 FCL 同目录版本（driver_helper/vkshim/log.h），与 h2co3/runtime/log.h 宏名不同。
include $(CLEAR_VARS)
LOCAL_MODULE            := vkshim
LOCAL_SRC_FILES         := driver_helper/vkshim/vkshim.c
LOCAL_CFLAGS            := -std=gnu11
LOCAL_LDLIBS            := -ldl
include $(BUILD_SHARED_LIBRARY)

# glxshim：为 LWJGL 3.3.5 之前版本提供 glXGetProcAddress 符号。
# FCL 中 getProcAddress() 由 pojavexec 导出；H2CO3 对应库为 h2co3，但只导出
# eglGetProcAddress_p / dlsym_EGL()，故由 glxshim_h2co3_bridge.c 按 FCL 原实现补齐。
include $(CLEAR_VARS)
LOCAL_MODULE            := glxshim
LOCAL_SRC_FILES         := driver_helper/glxshim/glxshim.c \
                           driver_helper/glxshim/glxshim_h2co3_bridge.c
LOCAL_CFLAGS            := -std=gnu11
LOCAL_SHARED_LIBRARIES  := h2co3
include $(BUILD_SHARED_LIBRARY)

# flite 系列：text2speech 经 JNA 按名加载的 flite 接口 shim，桥接到安卓系统 TTS。
include $(CLEAR_VARS)
LOCAL_MODULE            := flite
LOCAL_SRC_FILES         := flite/flite_bridge.c
LOCAL_CFLAGS            := -std=gnu11
LOCAL_LDLIBS            := -llog
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE            := fliteWrapper
LOCAL_SRC_FILES         := flite/flite_wrapper.c
LOCAL_CFLAGS            := -std=gnu11
LOCAL_SHARED_LIBRARIES  := flite
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE            := flite_cmu_us_kal16
LOCAL_SRC_FILES         := flite/flite_cmu_us_kal16.c
LOCAL_CFLAGS            := -std=gnu11
include $(BUILD_SHARED_LIBRARY)

$(call import-module,prefab/bytehook)
