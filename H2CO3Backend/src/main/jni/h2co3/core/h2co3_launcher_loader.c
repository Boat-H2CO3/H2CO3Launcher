//
// Created by Tungsten on 2022/10/12.
//

#include <fcntl.h>
#include <unistd.h>
#include <jni.h>
#include <dlfcn.h>
#include <stdlib.h>
#include <stdio.h>
#include <stdint.h>
#include <stdbool.h>
#include <android/log.h>
#include <android/api-level.h>
#include <bytehook.h>
#include <string.h>
#include <h2co3_launcher_internal.h>
#include <sys/mman.h>
#include <pthread.h>
#include <native_hooks.h>

typedef void (*android_update_LD_LIBRARY_PATH_t)(const char*);
static volatile jobject exitTrap_bridge;
static volatile jmethodID exitTrap_method;
static JavaVM *exitTrap_jvm;
static volatile jmethodID log_method;
static JavaVM *log_pipe_jvm;
static int h2co3LauncherFd[2];
static pthread_t logger;
static _Atomic bool exit_tripped = false;

void correctUtfBytes(char *bytes) {
    char three = 0;
    while (*bytes != '\0') {
        unsigned char utf8 = *(bytes++);
        three = 0;
        // Switch on the high four bits.
        switch (utf8 >> 4) {
            case 0x00:
            case 0x01:
            case 0x02:
            case 0x03:
            case 0x04:
            case 0x05:
            case 0x06:
            case 0x07:
                // Bit pattern 0xxx. No need for any extra bytes.
                break;
            case 0x08:
            case 0x09:
            case 0x0a:
            case 0x0b:
            case 0x0f:
                /*
                 * Bit pattern 10xx or 1111, which are illegal start bytes.
                 * Note: 1111 is valid for normal UTF-8, but not the
                 * modified UTF-8 used here.
                 */
                *(bytes - 1) = '?';
                break;
            case 0x0e:
                // Bit pattern 1110, so there are two additional bytes.
                utf8 = *(bytes++);
                if ((utf8 & 0xc0) != 0x80) {
                    --bytes;
                    *(bytes - 1) = '?';
                    break;
                }
                three = 1;
                // Fall through to take care of the final byte.
            case 0x0c:
            case 0x0d:
                // Bit pattern 110x, so there is one additional byte.
                utf8 = *(bytes++);
                if ((utf8 & 0xc0) != 0x80) {
                    --bytes;
                    if (three)--bytes;
                    *(bytes - 1) = '?';
                }
                break;
        }
    }
}

static void *logger_thread() {
    JNIEnv *env = NULL;
    JavaVM *vm = h2co3Launcher != NULL ? h2co3Launcher->android_jvm : NULL;
    if (vm == NULL || (*vm)->AttachCurrentThread(vm, &env, NULL) != JNI_OK || env == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "Failed to attach log thread to JavaVM.");
        return NULL;
    }
    char buffer[2048];
    ssize_t _s;
    jstring str;
    while (1) {
        memset(buffer, '\0', sizeof(buffer));
        _s = read(h2co3LauncherFd[0], buffer, sizeof(buffer) - 1);
        if (_s < 0) {
            __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "Failed to read log!");
            close(h2co3LauncherFd[0]);
            close(h2co3LauncherFd[1]);
            (*vm)->DetachCurrentThread(vm);
            return NULL;
        } else {
            buffer[_s] = '\0';
        }
        if (buffer[0] == '\0')
            continue;
        else {
            //fix "input is not valid Modified UTF-8" caused by NewStringUTF
            correctUtfBytes(buffer);
            str = (*env)->NewStringUTF(env, buffer);
            (*env)->CallVoidMethod(env, h2co3Launcher->object_H2CO3LauncherBridge, log_method, str);
            (*env)->DeleteLocalRef(env, str);
        }
    }
}

