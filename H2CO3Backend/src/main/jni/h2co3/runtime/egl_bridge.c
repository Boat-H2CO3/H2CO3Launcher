#include "egl_bridge.h"
#include <jni.h>
#include <assert.h>
#include <dlfcn.h>

#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/types.h>
#include <unistd.h>

#include <EGL/egl.h>
#include "GL/osmesa.h"
#include "ctxbridges/osmesa_loader.h"
#include "driver_helper/nsbypass.h"

#ifdef GLES_TEST
#include <GLES2/gl2.h>
#endif

#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/rect.h>
#include <string.h>
#include "environ/environ.h"
#include <android/dlext.h>
#include "ctxbridges/bridge_tbl.h"
#include "ctxbridges/osm_bridge.h"
#include "ctxbridges/egl_loader.h"
#include "virgl/virgl.h"
#include "utils.h"
#include "h2co3_launcher_bridge.h"

#define GLFW_CLIENT_API 0x22001
/* Consider GLFW_NO_API as Vulkan API */
#define GLFW_NO_API 0
#define GLFW_OPENGL_API 0x30001

// This means that the function is an external API and that it will be used
#define EXTERNAL_API __attribute__((used))
// This means that you are forced to have this function/variable for ABI compatibility
#define ABI_COMPAT __attribute__((unused))

// Provided by sdl_hook.c once an SDL window has been created.
extern struct SDL_Window *sdlHookGetPrimaryWindow(void);

EGLConfig config;
struct PotatoBridge potatoBridge;

void bigcore_set_affinity();

void *loadTurnipVulkan();

#define RENDERER_GL4ES 1
#define RENDERER_VK_ZINK 2
#define RENDERER_VULKAN 4

static int fps = 0;

