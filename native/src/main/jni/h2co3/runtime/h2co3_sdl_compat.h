#pragma once

#include <stdbool.h>
#include <stdint.h>
#include <jni.h>
#include <dlfcn.h>
#include <android/log.h>

#define CLIPBOARD_COPY 2000
#define CLIPBOARD_PASTE 2001
#define CLIPBOARD_OPEN 2002

#define NOTIF_TYPE_SDL 0
#define ACTION_INIT_LAUNCHER_INTEGRATION 0
#define ACTION_SEND_TEXTBOX_RECT 1

#define DECL_DLSYM(fn) typedef typeof(&fn) fn##_t;

#define SET_DLSYM_PTR(handle, fn)                     \
    fn##_t fn##_p;                                   \
    do {                                             \
        dlerror();                                   \
        void *_p = dlsym((handle), #fn);             \
        const char *_e = dlerror();                  \
        if (_e || !_p) {                             \
            __android_log_print(ANDROID_LOG_ERROR, "H2CO3-SDL", "dlsym(" #fn ") failed: %s", \
                                _e ? _e : "unknown error"); \
        }                                            \
        fn##_p = (fn##_t)_p;                         \
    } while (0)

static inline JNIEnv *get_attached_env(JavaVM *jvm) {
    JNIEnv *env = NULL;
    if (jvm == NULL) {
        return NULL;
    }
    jint result = (*jvm)->GetEnv(jvm, (void **) &env, JNI_VERSION_1_4);
    if (result == JNI_EDETACHED) {
        result = (*jvm)->AttachCurrentThread(jvm, (JNIEnv **) &env, NULL);
    }
    if (result != JNI_OK) {
        return NULL;
    }
    return env;
}

#define TRY_ATTACH_ENV(env_name, vm, error_message, then) JNIEnv* env_name;\
do {                                                                       \
    env_name = get_attached_env(vm);                                       \
    if(env_name == NULL) {                                                 \
        printf(error_message);                                             \
        then                                                               \
    }                                                                      \
} while(0)

bool h2co3_notify_launcher(JNIEnv *dvm_env, int type, int actions[], int len);
#define notifyLauncher h2co3_notify_launcher