JNIEXPORT jint JNICALL Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_redirectStdio(JNIEnv* env, jobject jobject, jstring path) {
    setvbuf(stdout, 0, _IOLBF, 0);
    setvbuf(stderr, 0, _IONBF, 0);
    if (pipe(h2co3LauncherFd) < 0) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "Failed to create log pipe!");
        return 1;
    }
    if (dup2(h2co3LauncherFd[1], STDOUT_FILENO) != STDOUT_FILENO) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "failed to redirect stdout!");
        close(h2co3LauncherFd[0]);
        close(h2co3LauncherFd[1]);
        return 2;
    }
    if (dup2(h2co3LauncherFd[1], STDERR_FILENO) != STDERR_FILENO) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "failed to redirect stderr!");
        close(h2co3LauncherFd[0]);
        close(h2co3LauncherFd[1]);
        return 2;
    }
    jclass bridge = (*env)->FindClass(env, "org/koishi/launcher/h2co3launcher/bridge/H2CO3LauncherBridge");
    if (bridge == NULL) {
        (*env)->ExceptionClear(env);
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "Failed to find H2CO3LauncherBridge class!");
        close(h2co3LauncherFd[0]);
        close(h2co3LauncherFd[1]);
        return 3;
    }
    log_method = (*env)->GetMethodID(env, bridge, "receiveLog", "(Ljava/lang/String;)V");
    (*env)->DeleteLocalRef(env, bridge);
    if (log_method == NULL) {
        (*env)->ExceptionClear(env);
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "Failed to find receive method!");
        close(h2co3LauncherFd[0]);
        close(h2co3LauncherFd[1]);
        return 4;
    }
    h2co3Launcher->logFile = fdopen(h2co3LauncherFd[1], "a");
    if (h2co3Launcher->logFile == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3Launcher", "Failed to open log file for stdio pipe!");
        close(h2co3LauncherFd[0]);
        close(h2co3LauncherFd[1]);
        return 6;
    }
    H2CO3LAUNCHER_INTERNAL_LOG("Log pipe ready.");
    (*env)->GetJavaVM(env, &log_pipe_jvm);
    int result = pthread_create(&logger, 0, logger_thread, 0);
    if (result != 0){
        return 5;
    }
    pthread_detach(logger);
    return 0;
}

JNIEXPORT jint JNICALL Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_chdir(JNIEnv* env, jobject jobject, jstring path) {
    char const* dir = (*env)->GetStringUTFChars(env, path, 0);

    int b = chdir(dir);

    (*env)->ReleaseStringUTFChars(env, path, dir);
    return b;
}

JNIEXPORT void JNICALL Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setenv(JNIEnv* env, jobject jobject, jstring str1, jstring str2) {
    char const* name = (*env)->GetStringUTFChars(env, str1, 0);
    char const* value = (*env)->GetStringUTFChars(env, str2, 0);

    setenv(name, value, 1);

    (*env)->ReleaseStringUTFChars(env, str1, name);
    (*env)->ReleaseStringUTFChars(env, str2, value);
}

JNIEXPORT jlong JNICALL Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_dlopen(JNIEnv* env, jobject jobject, jstring str) {
    dlerror();

    int ret = 0;
    char const* lib_name = (*env)->GetStringUTFChars(env, str, 0);

    void* handle;
    dlerror();
    handle = dlopen(lib_name, RTLD_GLOBAL | RTLD_LAZY);

    if (handle == NULL) {
        char *error = dlerror();
        H2CO3LAUNCHER_LOG("DLOPEN: failed to load %s (error = %s)", lib_name, error ? error : "unknown");
    } else {
        H2CO3LAUNCHER_LOG("DLOPEN: loaded %s", lib_name);
    }

    (*env)->ReleaseStringUTFChars(env, str, lib_name);
    (void) ret;
    return (jlong) handle;
}

