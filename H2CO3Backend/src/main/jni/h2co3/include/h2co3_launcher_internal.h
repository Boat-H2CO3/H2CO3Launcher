//
// Created by Tungsten on 2022/10/11.
//

#ifndef H2CO3_LAUNCHER_H2CO3LAUNCHER_INTERNAL_H
#define H2CO3_LAUNCHER_H2CO3LAUNCHER_INTERNAL_H

#include <stdlib.h>
#include <pthread.h>
#include <jni.h>
#include <string.h>
#include <unistd.h>
#include <sys/epoll.h>
#include <errno.h>
#include <android/native_window.h>
#include <android/log.h>

#include "h2co3_launcher_bridge.h"
#include "h2co3_launcher_keycodes.h"
////==============only for h2co3=============
typedef struct _QueueElement {
    struct _QueueElement* next;
    H2CO3LauncherEvent event;
} QueueElement;

typedef struct {
    int count;
    int capacity;
    QueueElement* head;
    QueueElement* tail;
} EventQueue;
//==============only for h2co3=============

struct H2CO3LauncherInternal {
    JavaVM* android_jvm;
    jclass class_H2CO3LauncherBridge;
    jobject object_H2CO3LauncherBridge;
    ANativeWindow* window;
    char* clipboard_string;
    FILE* logFile;
    //only for h2co3
    EventQueue event_queue;
    pthread_mutex_t event_queue_mutex;
    int has_event_pipe;
    int event_pipe_fd[2];
    int epoll_fd;
    int fps;
};

extern struct H2CO3LauncherInternal *h2co3Launcher;

// Vulkan loader bridge, implemented in h2co3/runtime/egl_bridge.c and exported by libh2co3.
void load_vulkan(void);
void *maybe_load_vulkan(void);

_Noreturn void nominal_exit(int code);

#define H2CO3LAUNCHER_INTERNAL_LOG(x...) do { \
    if (h2co3Launcher != NULL && h2co3Launcher->logFile != NULL) { \
        fprintf(h2co3Launcher->logFile, "[H2CO3Launcher Internal] %s:%d\n", __FILE__, __LINE__); \
        fprintf(h2co3Launcher->logFile, x); \
        fprintf(h2co3Launcher->logFile, "\n"); \
        fflush(h2co3Launcher->logFile); \
    } else { \
        __android_log_print(ANDROID_LOG_INFO, "H2CO3Launcher", x); \
    } \
    } while (0)

#define H2CO3LAUNCHER_LOG(x...) do { \
    if (h2co3Launcher != NULL && h2co3Launcher->logFile != NULL) { \
        fprintf(h2co3Launcher->logFile, x); \
        fprintf(h2co3Launcher->logFile, "\n"); \
        fflush(h2co3Launcher->logFile); \
    } else { \
        __android_log_print(ANDROID_LOG_INFO, "H2CO3Launcher", x); \
    } \
    } while (0)

#define PrepareH2CO3LauncherBridgeJNI() \
    JavaVM* vm = h2co3Launcher != NULL ? h2co3Launcher->android_jvm : NULL; \
    JNIEnv* env = NULL; \
    if (vm != NULL) { \
        jint attached = (*vm)->GetEnv(vm, (void**)&env, JNI_VERSION_1_2); \
        if (attached == JNI_EDETACHED) { \
            attached = (*vm)->AttachCurrentThread(vm, &env, NULL); \
            if (attached != JNI_OK || env == NULL) { \
                env = NULL; \
                H2CO3LAUNCHER_INTERNAL_LOG("Failed to attach thread to Android JavaVM."); \
            } \
        } else if (attached != JNI_OK) { \
            env = NULL; \
        } \
    } \
    do {} while(0)

#define CallH2CO3LauncherBridgeJNIFunc(return_exp, func_type, func_name, signature, args...) \
    jmethodID H2CO3LauncherBridge_##func_name = (env != NULL) ? (*env)->GetMethodID(env, h2co3Launcher->class_H2CO3LauncherBridge, #func_name, signature) : NULL; \
    if (H2CO3LauncherBridge_##func_name == NULL) { \
        if (env != NULL && (*env)->ExceptionCheck(env)) { (*env)->ExceptionClear(env); } \
        H2CO3LAUNCHER_INTERNAL_LOG("Failed to find method H2CO3LauncherBridge_"#func_name); \
    } else { \
        return_exp (*env)->Call##func_type##Method(env, h2co3Launcher->object_H2CO3LauncherBridge, H2CO3LauncherBridge_##func_name, ##args); \
    } \
    do {} while(0)

#endif //H2CO3_LAUNCHER_H2CO3LAUNCHER_INTERNAL_H
