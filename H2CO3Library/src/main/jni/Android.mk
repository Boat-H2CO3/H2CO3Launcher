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
    linkerhook/linkerns.c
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

$(call import-module,prefab/bytehook)