JNIEXPORT void JNICALL Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setLdLibraryPath(JNIEnv *env, jobject jobject, jstring ldLibraryPath) {
    void *libdl_handle = dlopen("libdl.so", RTLD_LAZY);
    if (libdl_handle == NULL) {
        const char *error = dlerror();
        __android_log_print(ANDROID_LOG_WARN, "H2CO3Launcher",
                            "loading libdl.so failed (error = %s); LD_LIBRARY_PATH update skipped",
                            error ? error : "unknown");
        return;
    }
    dlerror();
    void *updateLdLibPath = dlsym(libdl_handle, "android_update_LD_LIBRARY_PATH");
    if (updateLdLibPath == NULL) {
        dlerror();
        updateLdLibPath = dlsym(libdl_handle, "__loader_android_update_LD_LIBRARY_PATH");
    }
    if (updateLdLibPath == NULL) {
        const char *error = dlerror();
        __android_log_print(ANDROID_LOG_WARN, "H2CO3Launcher",
                            "libdl.so provides no LD_LIBRARY_PATH updater (error = %s); update skipped",
                            error ? error : "unknown");
        dlclose(libdl_handle);
        return;
    }
    const char *ldLibPathUtf = (*env)->GetStringUTFChars(env, ldLibraryPath, 0);
    if (ldLibPathUtf == NULL) {
        __android_log_print(ANDROID_LOG_WARN, "H2CO3Launcher", "Unable to read LD_LIBRARY_PATH string; update skipped");
        dlclose(libdl_handle);
        return;
    }
    ((android_update_LD_LIBRARY_PATH_t) updateLdLibPath)(ldLibPathUtf);
    (*env)->ReleaseStringUTFChars(env, ldLibraryPath, ldLibPathUtf);
    dlclose(libdl_handle);
}

typedef void (*exit_func)(int);

_Noreturn void nominal_exit(int code) {
    JNIEnv *env;
    jint errorCode = (*exitTrap_jvm)->GetEnv(exitTrap_jvm, (void**)&env, JNI_VERSION_1_6);
    if(errorCode == JNI_EDETACHED) {
        errorCode = (*exitTrap_jvm)->AttachCurrentThread(exitTrap_jvm, &env, NULL);
    }
    if(errorCode != JNI_OK) {
        // Step on a landmine and die, since we can't invoke the Dalvik exit without attaching to
        // Dalvik.
        // I mean, if Zygote can do that, why can't I?
        killpg(getpgrp(), SIGTERM);
    }
    if(code != 0) {
        // Exit code 0 is pretty established as "eh it's fine"
        // so only open the GUI if the code is != 0
        (*env)->CallVoidMethod(env, exitTrap_bridge, exitTrap_method, code);
    }
    // Delete the reference, not gonna need 'em later anyway
    (*env)->DeleteGlobalRef(env, exitTrap_bridge);

    // A hat trick, if you will
    // Call the Android System.exit() to perform Android's shutdown hooks and do a
    // fully clean exit.
    // After doing this, either of these will happen:
    // 1. Runtime calls exit() for real and it will be handled by ByteHook's recurse handler
    // and redirected back to the OS
    // 2. Zygote sends SIGTERM (no handling necessary, the process perishes)
    // 3. A different thread calls exit() and the hook will go through the exit_tripped path
    jclass systemClass = (*env)->FindClass(env,"java/lang/System");
    jmethodID exitMethod = (*env)->GetStaticMethodID(env, systemClass, "exit", "(I)V");
    (*env)->CallStaticVoidMethod(env, systemClass, exitMethod, 0);
    // System.exit() should not ever return, but the compiler doesn't know about that
    // so put a while loop here
    while(1) {}
}

static void custom_exit(int code) {
    __android_log_print(code == 0 ? ANDROID_LOG_INFO : ANDROID_LOG_ERROR, "H2CO3Launcher", "JVM exit with code %d.", code);
    // If the exit was already done (meaning it is recursive or from a different thread), pass the call through
    if(exit_tripped) {
        BYTEHOOK_CALL_PREV(custom_exit, exit_func, code);
        BYTEHOOK_POP_STACK();
        return;
    }
    exit_tripped = true;
    // Perform a nominal exit, as we expect.
    nominal_exit(code);
    BYTEHOOK_POP_STACK();
}

static void custom_atexit() {
    // Same as custom_exit, but without the code or the exit passthrough.
    if(exit_tripped) {
        return;
    }
    exit_tripped = true;
    nominal_exit(0);
}

// setupExitTrap 与 initializeHooks 共享：bytehook 只初始化一次，每类 hook 只安装一次，
// 两个入口无论调用顺序与次数如何都不会重复 hook 同一符号
static pthread_mutex_t hooks_init_mutex = PTHREAD_MUTEX_INITIALIZER;
static bool bytehook_initialized = false;
static bool exit_hook_created = false;
static bool sdl_hooks_created = false;
static bool chmod_hooks_created = false;
static bool crash_log_hooks_created = false;
static bool atexit_registered = false;
static bool exit_trap_setup = false;

