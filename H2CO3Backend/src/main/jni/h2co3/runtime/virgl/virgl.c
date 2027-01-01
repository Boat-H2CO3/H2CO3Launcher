//
// Created by mio on 2024/8/20.
//

#include <stdio.h>
#include <unistd.h>
#include <pthread.h>
#include <dlfcn.h>
#include <assert.h>
#include <malloc.h>
#include <stdlib.h>
#include <string.h>
#include "virgl.h"
#include "environ/environ.h"
#include "ctxbridges/osm_bridge.h"
#include "egl_bridge.h"
#include "ctxbridges/egl_loader.h"

int (*vtest_main_p)(int argc, char **argv);

void (*vtest_swap_buffers_p)(void);

void *virglGetCurrentContext() {
    return (void *) OSMesaGetCurrentContext_p();
}

void virglSwapBuffers() {
    glFinish_p();
    vtest_swap_buffers_p();
}

void virglMakeCurrent(void *window) {
    printf("OSMDroid: making current\n");
    OSMesaMakeCurrent_p((OSMesaContext) window,
                        setbuffer,
                        GL_UNSIGNED_BYTE,
                        h2co3_environ->savedWidth,
                        h2co3_environ->savedHeight);

    printf("OSMDroid: vendor: %s\n", glGetString_p(GL_VENDOR));
    printf("OSMDroid: renderer: %s\n", glGetString_p(GL_RENDERER));
    glClear_p(GL_COLOR_BUFFER_BIT);
    glClearColor_p(0.4f, 0.4f, 0.4f, 1.0f);

    // Trigger a texture creation, which then set VIRGL_TEXTURE_ID
    int pixelsArr[4];
    glReadPixels_p(0, 0, 1, 1, GL_RGB, GL_INT, &pixelsArr);

    virglSwapBuffers();
}

void *virglCreateContext(void *contextSrc) {
    printf("OSMDroid: generating context\n");
    void *ctx = OSMesaCreateContext_p(OSMESA_RGBA, contextSrc);
    printf("OSMDroid: context=%p\n", ctx);
    return ctx;
}

void loadSymbolsVirGL() {
    dlsym_OSMesa();
    dlsym_EGL();

    const char *nativeDir = getenv("POJAV_NATIVEDIR");
    if (nativeDir == NULL) {
        printf("VirGL: POJAV_NATIVEDIR is not set\n");
        return;
    }
    const char *suffix = "/libvirgl_test_server.so";
    size_t fileNameLength = strlen(nativeDir) + strlen(suffix) + 1;
    char *fileName = (char *) malloc(fileNameLength);
    if (fileName == NULL) return;

    snprintf(fileName, fileNameLength, "%s%s", nativeDir, suffix);
    void *handle = dlopen(fileName, RTLD_LAZY);
    printf("VirGL: libvirgl_test_server = %p\n", handle);
    free(fileName);
    if (!handle) {
        printf("VirGL: %s\n", dlerror());
        return;
    }
    vtest_main_p = dlsym(handle, "vtest_main");
    vtest_swap_buffers_p = dlsym(handle, "vtest_swap_buffers");
}

void *egl_make_current(void *window) {
    EGLBoolean success = eglMakeCurrent_p(
            potatoBridge.eglDisplay,
            window == 0 ? (EGLSurface *) 0 : potatoBridge.eglSurface,
            window == 0 ? (EGLSurface *) 0 : potatoBridge.eglSurface,
            /* window==0 ? EGL_NO_CONTEXT : */ (EGLContext *) window
    );

    if (success == EGL_FALSE) {
        printf("EGLBridge: Error: eglMakeCurrent() failed: 0x%x\n", (unsigned int) eglGetError_p());
    } else {
        printf("EGLBridge: eglMakeCurrent() succeed!\n");
    }

    printf("VirGL: vtest_main = %p\n", (void *) vtest_main_p);
    if (vtest_main_p == NULL) return NULL;
    printf("VirGL: Calling VTest server's main function\n");
    char *vtest_argv[] = {"vtest", "--no-loop-or-fork", "--use-gles", NULL};
    vtest_main_p(4, vtest_argv);
    return NULL;
}

