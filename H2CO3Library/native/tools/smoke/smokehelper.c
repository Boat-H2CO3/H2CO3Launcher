/*
 * Test-only JNI probe library for verifying H2CO3Launcher Zig native libraries
 * on a real Android runtime. Compiled by tools/run_smoke_test.py with `zig cc`
 * and packaged ONLY into the temporary smoke-test APK (never into H2CO3 APK).
 */
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <stdbool.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <unistd.h>
#include <pthread.h>

typedef struct {
    int64_t time;
    int32_t type;
    int32_t state;
    int32_t button;
    int32_t message;
    int32_t x;
    int32_t y;
    int32_t keycode;
    int32_t keychar;
    int32_t width;
    int32_t height;
} HEvent;

typedef struct QueueElem {
    struct QueueElem *next;
    HEvent event;
} QueueElem;

typedef struct {
    int count;
    int capacity;
    QueueElem *head;
    QueueElem *tail;
} EQueue;

/* Must match struct H2CO3LauncherInternal layout. */
typedef struct {
    JavaVM *android_jvm;
    jclass class_H2CO3LauncherBridge;
    jobject object_H2CO3LauncherBridge;
    void *window;
    char *clipboard_string;
    FILE *logFile;
    EQueue event_queue;
    pthread_mutex_t event_queue_mutex;
    int has_event_pipe;
    int event_pipe_fd[2];
    int epoll_fd;
    int fps;
} HInternal;

static jstring makeStr(JNIEnv *env, const char *s) {
    return (*env)->NewStringUTF(env, s ? s : "(null)");
}

JNIEXPORT jstring JNICALL
Java_org_h2co3_smoketest_NativeProbe_checkLauncherState(JNIEnv *env, jclass cls, jint mask) {
    (void)cls;
    char buf[512];
    void *h = dlopen("libh2co3_launcher.so", RTLD_NOW);
    if (!h) {
        snprintf(buf, sizeof(buf), "FAIL:dlopen launcher: %s", dlerror());
        return makeStr(env, buf);
    }
    void **pp = (void **)dlsym(h, "h2co3Launcher");
    if (!pp) {
        return makeStr(env, "FAIL:dlsym h2co3Launcher missing");
    }
    HInternal *p = (HInternal *)(*pp);
    if (!p) {
        return makeStr(env, "FAIL:h2co3Launcher is NULL");
    }
    if (!p->android_jvm) {
        return makeStr(env, "FAIL:android_jvm is NULL (JNI_OnLoad did not set it)");
    }
    if (!p->class_H2CO3LauncherBridge) {
        return makeStr(env, "FAIL:class_H2CO3LauncherBridge is NULL");
    }
    if ((mask & 1) && p->logFile == NULL) {
        return makeStr(env, "FAIL:logFile still NULL after redirectStdio");
    }
    if ((mask & 2) && !(p->has_event_pipe != 0 && p->event_pipe_fd[0] >= 0 && p->event_pipe_fd[1] >= 0 && p->epoll_fd >= 0)) {
        return makeStr(env, "FAIL:event pipe not initialized properly");
    }
    if ((mask & 4) && p->object_H2CO3LauncherBridge == NULL) {
        return makeStr(env, "FAIL:object_H2CO3LauncherBridge still NULL");
    }
    return makeStr(env, "PASS");
}

JNIEXPORT jstring JNICALL
Java_org_h2co3_smoketest_NativeProbe_pollOneEvent(JNIEnv *env, jclass cls, jint timeoutMs) {
    (void)cls;
    char buf[512];
    void *h = dlopen("libh2co3_launcher.so", RTLD_NOW);
    if (!h) return makeStr(env, "FAIL:launcher not loaded");
    typedef int (*wait_fn)(int);
    typedef int (*poll_fn)(HEvent *);
    wait_fn waitFn = (wait_fn)dlsym(h, "h2co3LauncherWaitForEvent");
    poll_fn pollFn = (poll_fn)dlsym(h, "h2co3LauncherPollEvent");
    if (!waitFn || !pollFn) return makeStr(env, "FAIL:wait/poll C exports missing");

    int w = waitFn(timeoutMs);
    HEvent ev;
    memset(&ev, 0, sizeof(ev));
    int r = pollFn(&ev);
    snprintf(buf, sizeof(buf),
             "ret=%d;wait=%d;type=%d;state=%d;button=%d;message=%d;x=%d;y=%d;keycode=%d;keychar=%d;width=%d;height=%d",
             r, w, ev.type, ev.state, ev.button, ev.message, ev.x, ev.y, ev.keycode, ev.keychar, ev.width, ev.height);
    return makeStr(env, buf);
}