static bool ensure_bytehook_initialized() {
    if (bytehook_initialized) return true;
    if (bytehook_init(BYTEHOOK_MODE_AUTOMATIC, false) != BYTEHOOK_STATUS_CODE_OK) return false;
    bytehook_initialized = true;
    return true;
}

static void ensure_sdl_hooks() {
    if (sdl_hooks_created) return;
    create_sdl_hooks(bytehook_hook_all);
    create_sdl_dlopen_hooks(bytehook_hook_all);
    sdl_hooks_created = true;
}

static void ensure_atexit_registered() {
    if (atexit_registered) return;
    atexit(custom_atexit);
    atexit_registered = true;
}

JNIEXPORT void JNICALL Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_setupExitTrap(JNIEnv *env, jobject jobject1, jobject bridge) {
    pthread_mutex_lock(&hooks_init_mutex);
    if (exit_trap_setup) {
        pthread_mutex_unlock(&hooks_init_mutex);
        return;
    }
    exit_trap_setup = true;
    exitTrap_bridge = (*env)->NewGlobalRef(env, bridge);
    (*env)->GetJavaVM(env, &exitTrap_jvm);
    jclass exitTrap_exitClass = (*env)->NewGlobalRef(env,(*env)->FindClass(env, "org/koishi/launcher/h2co3launcher/bridge/H2CO3LauncherBridge"));
    exitTrap_method = (*env)->GetMethodID(env, exitTrap_exitClass, "onExit", "(I)V");
    (*env)->DeleteGlobalRef(env, exitTrap_exitClass);
    if (ensure_bytehook_initialized()) {
        if (!exit_hook_created) {
            bytehook_hook_all(NULL,
                              "exit",
                              &custom_exit,
                              NULL,
                              NULL);
            exit_hook_created = true;
        }
        ensure_sdl_hooks();
    }
    // 与 FCL 一致：atexit 恒注册作为兜底退出路径，exit_tripped 防止重入
    ensure_atexit_registered();
    pthread_mutex_unlock(&hooks_init_mutex);
}

JNIEXPORT void JNICALL
Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_initializeHooks(JNIEnv *env, jclass clazz) {
    (void) env;
    (void) clazz;
    pthread_mutex_lock(&hooks_init_mutex);
    if (ensure_bytehook_initialized()) {
        // 与 FCL 一致：API 29 以下游戏目录位于 games/PojavLauncher，需要 chmod hooks 兼容 Java NIO zipfs
        if (!chmod_hooks_created && android_get_device_api_level() < 29) {
            create_chmod_hooks(bytehook_hook_all);
            chmod_hooks_created = true;
        }
        if (!crash_log_hooks_created) {
            create_crash_log_hooks(bytehook_hook_all);
            crash_log_hooks_created = true;
        }
        ensure_sdl_hooks();
    } else {
        H2CO3LAUNCHER_LOG("Failed to initialize native hooks!");
    }
    ensure_atexit_registered();
    pthread_mutex_unlock(&hooks_init_mutex);
}

JNIEXPORT jlong JNICALL
Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_getJavaVMPointer(JNIEnv *env, jclass clazz) {
    (void) clazz;
    if (env == NULL) {
        return -1;
    }
    JavaVM *vm = NULL;
    if ((*env)->GetJavaVM(env, &vm) != JNI_OK || vm == NULL) {
        return -1;
    }
    return (jlong) (uintptr_t) vm;
}

JNIEXPORT jstring JNICALL
Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_jObjectToString(JNIEnv *env, jclass clazz, jobject object) {
    (void) clazz;
    if (env == NULL || object == NULL) {
        return NULL;
    }
    jobject globalRef = (*env)->NewGlobalRef(env, object);
    if (globalRef == NULL) {
        return NULL;
    }
    // 与 FCL 一致：该全局引用有意保留，供游戏进程经 DALVIK_APPLICATION 地址访问 Application。
    char buf[32];
    snprintf(buf, sizeof(buf), "%p", (void *) globalRef);
    return (*env)->NewStringUTF(env, buf);
}