void virglSwapInterval(int interval) {
    eglSwapInterval_p(potatoBridge.eglDisplay, interval);
}

int virglInit() {
    if (potatoBridge.eglDisplay == NULL || potatoBridge.eglDisplay == EGL_NO_DISPLAY) {
        potatoBridge.eglDisplay = eglGetDisplay_p(EGL_DEFAULT_DISPLAY);
        if (potatoBridge.eglDisplay == EGL_NO_DISPLAY) {
            printf("EGLBridge: Error eglGetDefaultDisplay() failed: 0x%x\n", (unsigned int) eglGetError_p());
            return 0;
        }
    }

    printf("EGLBridge: Initializing\n");
    // printf("EGLBridge: ANativeWindow pointer = %p\n", h2co3_environ->h2co3Window);
    //(*env)->ThrowNew(env,(*env)->FindClass(env,"java/lang/Exception"),"Trace exception");
    if (!eglInitialize_p(potatoBridge.eglDisplay, NULL, NULL)) {
        printf("EGLBridge: Error eglInitialize() failed: 0x%x\n", (unsigned int) eglGetError_p());
        return 0;
    }

    static const EGLint attribs[] = {
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            // Minecraft required on initial 24
            EGL_DEPTH_SIZE, 24,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
            EGL_NONE
    };

    EGLint num_configs;
    EGLint vid;

    if (!eglChooseConfig_p(potatoBridge.eglDisplay, attribs, &config, 1, &num_configs)) {
        printf("EGLBridge: Error couldn't get an EGL visual config: 0x%x\n", (unsigned int) eglGetError_p());
        return 0;
    }

    assert(config);
    assert(num_configs > 0);

    if (!eglGetConfigAttrib_p(potatoBridge.eglDisplay, config, EGL_NATIVE_VISUAL_ID, &vid)) {
        printf("EGLBridge: Error eglGetConfigAttrib() failed: 0x%x\n", (unsigned int) eglGetError_p());
        return 0;
    }

    ANativeWindow_setBuffersGeometry(h2co3_environ->h2co3Window, 0, 0, vid);

    eglBindAPI_p(EGL_OPENGL_ES_API);

    potatoBridge.eglSurface = eglCreateWindowSurface_p(potatoBridge.eglDisplay, config,
                                                       h2co3_environ->h2co3Window, NULL);

    if (!potatoBridge.eglSurface) {
        printf("EGLBridge: Error eglCreateWindowSurface failed: 0x%x\n", (unsigned int) eglGetError_p());
        //(*env)->ThrowNew(env,(*env)->FindClass(env,"java/lang/Exception"),"Trace exception");
        return 0;
    }

    // sanity checks
    {
        EGLint val;
        assert(eglGetConfigAttrib_p(potatoBridge.eglDisplay, config, EGL_SURFACE_TYPE, &val));
        assert(val & EGL_WINDOW_BIT);
    }

    printf("EGLBridge: Initialized!\n");
    printf("EGLBridge: ThreadID=%d\n", gettid());
    printf("EGLBridge: EGLDisplay=%p, EGLSurface=%p\n",
/* window==0 ? EGL_NO_CONTEXT : */
           potatoBridge.eglDisplay,
           potatoBridge.eglSurface
    );

    // Init EGL context and vtest server
    const EGLint ctx_attribs[] = {
            EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL_NONE
    };
    EGLContext *ctx = eglCreateContext_p(potatoBridge.eglDisplay, config, NULL, ctx_attribs);
    printf("VirGL: created EGL context %p\n", ctx);

    pthread_t t;
    pthread_create(&t, NULL, egl_make_current, (void *) ctx);
    usleep(100 * 1000); // need enough time for the server to init

    if (OSMesaCreateContext_p == NULL) {
        printf("OSMDroid: %s\n", dlerror());
    }
    return 0;
}