JNIEXPORT jstring JNICALL
Java_org_h2co3_smoketest_NativeProbe_checkGlfw(JNIEnv *env, jclass cls) {
    (void)cls;
    char buf[512];
    void *h = dlopen("libglfw.so", RTLD_NOW);
    if (!h) {
        snprintf(buf, sizeof(buf), "FAIL:dlopen glfw: %s", dlerror());
        return makeStr(env, buf);
    }
    typedef int (*get_platform_fn)(void);
    typedef void (*get_version_fn)(int *, int *, int *);
    typedef const char *(*get_str_fn)(void);
    typedef double (*get_time_fn)(void);

    get_platform_fn getPlatform = (get_platform_fn)dlsym(h, "glfwGetPlatform");
    get_version_fn getVersion = (get_version_fn)dlsym(h, "glfwGetVersion");
    get_str_fn getVersionString = (get_str_fn)dlsym(h, "glfwGetVersionString");
    get_time_fn getTime = (get_time_fn)dlsym(h, "glfwGetTime");

    if (!getPlatform || !getVersion || !getVersionString || !getTime) {
        return makeStr(env, "FAIL:basic glfw C functions missing from dlsym");
    }
    const char *extra_syms[] = {
        "glfwGetEGLConfig", "glfwGetEGLContext", "glfwGetEGLDisplay", "glfwGetEGLSurface",
        "glfwInit", "glfwTerminate", "glfwCreateWindow", "glfwSetKeyCallback", NULL
    };
    for (int i = 0; extra_syms[i]; i++) {
        if (!dlsym(h, extra_syms[i])) {
            snprintf(buf, sizeof(buf), "FAIL:glfw symbol missing: %s", extra_syms[i]);
            return makeStr(env, buf);
        }
    }
    int plat = getPlatform();
    int maj = 0, min = 0, rev = 0;
    getVersion(&maj, &min, &rev);
    const char *vs = getVersionString();
    double t1 = getTime();
    double t2 = getTime();
    if (plat != 0x60004) {
        snprintf(buf, sizeof(buf), "FAIL:glfwGetPlatform expected 0x60004 got 0x%x", plat);
        return makeStr(env, buf);
    }
    if (maj != 3 || vs == NULL || t1 < 0.0 || t2 < t1) {
        snprintf(buf, sizeof(buf), "FAIL:glfw version/time unexpected: %d.%d.%d str=%p t1=%f t2=%f", maj, min, rev, (void *)vs, t1, t2);
        return makeStr(env, buf);
    }
    snprintf(buf, sizeof(buf), "PASS;platform=0x%x;version=%d.%d.%d;str=%s", plat, maj, min, rev, vs);
    return makeStr(env, buf);
}

JNIEXPORT jstring JNICALL
Java_org_h2co3_smoketest_NativeProbe_checkDriverHelper(JNIEnv *env, jclass cls, jint doEglCheck) {
    (void)cls;
    char buf[512];
    void *h = dlopen("libdriver_helper.so", RTLD_NOW);
    if (!h) {
        snprintf(buf, sizeof(buf), "FAIL:dlopen driver_helper: %s", dlerror());
        return makeStr(env, buf);
    }
    const char *syms[] = {
        "checkAdrenoGraphics", "loadTurnipVulkan", "linker_ns_load",
        "linker_ns_dlopen", "linker_ns_dlopen_unique", "patch_elf_soname", NULL
    };
    for (int i = 0; syms[i]; i++) {
        if (!dlsym(h, syms[i])) {
            snprintf(buf, sizeof(buf), "FAIL:driver_helper symbol missing: %s", syms[i]);
            return makeStr(env, buf);
        }
    }
    int adreno = -1;
    if (doEglCheck) {
        typedef bool (*adreno_fn)(void);
        adreno_fn checkAdreno = (adreno_fn)dlsym(h, "checkAdrenoGraphics");
        adreno = checkAdreno() ? 1 : 0;
    }
    snprintf(buf, sizeof(buf), "PASS;adreno=%d", adreno);
    return makeStr(env, buf);
}