EXTERNAL_API void h2co3Terminate() {
    printf("EGLBridge: Terminating\n");

    switch (h2co3_environ->config_renderer) {
        case RENDERER_GL4ES: {
            eglMakeCurrent_p(potatoBridge.eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE,
                             EGL_NO_CONTEXT);
            eglDestroySurface_p(potatoBridge.eglDisplay, potatoBridge.eglSurface);
            eglDestroyContext_p(potatoBridge.eglDisplay, potatoBridge.eglContext);
            eglTerminate_p(potatoBridge.eglDisplay);
            eglReleaseThread_p();

            potatoBridge.eglContext = EGL_NO_CONTEXT;
            potatoBridge.eglDisplay = EGL_NO_DISPLAY;
            potatoBridge.eglSurface = EGL_NO_SURFACE;
        }
            break;

            //case RENDERER_VIRGL:
        case RENDERER_VK_ZINK: {
            // Nothing to do here
        }
            break;
    }
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_CallbackBridge_setupBridgeWindow(JNIEnv *env, ABI_COMPAT jclass clazz,
                                                     jobject surface) {
    h2co3_environ->h2co3Window = ANativeWindow_fromSurface(env, surface);
    if (br_setup_window != NULL) br_setup_window();
}


EXTERNAL_API void h2co3ReleaseBridgeWindow(ABI_COMPAT JNIEnv *env, ABI_COMPAT jclass clazz) {
    (void) env;
    (void) clazz;
    ANativeWindow_release(h2co3_environ->h2co3Window);
}

EXTERNAL_API void *h2co3GetCurrentContext() {
    if (h2co3_environ->config_renderer == RENDERER_VIRGL) {
        return virglGetCurrentContext();
    }
    if (br_get_current == NULL) {
        return NULL;
    }
    return br_get_current();
}

static void set_vulkan_ptr(void *ptr) {
    char envval[64];
    sprintf(envval, "%"PRIxPTR, (uintptr_t) ptr);
    setenv("VULKAN_PTR", envval, 1);
}

void load_vulkan() {
    if (getenv("VULKAN_DRIVER_SYSTEM") == NULL &&
        android_get_device_api_level() >= 28) { // the loader does not support below that
#ifdef ADRENO_POSSIBLE
        void* result = loadTurnipVulkan();
        if(result != NULL) {
            printf("AdrenoSupp: Loaded Turnip, loader address: %p\n", result);
            set_vulkan_ptr(result);
            return;
        }
#endif
    }
    printf("OSMDroid: loading vulkan regularly...\n");
    // 启动器检测到设备缺失 VK_EXT_vertex_attribute_divisor 且提供 KHR 扩展时
    // 注入 VKSHIM_ENABLE，此时经 vkshim 包装加载，由 shim 用 KHR 合成 EXT，
    // LWJGL 与 SDL 统一经 VULKAN_PTR 拿到包装后的加载器；其余设备直连系统加载器
    void *vulkan_ptr = NULL;
    if (getenv("VKSHIM_ENABLE") != NULL) {
        vulkan_ptr = dlopen("libvkshim.so", RTLD_LAZY | RTLD_LOCAL);
        if (vulkan_ptr == NULL) {
            printf("vkshim unavailable (%s), fallback to system loader\n", dlerror());
        }
    }
    if (vulkan_ptr == NULL) {
        vulkan_ptr = dlopen("libvulkan.so", RTLD_LAZY | RTLD_LOCAL);
    }
    printf("OSMDroid: loaded vulkan, ptr=%p\n", vulkan_ptr);
    set_vulkan_ptr(vulkan_ptr);
    printVulkanInfo(vulkan_ptr);
}

int h2co3InitOpenGL() {
    // Only affects GL4ES as of now
    const char *forceVsync = getenv("FORCE_VSYNC");
    if (!strcmp(forceVsync, "true"))
        h2co3_environ->force_vsync = true;

    // NOTE: Override for now.
    const char *renderer = getenv("POJAV_RENDERER");
    if (!strncmp("opengles", renderer, 8)) {
        h2co3_environ->config_renderer = RENDERER_GL4ES;
        set_gl_bridge_tbl();
    } else if (!strcmp(renderer, "gallium_virgl")) {
        h2co3_environ->config_renderer = RENDERER_VIRGL;
        setenv("GALLIUM_DRIVER", "virpipe", 1);
        loadSymbolsVirGL();
        virglInit();
        return 0;
    } else if (!strcmp(renderer, "vulkan_zink")) {
        h2co3_environ->config_renderer = RENDERER_VK_ZINK;
        load_vulkan();
        setenv("GALLIUM_DRIVER", "zink", 1);
        set_osm_bridge_tbl();
    } else if (!strcmp(renderer, "gallium_freedreno")) {
        h2co3_environ->config_renderer = RENDERER_VK_ZINK;
        load_vulkan();
        setenv("GALLIUM_DRIVER", "freedreno", 1);
        setenv("MESA_LOADER_DRIVER_OVERRIDE", "kgsl", 1);
        set_osm_bridge_tbl();
    } else if (!strcmp(renderer, "custom_gallium")) {
        h2co3_environ->config_renderer = RENDERER_VK_ZINK;
        load_vulkan();
        set_osm_bridge_tbl();
    }
        if (br_init()) br_setup_window();

        return 0;
    }

    EXTERNAL_API int h2co3Init() {
        ANativeWindow_acquire(h2co3_environ->h2co3Window);
        h2co3_environ->savedWidth = ANativeWindow_getWidth(h2co3_environ->h2co3Window);
        h2co3_environ->savedHeight = ANativeWindow_getHeight(h2co3_environ->h2co3Window);
        ANativeWindow_setBuffersGeometry(h2co3_environ->h2co3Window, h2co3_environ->savedWidth,
                                         h2co3_environ->savedHeight,
                                         AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM);
        h2co3InitOpenGL();
        return 1;
    }

    EXTERNAL_API void h2co3SetWindowHint(int hint, int value) {
        if (hint != GLFW_CLIENT_API) return;
        switch (value) {
            case GLFW_NO_API:
                h2co3_environ->config_renderer = RENDERER_VULKAN;
                /* Nothing to do: initialization is handled in Java-side */
                // h2co3InitVulkan();
                break;
            case GLFW_OPENGL_API:
                /* Nothing to do: initialization is called in h2co3CreateContext */
                // h2co3InitOpenGL();
                break;
            default:
                printf("GLFW: Unimplemented API 0x%x\n", value);
                abort();
        }
    }

    EXTERNAL_API void h2co3SwapBuffers() {
        if (fps >= INT_MAX - 1) fps = 0;
        fps++;
        if (h2co3_environ->config_renderer == RENDERER_VIRGL) {
            virglSwapBuffers();
        } else if ((h2co3_environ->config_renderer == RENDERER_VK_ZINK
                    || h2co3_environ->config_renderer == RENDERER_GL4ES)
                   && br_swap_buffers != NULL) {
            br_swap_buffers();
        }
    }


    EXTERNAL_API void h2co3MakeCurrent(void *window) {
        // SDL owns the context while its primary window is active.
        if (sdlHookGetPrimaryWindow() != NULL) return;
        if (getenv("POJAV_BIG_CORE_AFFINITY") != NULL) bigcore_set_affinity();
        if (h2co3_environ->config_renderer == RENDERER_VIRGL) {
            virglMakeCurrent(window);
        } else if ((h2co3_environ->config_renderer == RENDERER_VK_ZINK
                    || h2co3_environ->config_renderer == RENDERER_GL4ES)
                   && br_make_current != NULL) {
            br_make_current((basic_render_window_t *) window);
        }
    }

    EXTERNAL_API void *h2co3CreateContext(void *contextSrc) {
        if (h2co3_environ->config_renderer == RENDERER_VULKAN)
            return (void *) h2co3_environ->h2co3Window;

        if (h2co3_environ->config_renderer == RENDERER_VIRGL)
            return virglCreateContext(contextSrc);

        if (br_init_context == NULL) return NULL;
        return br_init_context((basic_render_window_t *) contextSrc);
    }

    void *maybe_load_vulkan() {
        // We use the env var because
        // 1. it's easier to do that
        // 2. it won't break if something will try to load vulkan and osmesa simultaneously
        if (getenv("VULKAN_PTR") == NULL) load_vulkan();
        return (void *) strtoul(getenv("VULKAN_PTR"), NULL, 0x10);
    }
    EXTERNAL_API JNIEXPORT jlong JNICALL
    Java_org_lwjgl_vulkan_VK_getVulkanDriverHandle(ABI_COMPAT JNIEnv *env, ABI_COMPAT jclass thiz) {
        printf("EGLBridge: LWJGL-side Vulkan loader requested the Vulkan handle\n");
        return (jlong) maybe_load_vulkan();
    }

    EXTERNAL_API void h2co3SwapInterval(int interval) {
        if (h2co3_environ->config_renderer == RENDERER_VIRGL) {
            virglSwapInterval(interval);
        } else if ((h2co3_environ->config_renderer == RENDERER_VK_ZINK
                    || h2co3_environ->config_renderer == RENDERER_GL4ES)
                   && br_swap_interval != NULL) {
            br_swap_interval(interval);
        }
    }

    EXTERNAL_API void h2co3SetInjectorCallback(H2CO3LauncherInjectorfun callback) {
        h2co3LauncherSetInjectorCallback(callback);
    }

    EXTERNAL_API void h2co3SetHitResultType(int type) {
        h2co3LauncherSetHitResultType(type);
    }

    JNIEXPORT jint JNICALL
    Java_org_lwjgl_glfw_CallbackBridge_getFps(JNIEnv *env, jclass clazz) {
        int f = fps;
        fps = 0;
        return f;
    }

    EXTERNAL_API void calculateFPS(void) {
        if (fps >= INT_MAX - 1) fps = 0;
        fps++;
    }