JNIEXPORT jstring JNICALL
Java_org_h2co3_smoketest_NativeProbe_patchSoname(JNIEnv *env, jclass cls,
                                                 jstring srcPath, jstring dstPath,
                                                 jint patchId, jstring needle) {
    (void)cls;
    const char *srcC = (*env)->GetStringUTFChars(env, srcPath, NULL);
    const char *dstC = (*env)->GetStringUTFChars(env, dstPath, NULL);
    const char *needleC = (*env)->GetStringUTFChars(env, needle, NULL);
    char result[512];

    void *h = dlopen("libdriver_helper.so", RTLD_NOW);
    typedef bool (*patch_fn)(int, int, uint16_t);
    patch_fn patch = h ? (patch_fn)dlsym(h, "patch_elf_soname") : NULL;
    if (!patch) {
        snprintf(result, sizeof(result), "FAIL:patch_elf_soname not found");
        goto done;
    }

    int rfd = open(srcC, O_RDONLY);
    if (rfd < 0) {
        snprintf(result, sizeof(result), "FAIL:cannot open src %s", srcC);
        goto done;
    }
    int pfd = open(dstC, O_CREAT | O_RDWR | O_TRUNC, 0600);
    if (pfd < 0) {
        snprintf(result, sizeof(result), "FAIL:cannot open dst %s", dstC);
        /* Do not close rfd here if patch wasn't called; safe to close once before patch runs. */
        close(rfd);
        goto done;
    }

    bool ok = patch(pfd, rfd, (uint16_t)patchId);
    close(pfd);
    /* Note: patch_elf_soname closes realfd on its success path; do not double-close rfd here. */

    if (!ok) {
        snprintf(result, sizeof(result), "FAIL:patch_elf_soname returned false");
        goto done;
    }

    int vfd = open(dstC, O_RDONLY);
    if (vfd < 0) {
        snprintf(result, sizeof(result), "FAIL:cannot reopen patched output");
        goto done;
    }
    size_t cap = 16 * 1024 * 1024;
    unsigned char *buf = (unsigned char *)malloc(cap);
    if (!buf) {
        close(vfd);
        snprintf(result, sizeof(result), "FAIL:oom reading patched output");
        goto done;
    }
    ssize_t got = read(vfd, buf, cap);
    close(vfd);

    size_t nlen = strlen(needleC);
    int found = 0;
    if (got > 0 && (size_t)got >= nlen) {
        for (ssize_t i = 0; i + (ssize_t)nlen <= got; i++) {
            if (memcmp(buf + i, needleC, nlen) == 0) {
                found = 1;
                break;
            }
        }
    }
    free(buf);
    unlink(dstC);
    snprintf(result, sizeof(result), found ? "PASS" : "FAIL:needle '%s' not found in patched ELF (read %zd bytes)", needleC, got);

done:
    (*env)->ReleaseStringUTFChars(env, srcPath, srcC);
    (*env)->ReleaseStringUTFChars(env, dstPath, dstC);
    (*env)->ReleaseStringUTFChars(env, needle, needleC);
    return makeStr(env, result);
}

JNIEXPORT void JNICALL
Java_org_h2co3_smoketest_NativeProbe_writeStdoutProbe(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    const char msg[] = "ZIG_STDIO_PIPE_PROBE_123";
    ssize_t unused = write(STDOUT_FILENO, msg, sizeof(msg) - 1);
    (void)unused;
}

JNIEXPORT jstring JNICALL
Java_org_h2co3_smoketest_NativeProbe_checkXawt(JNIEnv *env, jclass cls) {
    (void)cls;
    char buf[512];
    void *hh = dlopen("libawt_headless.so", RTLD_NOW);
    if (!hh) {
        snprintf(buf, sizeof(buf), "FAIL:dlopen awt_headless: %s", dlerror());
        return makeStr(env, buf);
    }
    void *hx = dlopen("libawt_xawt.so", RTLD_NOW);
    if (!hx) {
        snprintf(buf, sizeof(buf), "FAIL:dlopen awt_xawt: %s", dlerror());
        return makeStr(env, buf);
    }
    typedef jint (*get_gtk_ver_fn)(JNIEnv *, jclass);
    typedef jboolean (*check_gtk_fn)(JNIEnv *, jclass, jint);
    typedef void (*init_ids_fn)(JNIEnv *, jclass);

    get_gtk_ver_fn getVer = (get_gtk_ver_fn)dlsym(hx, "Java_sun_awt_UNIXToolkit_get_1gtk_1version");
    check_gtk_fn checkGtk = (check_gtk_fn)dlsym(hx, "Java_sun_awt_UNIXToolkit_check_1gtk");
    init_ids_fn initIds = (init_ids_fn)dlsym(hx, "Java_java_awt_Component_initIDs");
    if (!getVer || !checkGtk || !initIds) {
        return makeStr(env, "FAIL:awt_xawt JNI symbols missing via dlsym");
    }
    jint v = getVer(env, NULL);
    jboolean hasGtk = checkGtk(env, NULL, 2);
    initIds(env, NULL);
    if (v != 1 || hasGtk != JNI_FALSE) {
        snprintf(buf, sizeof(buf), "FAIL:awt_xawt unexpected return: get_gtk_version=%d check_gtk=%d", v, hasGtk);
        return makeStr(env, buf);
    }
    return makeStr(env, "PASS");
}
