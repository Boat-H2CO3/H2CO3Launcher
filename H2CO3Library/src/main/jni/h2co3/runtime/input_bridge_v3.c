/*
 * V3 input bridge implementation.
 *
 * Status:
 * - Active development
 * - Works with some bugs:
 *  + Modded versions gives broken stuff..
 *
 * 
 * - Implements glfwSetCursorPos() to handle grab camera pos correctly.
 */
 
#include <assert.h>
#include <dlfcn.h>
#include <jni.h>
#include <libgen.h>
#include <stdlib.h>
#include <stdint.h>
#include <string.h>
#include <stdatomic.h>
#include <math.h>
#include <android/log.h>

#include "environ/environ.h"
#include "h2co3_launcher_internal.h"
#include "native_hooks.h"

#define EVENT_TYPE_CHAR 1000
#define EVENT_TYPE_CHAR_MODS 1001
#define EVENT_TYPE_CURSOR_ENTER 1002
#define EVENT_TYPE_FRAMEBUFFER_SIZE 1004
#define EVENT_TYPE_KEY 1005
#define EVENT_TYPE_MOUSE_BUTTON 1006
#define EVENT_TYPE_SCROLL 1007
#define EVENT_TYPE_WINDOW_SIZE 1008

jint (*orig_ProcessImpl_forkAndExec)(JNIEnv *env, jobject process, jint mode, jbyteArray helperpath, jbyteArray prog, jbyteArray argBlock, jint argc, jbyteArray envBlock, jint envc, jbyteArray dir, jintArray std_fds, jboolean redirectErrorStream);

static void registerFunctions(JNIEnv *env);

static jmethodID method_notifyLauncher = NULL;
static jmethodID method_startSdlIme = NULL;
static jmethodID method_stopSdlIme = NULL;

void hookExec();
extern void h2co3_runtime_installLwjglDlopenHook(void);
void installEMUIIteratorMititgation();
JNIEXPORT jstring JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard(JNIEnv* env, jclass clazz, jint action, jbyteArray copySrc);
JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetGrabbing(JNIEnv*, jclass, jboolean);
JNIEXPORT jboolean JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(JNIEnv*, jclass, jboolean);
JNIEXPORT jboolean JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeNotifyLauncher(JNIEnv*, jclass, jint, jintArray);
JNIEXPORT jboolean JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeEnableGamepadDirectInput(JNIEnv*, jclass);
JNIEXPORT jobject JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadButtonBuffer(JNIEnv*, jclass);
JNIEXPORT jobject JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadAxisBuffer(JNIEnv*, jclass);

static void registerGuestCallbackBridge(JNIEnv *env) {
    jclass clazz = (*env)->FindClass(env, "org/lwjgl/glfw/CallbackBridge");
    if (clazz == NULL) {
        (*env)->ExceptionClear(env);
        return;
    }
    JNINativeMethod methods[] = {
            {"nativeSetGrabbing", "(Z)V", (void *) Java_org_lwjgl_glfw_CallbackBridge_nativeSetGrabbing},
            {"nativeSetInputReady", "(Z)Z", (void *) Java_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady},
            {"nativeNotifyLauncher", "(I[I)Z", (void *) Java_org_lwjgl_glfw_CallbackBridge_nativeNotifyLauncher},
            {"nativeClipboard", "(I[B)Ljava/lang/String;", (void *) Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard},
            {"nativeEnableGamepadDirectInput", "()Z", (void *) Java_org_lwjgl_glfw_CallbackBridge_nativeEnableGamepadDirectInput},
            {"nativeCreateGamepadButtonBuffer", "()Ljava/nio/ByteBuffer;", (void *) Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadButtonBuffer},
            {"nativeCreateGamepadAxisBuffer", "()Ljava/nio/ByteBuffer;", (void *) Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadAxisBuffer},
    };
    jint reg = (*env)->RegisterNatives(env, clazz, methods, sizeof(methods) / sizeof(methods[0]));
    if (reg != 0) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3-JNI", "RegisterNatives failed: %d", reg);
        (*env)->ExceptionClear(env);
    }
    (*env)->DeleteLocalRef(env, clazz);
}

jint h2co3_runtime_onload(JavaVM* vm) {
    if (h2co3_environ->dalvikJavaVMPtr == NULL) {
        __android_log_print(ANDROID_LOG_INFO, "Native", "Saving DVM environ...");
        //Save dalvik global JavaVM pointer
        h2co3_environ->dalvikJavaVMPtr = vm;
        (*vm)->GetEnv(vm, (void**) &h2co3_environ->dalvikJNIEnvPtr_ANDROID, JNI_VERSION_1_4);
        h2co3_environ->bridgeClazz = (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->NewGlobalRef(h2co3_environ->dalvikJNIEnvPtr_ANDROID,(*h2co3_environ->dalvikJNIEnvPtr_ANDROID) ->FindClass(h2co3_environ->dalvikJNIEnvPtr_ANDROID,"org/lwjgl/glfw/CallbackBridge"));
        h2co3_environ->method_accessAndroidClipboard = (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->GetStaticMethodID(h2co3_environ->dalvikJNIEnvPtr_ANDROID, h2co3_environ->bridgeClazz, "accessAndroidClipboard", "(ILjava/lang/String;)Ljava/lang/String;");
        h2co3_environ->method_onGrabStateChanged = (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->GetStaticMethodID(h2co3_environ->dalvikJNIEnvPtr_ANDROID, h2co3_environ->bridgeClazz, "onGrabStateChanged", "(Z)V");
        method_notifyLauncher = (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->GetStaticMethodID(h2co3_environ->dalvikJNIEnvPtr_ANDROID, h2co3_environ->bridgeClazz, "notifyLauncher", "(I[I)Z");
        if ((*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->ExceptionCheck(h2co3_environ->dalvikJNIEnvPtr_ANDROID)) {
            (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->ExceptionClear(h2co3_environ->dalvikJNIEnvPtr_ANDROID);
            method_notifyLauncher = NULL;
        }
        method_startSdlIme = (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->GetStaticMethodID(h2co3_environ->dalvikJNIEnvPtr_ANDROID, h2co3_environ->bridgeClazz, "startSdlIme", "()V");
        method_stopSdlIme = (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->GetStaticMethodID(h2co3_environ->dalvikJNIEnvPtr_ANDROID, h2co3_environ->bridgeClazz, "stopSdlIme", "()V");
        if ((*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->ExceptionCheck(h2co3_environ->dalvikJNIEnvPtr_ANDROID)) {
            (*h2co3_environ->dalvikJNIEnvPtr_ANDROID)->ExceptionClear(h2co3_environ->dalvikJNIEnvPtr_ANDROID);
            method_startSdlIme = NULL;
            method_stopSdlIme = NULL;
        }
        h2co3_environ->isUseStackQueueCall = JNI_FALSE;
    } else if (h2co3_environ->dalvikJavaVMPtr != vm) {
        __android_log_print(ANDROID_LOG_INFO, "Native", "Saving JVM environ...");
        h2co3_environ->runtimeJavaVMPtr = vm;
        (*vm)->GetEnv(vm, (void**) &h2co3_environ->runtimeJNIEnvPtr_JRE, JNI_VERSION_1_4);
        h2co3_environ->vmGlfwClass = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->NewGlobalRef(h2co3_environ->runtimeJNIEnvPtr_JRE, (*h2co3_environ->runtimeJNIEnvPtr_JRE)->FindClass(h2co3_environ->runtimeJNIEnvPtr_JRE, "org/lwjgl/glfw/GLFW"));
        h2co3_environ->method_glftSetWindowAttrib = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetStaticMethodID(h2co3_environ->runtimeJNIEnvPtr_JRE, h2co3_environ->vmGlfwClass, "glfwSetWindowAttrib", "(JII)V");
        h2co3_environ->method_internalWindowSizeChanged = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetStaticMethodID(h2co3_environ->runtimeJNIEnvPtr_JRE, h2co3_environ->vmGlfwClass, "internalWindowSizeChanged", "(JII)V");
        jfieldID field_keyDownBuffer = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetStaticFieldID(h2co3_environ->runtimeJNIEnvPtr_JRE, h2co3_environ->vmGlfwClass, "keyDownBuffer", "Ljava/nio/ByteBuffer;");
        jobject keyDownBufferJ = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetStaticObjectField(h2co3_environ->runtimeJNIEnvPtr_JRE, h2co3_environ->vmGlfwClass, field_keyDownBuffer);
        h2co3_environ->keyDownBuffer = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetDirectBufferAddress(h2co3_environ->runtimeJNIEnvPtr_JRE, keyDownBufferJ);
        jfieldID field_mouseDownBuffer = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetStaticFieldID(h2co3_environ->runtimeJNIEnvPtr_JRE, h2co3_environ->vmGlfwClass, "mouseDownBuffer", "Ljava/nio/ByteBuffer;");
        jobject mouseDownBufferJ = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetStaticObjectField(h2co3_environ->runtimeJNIEnvPtr_JRE, h2co3_environ->vmGlfwClass, field_mouseDownBuffer);
        h2co3_environ->mouseDownBuffer = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->GetDirectBufferAddress(h2co3_environ->runtimeJNIEnvPtr_JRE, mouseDownBufferJ);
        hookExec();
        h2co3_runtime_installLwjglDlopenHook();
        installEMUIIteratorMititgation();
        registerGuestCallbackBridge(h2co3_environ->runtimeJNIEnvPtr_JRE);
    }

    if(h2co3_environ->dalvikJavaVMPtr == vm) {
        //perform in all DVM instances, not only during first ever set up
        JNIEnv *env;
        (*vm)->GetEnv(vm, (void**) &env, JNI_VERSION_1_4);
        registerFunctions(env);
    }
    h2co3_environ->isGrabbing = JNI_FALSE;
    
    return JNI_VERSION_1_4;
}

#define ADD_CALLBACK_WWIN(NAME) \
JNIEXPORT jlong JNICALL Java_org_lwjgl_glfw_GLFW_nglfwSet##NAME##Callback(JNIEnv * env, jclass cls, jlong window, jlong callbackptr) { \
    void** oldCallback = (void**) &h2co3_environ->GLFW_invoke_##NAME; \
    h2co3_environ->GLFW_invoke_##NAME = (GLFW_invoke_##NAME##_func*) (uintptr_t) callbackptr; \
    return (jlong) (uintptr_t) *oldCallback; \
}

ADD_CALLBACK_WWIN(Char)
ADD_CALLBACK_WWIN(CharMods)
ADD_CALLBACK_WWIN(CursorEnter)
ADD_CALLBACK_WWIN(CursorPos)
ADD_CALLBACK_WWIN(FramebufferSize)
ADD_CALLBACK_WWIN(Key)
ADD_CALLBACK_WWIN(MouseButton)
ADD_CALLBACK_WWIN(Scroll)
ADD_CALLBACK_WWIN(WindowSize)

#undef ADD_CALLBACK_WWIN

void handleFramebufferSizeJava(long window, int w, int h) {
    (*h2co3_environ->runtimeJNIEnvPtr_JRE)->CallStaticVoidMethod(h2co3_environ->runtimeJNIEnvPtr_JRE, h2co3_environ->vmGlfwClass, h2co3_environ->method_internalWindowSizeChanged, (long)window, w, h);
}

void h2co3PumpEvents(void* window) {
    if (h2co3_environ->shouldUpdateMouse) {
        h2co3_environ->GLFW_invoke_CursorPos(window, floor(h2co3_environ->cursorX),
                                             floor(h2co3_environ->cursorY));
    }

    size_t index = h2co3_environ->outEventIndex;
    size_t targetIndex = h2co3_environ->outTargetIndex;

    while (targetIndex != index) {
        GLFWInputEvent event = h2co3_environ->events[index];
        switch (event.type) {
            case EVENT_TYPE_CHAR:
                if(h2co3_environ->GLFW_invoke_Char) h2co3_environ->GLFW_invoke_Char(window, event.i1);
                break;
            case EVENT_TYPE_CHAR_MODS:
                if(h2co3_environ->GLFW_invoke_CharMods) h2co3_environ->GLFW_invoke_CharMods(window, event.i1, event.i2);
                break;
            case EVENT_TYPE_KEY:
                if(h2co3_environ->GLFW_invoke_Key) h2co3_environ->GLFW_invoke_Key(window, event.i1, event.i2, event.i3, event.i4);
                break;
            case EVENT_TYPE_MOUSE_BUTTON:
                if(h2co3_environ->GLFW_invoke_MouseButton) h2co3_environ->GLFW_invoke_MouseButton(window, event.i1, event.i2, event.i3);
                break;
            case EVENT_TYPE_SCROLL:
                if(h2co3_environ->GLFW_invoke_Scroll) h2co3_environ->GLFW_invoke_Scroll(window, event.i1, event.i2);
                break;
            case EVENT_TYPE_FRAMEBUFFER_SIZE:
                handleFramebufferSizeJava(h2co3_environ->showingWindow, event.i1, event.i2);
                if(h2co3_environ->GLFW_invoke_FramebufferSize) h2co3_environ->GLFW_invoke_FramebufferSize(window, event.i1, event.i2);
                break;
            case EVENT_TYPE_WINDOW_SIZE:
                handleFramebufferSizeJava(h2co3_environ->showingWindow, event.i1, event.i2);
                if(h2co3_environ->GLFW_invoke_WindowSize) h2co3_environ->GLFW_invoke_WindowSize(window, event.i1, event.i2);
                break;
        }

        index++;
        if (index >= EVENT_WINDOW_SIZE)
            index -= EVENT_WINDOW_SIZE;
    }
}

/** Prepare the library for sending out callbacks to all windows */
void h2co3StartPumping() {
    size_t counter = atomic_load_explicit(&h2co3_environ->eventCounter, memory_order_acquire);
    size_t index = h2co3_environ->outEventIndex;

    unsigned targetIndex = index + counter;
    if (targetIndex >= EVENT_WINDOW_SIZE)
        targetIndex -= EVENT_WINDOW_SIZE;

    // Only accessed by one unique thread, no need for atomic store
    h2co3_environ->inEventCount = counter;
    h2co3_environ->outTargetIndex = targetIndex;

    //PumpEvents is called for every window, so this logic should be there in order to correctly distribute events to all windows.
    if ((h2co3_environ->cLastX != h2co3_environ->cursorX ||
         h2co3_environ->cLastY != h2co3_environ->cursorY) && h2co3_environ->GLFW_invoke_CursorPos) {
        h2co3_environ->cLastX = h2co3_environ->cursorX;
        h2co3_environ->cLastY = h2co3_environ->cursorY;
        h2co3_environ->shouldUpdateMouse = true;
    }
}

/** Prepare the library for the next round of new events */
void h2co3StopPumping() {
    h2co3_environ->outEventIndex = h2co3_environ->outTargetIndex;

    // New events may have arrived while pumping, so remove only the difference before the start and end of execution
    atomic_fetch_sub_explicit(&h2co3_environ->eventCounter, h2co3_environ->inEventCount, memory_order_acquire);
    // Make sure the next frame won't send mouse updates if it's unnecessary
    h2co3_environ->shouldUpdateMouse = false;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_GLFW_nglfwGetCursorPos(JNIEnv *env, __attribute__((unused)) jclass clazz, __attribute__((unused)) jlong window, jobject xpos,
                                          jobject ypos) {
    *(double*)(*env)->GetDirectBufferAddress(env, xpos) = h2co3_environ->cursorX;
    *(double*)(*env)->GetDirectBufferAddress(env, ypos) = h2co3_environ->cursorY;
}

JNIEXPORT void JNICALL JavaCritical_org_lwjgl_glfw_GLFW_nglfwGetCursorPosA(__attribute__((unused)) jlong window, jint lengthx, jdouble* xpos, jint lengthy, jdouble* ypos) {
    *xpos = h2co3_environ->cursorX;
    *ypos = h2co3_environ->cursorY;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_GLFW_nglfwGetCursorPosA(JNIEnv *env, __attribute__((unused)) jclass clazz, __attribute__((unused)) jlong window,
                                            jdoubleArray xpos, jdoubleArray ypos) {
    (*env)->SetDoubleArrayRegion(env, xpos, 0,1, &h2co3_environ->cursorX);
    (*env)->SetDoubleArrayRegion(env, ypos, 0,1, &h2co3_environ->cursorY);
}

JNIEXPORT void JNICALL JavaCritical_org_lwjgl_glfw_GLFW_glfwSetCursorPos(__attribute__((unused)) jlong window, jdouble xpos,
                                                                         jdouble ypos) {
    h2co3_environ->cLastX = h2co3_environ->cursorX = xpos;
    h2co3_environ->cLastY = h2co3_environ->cursorY = ypos;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_GLFW_glfwSetCursorPos(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz, __attribute__((unused)) jlong window, jdouble xpos,
                                          jdouble ypos) {
    JavaCritical_org_lwjgl_glfw_GLFW_glfwSetCursorPos(window, xpos, ypos);
}



void sendData(int type, int i1, int i2, int i3, int i4) {
    GLFWInputEvent *event = &h2co3_environ->events[h2co3_environ->inEventIndex];
    event->type = type;
    event->i1 = i1;
    event->i2 = i2;
    event->i3 = i3;
    event->i4 = i4;

    if (++h2co3_environ->inEventIndex >= EVENT_WINDOW_SIZE)
        h2co3_environ->inEventIndex -= EVENT_WINDOW_SIZE;

    atomic_fetch_add_explicit(&h2co3_environ->eventCounter, 1, memory_order_acquire);
}

/**
 * Hooked version of java.lang.UNIXProcess.forkAndExec()
 * which is used to handle the "open" command.
 */
jint
hooked_ProcessImpl_forkAndExec(JNIEnv *env, jobject process, jint mode, jbyteArray helperpath, jbyteArray prog, jbyteArray argBlock, jint argc, jbyteArray envBlock, jint envc, jbyteArray dir, jintArray std_fds, jboolean redirectErrorStream) {
    char *pProg = (char *)((*env)->GetByteArrayElements(env, prog, NULL));

    // Here we only handle the "xdg-open" command
    if (strcmp(basename(pProg), "xdg-open") != 0) {
        (*env)->ReleaseByteArrayElements(env, prog, (jbyte *)pProg, 0);
        return orig_ProcessImpl_forkAndExec(env, process, mode, helperpath, prog, argBlock, argc, envBlock, envc, dir, std_fds, redirectErrorStream);
    }
    (*env)->ReleaseByteArrayElements(env, prog, (jbyte *)pProg, 0);

    Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard(env, NULL, /* CLIPBOARD_OPEN */ 2002, argBlock);
    return 0;
}

void hookExec() {
    jclass cls;
    orig_ProcessImpl_forkAndExec = dlsym(RTLD_DEFAULT, "Java_java_lang_UNIXProcess_forkAndExec");
    if (!orig_ProcessImpl_forkAndExec) {
        orig_ProcessImpl_forkAndExec = dlsym(RTLD_DEFAULT, "Java_java_lang_ProcessImpl_forkAndExec");
        cls = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->FindClass(h2co3_environ->runtimeJNIEnvPtr_JRE, "java/lang/ProcessImpl");
    } else {
        cls = (*h2co3_environ->runtimeJNIEnvPtr_JRE)->FindClass(h2co3_environ->runtimeJNIEnvPtr_JRE, "java/lang/UNIXProcess");
    }
    JNINativeMethod methods[] = {
        {"forkAndExec", "(I[B[B[BI[BI[B[IZ)I", (void *)&hooked_ProcessImpl_forkAndExec}
    };
    (*h2co3_environ->runtimeJNIEnvPtr_JRE)->RegisterNatives(h2co3_environ->runtimeJNIEnvPtr_JRE, cls, methods, 1);
    printf("Registered forkAndExec\n");
}

/**
 * This function is meant as a substitute for SharedLibraryUtil.getLibraryPath() that just returns 0
 * (thus making the parent Java function return null). This is done to avoid using the LWJGL's default function,
 * which will hang the crappy EMUI linker by dlopen()ing inside of dl_iterate_phdr().
 * @return 0, to make the parent Java function return null immediately.
 * For reference: https://github.com/PojavLauncherTeam/lwjgl3/blob/fix_huawei_hang/modules/lwjgl/core/src/main/java/org/lwjgl/system/SharedLibraryUtil.java
 */
jint getLibraryPath_fix(__attribute__((unused)) JNIEnv *env,
                        __attribute__((unused)) jclass class,
                        __attribute__((unused)) jlong pLibAddress,
                        __attribute__((unused)) jlong sOutAddress,
                        __attribute__((unused)) jint bufSize){
    return 0;
}

/**
 * Install the linker hang mitigation that is meant to prevent linker hangs on old EMUI firmware.
 */
void installEMUIIteratorMititgation() {
    if(getenv("POJAV_EMUI_ITERATOR_MITIGATE") == NULL) return;
    __android_log_print(ANDROID_LOG_INFO, "EMUIIteratorFix", "Installing...");
    JNIEnv* env = h2co3_environ->runtimeJNIEnvPtr_JRE;
    jclass sharedLibraryUtil = (*env)->FindClass(env, "org/lwjgl/system/SharedLibraryUtil");
    if(sharedLibraryUtil == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, "EMUIIteratorFix", "Failed to find the target class");
        (*env)->ExceptionClear(env);
        return;
    }
    JNINativeMethod getLibraryPathMethod[] = {
            {"getLibraryPath", "(JJI)I", &getLibraryPath_fix}
    };
    if((*env)->RegisterNatives(env, sharedLibraryUtil, getLibraryPathMethod, 1) != 0) {
        __android_log_print(ANDROID_LOG_ERROR, "EMUIIteratorFix", "Failed to register the mitigation method");
        (*env)->ExceptionClear(env);
    }
}

void critical_set_stackqueue(jboolean use_input_stack_queue) {
    h2co3_environ->isUseStackQueueCall = (int) use_input_stack_queue;
}

void noncritical_set_stackqueue(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz, jboolean use_input_stack_queue) {
    critical_set_stackqueue(use_input_stack_queue);
}

jstring convertStringJVM(JNIEnv* srcEnv, JNIEnv* dstEnv, jstring srcStr) {
    if (srcStr == NULL) {
        return NULL;
    }

    const char* srcStrC = (*srcEnv)->GetStringUTFChars(srcEnv, srcStr, 0);
    jstring dstStr = (*dstEnv)->NewStringUTF(dstEnv, srcStrC);
    (*srcEnv)->ReleaseStringUTFChars(srcEnv, srcStr, srcStrC);
    return dstStr;
}

JNIEXPORT jstring JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard(JNIEnv* env, __attribute__((unused)) jclass clazz, jint action, jbyteArray copySrc) {
#ifdef DEBUG
    H2CO3LAUNCHER_INTERNAL_LOG("Debug: Clipboard access is going on\n", h2co3_environ->isUseStackQueueCall);
#endif

    JNIEnv *dalvikEnv;
    (*h2co3_environ->dalvikJavaVMPtr)->AttachCurrentThread(h2co3_environ->dalvikJavaVMPtr, &dalvikEnv, NULL);
    assert(dalvikEnv != NULL);
    assert(h2co3_environ->bridgeClazz != NULL);
    
    H2CO3LAUNCHER_INTERNAL_LOG("Clipboard: Converting string\n");
    char *copySrcC;
    jstring copyDst = NULL;
    if (copySrc) {
        copySrcC = (char *)((*env)->GetByteArrayElements(env, copySrc, NULL));
        copyDst = (*dalvikEnv)->NewStringUTF(dalvikEnv, copySrcC);
    }

    H2CO3LAUNCHER_INTERNAL_LOG("Clipboard: Calling 2nd\n");
    jstring pasteDst = convertStringJVM(dalvikEnv, env, (jstring) (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, h2co3_environ->bridgeClazz, h2co3_environ->method_accessAndroidClipboard, action, copyDst));

    if (copySrc) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, copyDst);    
        (*env)->ReleaseByteArrayElements(env, copySrc, (jbyte *)copySrcC, 0);
    }
    (*h2co3_environ->dalvikJavaVMPtr)->DetachCurrentThread(h2co3_environ->dalvikJavaVMPtr);
    return pasteDst;
}

JNIEXPORT jboolean JNICALL JavaCritical_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(jboolean inputReady) {
#ifdef DEBUG
    H2CO3LAUNCHER_INTERNAL_LOG("Debug: Changing input state, isReady=%d, h2co3_environ->isUseStackQueueCall=%d\n", inputReady, h2co3_environ->isUseStackQueueCall);
#endif
    __android_log_print(ANDROID_LOG_INFO, "NativeInput", "Input ready: %i", inputReady);
    h2co3_environ->isInputReady = inputReady;
    return h2co3_environ->isUseStackQueueCall;
}

JNIEXPORT jboolean JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jboolean inputReady) {
    return JavaCritical_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady(inputReady);
}

JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetGrabbing(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jboolean grabbing) {
    JNIEnv *dalvikEnv;
    (*h2co3_environ->dalvikJavaVMPtr)->AttachCurrentThread(h2co3_environ->dalvikJavaVMPtr, &dalvikEnv, NULL);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, h2co3_environ->bridgeClazz, h2co3_environ->method_onGrabStateChanged, grabbing);
    (*h2co3_environ->dalvikJavaVMPtr)->DetachCurrentThread(h2co3_environ->dalvikJavaVMPtr);
    h2co3_environ->isGrabbing = grabbing;
}

jboolean critical_send_char(jchar codepoint) {
    if (h2co3_environ->GLFW_invoke_Char && h2co3_environ->isInputReady) {
        if (h2co3_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_CHAR, codepoint, 0, 0, 0);
        } else {
            h2co3_environ->GLFW_invoke_Char((void*) h2co3_environ->showingWindow, (unsigned int) codepoint);
        }
        return JNI_TRUE;
    }
    return JNI_FALSE;
}

jboolean noncritical_send_char(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jchar codepoint) {
    return critical_send_char(codepoint);
}

jboolean critical_send_char_mods(jchar codepoint, jint mods) {
    if (h2co3_environ->GLFW_invoke_CharMods && h2co3_environ->isInputReady) {
        if (h2co3_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_CHAR_MODS, (int) codepoint, mods, 0, 0);
        } else {
            h2co3_environ->GLFW_invoke_CharMods((void*) h2co3_environ->showingWindow, codepoint, mods);
        }
        return JNI_TRUE;
    }
    return JNI_FALSE;
}

jboolean noncritical_send_char_mods(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jchar codepoint, jint mods) {
    return critical_send_char_mods(codepoint, mods);
}
/*
JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSendCursorEnter(JNIEnv* env, jclass clazz, jint entered) {
    if (h2co3_environ->GLFW_invoke_CursorEnter && h2co3_environ->isInputReady) {
        h2co3_environ->GLFW_invoke_CursorEnter(h2co3_environ->showingWindow, entered);
    }
}
*/

void critical_send_cursor_pos(jfloat x, jfloat y) {
#ifdef DEBUG
    H2CO3LAUNCHER_INTERNAL_LOG("Sending cursor position \n");
#endif
    if (h2co3_environ->GLFW_invoke_CursorPos && h2co3_environ->isInputReady) {
#ifdef DEBUG
        H2CO3LAUNCHER_INTERNAL_LOG("h2co3_environ->GLFW_invoke_CursorPos && h2co3_environ->isInputReady \n");
#endif
        if (!h2co3_environ->isCursorEntered) {
            if (h2co3_environ->GLFW_invoke_CursorEnter) {
                h2co3_environ->isCursorEntered = true;
                if (h2co3_environ->isUseStackQueueCall) {
                    sendData(EVENT_TYPE_CURSOR_ENTER, 1, 0, 0, 0);
                } else {
                    h2co3_environ->GLFW_invoke_CursorEnter((void*) h2co3_environ->showingWindow, 1);
                }
            } else if (h2co3_environ->isGrabbing) {
                // Some Minecraft versions does not use GLFWCursorEnterCallback
                // This is a smart check, as Minecraft will not in grab mode if already not.
                h2co3_environ->isCursorEntered = true;
            }
        }

        if (!h2co3_environ->isUseStackQueueCall) {
            h2co3_environ->GLFW_invoke_CursorPos((void*) h2co3_environ->showingWindow, (double) (x), (double) (y));
        } else {
            h2co3_environ->cursorX = x;
            h2co3_environ->cursorY = y;
        }
    }
}

void noncritical_send_cursor_pos(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz,  jfloat x, jfloat y) {
    critical_send_cursor_pos(x, y);
}
#define max(a,b) \
   ({ __typeof__ (a) _a = (a); \
       __typeof__ (b) _b = (b); \
     _a > _b ? _a : _b; })
void critical_send_key(jint key, jint scancode, jint action, jint mods) {
    if (h2co3_environ->GLFW_invoke_Key && h2co3_environ->isInputReady) {
        h2co3_environ->keyDownBuffer[max(0, key-31)] = (jbyte) action;
        if (h2co3_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_KEY, key, scancode, action, mods);
        } else {
            h2co3_environ->GLFW_invoke_Key((void*) h2co3_environ->showingWindow, key, scancode, action, mods);
        }
    }
}
void noncritical_send_key(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint key, jint scancode, jint action, jint mods) {
    critical_send_key(key, scancode, action, mods);
}

void critical_send_mouse_button(jint button, jint action, jint mods) {
    if (h2co3_environ->GLFW_invoke_MouseButton && h2co3_environ->isInputReady) {
        h2co3_environ->mouseDownBuffer[max(0, button)] = (jbyte) action;
        if (h2co3_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_MOUSE_BUTTON, button, action, mods, 0);
        } else {
            h2co3_environ->GLFW_invoke_MouseButton((void*) h2co3_environ->showingWindow, button, action, mods);
        }
    }
}

void noncritical_send_mouse_button(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint button, jint action, jint mods) {
    critical_send_mouse_button(button, action, mods);
}

void critical_send_screen_size(jint width, jint height) {
    h2co3_environ->savedWidth = width;
    h2co3_environ->savedHeight = height;
    if (h2co3_environ->isInputReady) {
        if (h2co3_environ->GLFW_invoke_FramebufferSize) {
            if (h2co3_environ->isUseStackQueueCall) {
                sendData(EVENT_TYPE_FRAMEBUFFER_SIZE, width, height, 0, 0);
            } else {
                h2co3_environ->GLFW_invoke_FramebufferSize((void*) h2co3_environ->showingWindow, width, height);
            }
        }

        if (h2co3_environ->GLFW_invoke_WindowSize) {
            if (h2co3_environ->isUseStackQueueCall) {
                sendData(EVENT_TYPE_WINDOW_SIZE, width, height, 0, 0);
            } else {
                h2co3_environ->GLFW_invoke_WindowSize((void*) h2co3_environ->showingWindow, width, height);
            }
        }
    }
}

void noncritical_send_screen_size(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint width, jint height) {
    critical_send_screen_size(width, height);
}

void critical_send_scroll(jdouble xoffset, jdouble yoffset) {
    if (h2co3_environ->GLFW_invoke_Scroll && h2co3_environ->isInputReady) {
        if (h2co3_environ->isUseStackQueueCall) {
            sendData(EVENT_TYPE_SCROLL, (int)xoffset, (int)yoffset, 0, 0);
        } else {
            h2co3_environ->GLFW_invoke_Scroll((void*) h2co3_environ->showingWindow, (double) xoffset, (double) yoffset);
        }
    }
}

void noncritical_send_scroll(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jdouble xoffset, jdouble yoffset) {
    critical_send_scroll(xoffset, yoffset);
}


JNIEXPORT void JNICALL Java_org_lwjgl_glfw_GLFW_nglfwSetShowingWindow(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jlong window) {
    h2co3_environ->showingWindow = (long) window;
}

JNIEXPORT void JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeSetWindowAttrib(__attribute__((unused)) JNIEnv* env, __attribute__((unused)) jclass clazz, jint attrib, jint value) {
    // Check for stack queue no longer necessary here as the JVM crash's origin is resolved
    if (!h2co3_environ->showingWindow) {
        // If the window is not shown, there is nothing to do yet.
        return;
    }

    // We cannot use h2co3_environ->runtimeJNIEnvPtr_JRE here because that environment is attached
    // on the thread that loaded libh2co3 (which is the thread that first references the GLFW class)
    // But this method is only called from the Android UI thread

    // Technically the better solution would be to have a permanently attached env pointer stored
    // in environ for the Android UI thread but this is the only place that uses it
    // (very rarely, only in lifecycle callbacks) so i dont care

    JavaVM* jvm = h2co3_environ->runtimeJavaVMPtr;
    JNIEnv *jvm_env = NULL;
    jint env_result = (*jvm)->GetEnv(jvm, (void**)&jvm_env, JNI_VERSION_1_4);
    if(env_result == JNI_EDETACHED) {
        env_result = (*jvm)->AttachCurrentThread(jvm, &jvm_env, NULL);
    }
    if(env_result != JNI_OK) {
        printf("input_bridge nativeSetWindowAttrib() JNI call failed: %i\n", env_result);
        return;
    }

    (*jvm_env)->CallStaticVoidMethod(
            jvm_env, h2co3_environ->vmGlfwClass,
            h2co3_environ->method_glftSetWindowAttrib,
            (jlong) h2co3_environ->showingWindow, attrib, value
    );

    // Attaching every time is annoying, so stick the attachment to the Android GUI thread around
}
const static JNINativeMethod critical_fcns[] = {
        {"nativeSetUseInputStackQueue", "(Z)V", critical_set_stackqueue},
        {"nativeSendChar", "(C)Z", critical_send_char},
        {"nativeSendCharMods", "(CI)Z", critical_send_char_mods},
        {"nativeSendKey", "(IIII)V", critical_send_key},
        {"nativeSendCursorPos", "(FF)V", critical_send_cursor_pos},
        {"nativeSendMouseButton", "(III)V", critical_send_mouse_button},
        {"nativeSendScroll", "(DD)V", critical_send_scroll},
        {"nativeSendScreenSize", "(II)V", critical_send_screen_size}
};

const static JNINativeMethod noncritical_fcns[] = {
        {"nativeSetUseInputStackQueue", "(Z)V", noncritical_set_stackqueue},
        {"nativeSendChar", "(C)Z", noncritical_send_char},
        {"nativeSendCharMods", "(CI)Z", noncritical_send_char_mods},
        {"nativeSendKey", "(IIII)V", noncritical_send_key},
        {"nativeSendCursorPos", "(FF)V", noncritical_send_cursor_pos},
        {"nativeSendMouseButton", "(III)V", noncritical_send_mouse_button},
        {"nativeSendScroll", "(DD)V", noncritical_send_scroll},
        {"nativeSendScreenSize", "(II)V", noncritical_send_screen_size}
};


static bool criticalNativeAvailable;

void dvm_testCriticalNative(void* arg0, void* arg1, void* arg2, void* arg3) {
    if(arg0 != 0 && arg2 == 0 && arg3 == 0) {
        criticalNativeAvailable = false;
    }else if (arg0 == 0 && arg1 == 0){
        criticalNativeAvailable = true;
    }else {
        criticalNativeAvailable = false; // just to be safe
    }
}

static bool tryCriticalNative(JNIEnv *env) {
    static const JNINativeMethod testJNIMethod[] = {
            { "testCriticalNative", "(II)V", dvm_testCriticalNative}
    };
    jclass criticalNativeTest = (*env)->FindClass(env, "org/koishi/launcher/h2co3launcher/CriticalNativeTest");
    if(criticalNativeTest == NULL) {
        (*env)->ExceptionClear(env);
        return false;
    }
    jmethodID criticalNativeTestMethod = (*env)->GetStaticMethodID(env, criticalNativeTest, "invokeTest", "()V");
    (*env)->RegisterNatives(env, criticalNativeTest, testJNIMethod, 1);
    (*env)->CallStaticVoidMethod(env, criticalNativeTest, criticalNativeTestMethod);
    (*env)->UnregisterNatives(env, criticalNativeTest);
    return criticalNativeAvailable;
}

static void registerFunctions(JNIEnv *env) {
    bool use_critical_cc = tryCriticalNative(env);
    jclass bridge_class = (*env)->FindClass(env, "org/lwjgl/glfw/CallbackBridge");
    if(use_critical_cc) {
        __android_log_print(ANDROID_LOG_INFO, "h2co3", "CriticalNative is available. Enjoy the 4.6x times faster input!");
    }else{
        __android_log_print(ANDROID_LOG_INFO, "h2co3", "CriticalNative is not available. Upgrade, maybe?");
    }
    (*env)->RegisterNatives(env,
                            bridge_class,
                            use_critical_cc ? critical_fcns : noncritical_fcns,
                            sizeof(critical_fcns)/sizeof(critical_fcns[0]));
}

/* ---- LWJGL 3.4 compatibility engine JNI ----
 * The LWJGL 3.4.1 shim calls these when present. Gamepad buffers stay zeroed
 * until the launcher feeds real controller state; SDL lifecycle notifications
 * are accepted as a no-op. */

static uint8_t h2co3_gamepad_buttons[15];
static float h2co3_gamepad_axes[6];
static uint32_t h2co3_gamepad_state_stub;

JNIEXPORT jlong JNICALL
Java_org_lwjgl_glfw_GLFW_internalGetGamepadDataPointer(JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jlong) (intptr_t) &h2co3_gamepad_state_stub;
}

JNIEXPORT jboolean JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeEnableGamepadDirectInput(JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return JNI_TRUE;
}

JNIEXPORT jobject JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadButtonBuffer(JNIEnv *env, jclass clazz) {
    (void) clazz;
    return (*env)->NewDirectByteBuffer(env, h2co3_gamepad_buttons, (jlong) sizeof(h2co3_gamepad_buttons));
}

JNIEXPORT jobject JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeCreateGamepadAxisBuffer(JNIEnv *env, jclass clazz) {
    (void) clazz;
    return (*env)->NewDirectByteBuffer(env, h2co3_gamepad_axes, (jlong) sizeof(h2co3_gamepad_axes));
}

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeSendData(JNIEnv *env, jclass clazz, jboolean isAndroid, jint type, jstring data) {
    (void) env; (void) clazz; (void) isAndroid; (void) type; (void) data;
}

typedef bool (*sdlPushEvent_t)(void *event);
typedef uint32_t (*sdlGetWindowID_t)(void *window);

#define SDL_TEXT_BUFFER_COUNT 256
static char *sdlTextBuffers[SDL_TEXT_BUFFER_COUNT];
static size_t sdlTextBufferIndex = 0;

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeInjectSdlText(JNIEnv *env, jclass clazz, jbyteArray utf8) {
    (void) clazz;
    if (utf8 == NULL) return;
    jsize length = (*env)->GetArrayLength(env, utf8);
    if (length <= 0) return;
    if (length > 65535) length = 65535;
    void *sdl = dlopen("libSDL3.so", RTLD_NOW);
    if (sdl == NULL) return;
    sdlPushEvent_t pushEvent = (sdlPushEvent_t) dlsym(sdl, "SDL_PushEvent");
    sdlGetWindowID_t getWindowID = (sdlGetWindowID_t) dlsym(sdl, "SDL_GetWindowID");
    if (pushEvent == NULL || getWindowID == NULL) return;
    struct SDL_Window *window = sdlHookGetPrimaryWindow();
    if (window == NULL) return;

    // SDL_PushEvent only copies the event struct; text must outlive asynchronous SDL_PollEvent on the render thread.
    char *text = (char *) malloc((size_t) length + 1);
    if (text == NULL) return;
    (*env)->GetByteArrayRegion(env, utf8, 0, length, (jbyte *) text);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        free(text);
        return;
    }
    text[length] = '\0';

    if (sdlTextBuffers[sdlTextBufferIndex] != NULL) {
        free(sdlTextBuffers[sdlTextBufferIndex]);
    }
    sdlTextBuffers[sdlTextBufferIndex] = text;
    sdlTextBufferIndex = (sdlTextBufferIndex + 1) % SDL_TEXT_BUFFER_COUNT;

    uint64_t event[32];
    memset(event, 0, sizeof(event));
    uint32_t *u32 = (uint32_t *) event;
    u32[0] = 771u; // SDL_EVENT_TEXT_INPUT
    u32[4] = (uint32_t) getWindowID(window); // windowID at offset 16
    uint64_t *textField = (uint64_t *) ((uint8_t *) event + 24);
    *textField = (uint64_t) (uintptr_t) text;
    pushEvent((void *) event);
}

void h2co3_request_sdl_ime(bool show) {
    JavaVM *vm = h2co3_environ->dalvikJavaVMPtr;
    if (vm == NULL || h2co3_environ->bridgeClazz == NULL) return;
    jmethodID mid = show ? method_startSdlIme : method_stopSdlIme;
    if (mid == NULL) return;
    JNIEnv *env = NULL;
    if ((*vm)->GetEnv(vm, (void **) &env, JNI_VERSION_1_4) != JNI_OK || env == NULL) {
        if ((*vm)->AttachCurrentThread(vm, (JNIEnv **) &env, NULL) != JNI_OK || env == NULL) return;
    }
    (*env)->CallStaticVoidMethod(env, h2co3_environ->bridgeClazz, mid);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

bool h2co3_notify_launcher(JNIEnv *dvm_env, int type, int actions[], int len) {
    if (dvm_env == NULL || method_notifyLauncher == NULL || h2co3_environ->bridgeClazz == NULL) {
        return false;
    }
    jintArray actionArray = (*dvm_env)->NewIntArray(dvm_env, len);
    if (actionArray == NULL) {
        return false;
    }
    if (len > 0) {
        (*dvm_env)->SetIntArrayRegion(dvm_env, actionArray, 0, len, (const jint *) actions);
    }
    jboolean result = (*dvm_env)->CallStaticBooleanMethod(dvm_env, h2co3_environ->bridgeClazz,
                                                          method_notifyLauncher, type, actionArray);
    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        (*dvm_env)->ExceptionDescribe(dvm_env);
        (*dvm_env)->ExceptionClear(dvm_env);
        result = JNI_FALSE;
    }
    (*dvm_env)->DeleteLocalRef(dvm_env, actionArray);
    return result == JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_org_lwjgl_glfw_CallbackBridge_nativeNotifyLauncher(JNIEnv *env, jclass clazz, jint type, jintArray action) {
    (void) clazz;
    JavaVM *vm = h2co3_environ->dalvikJavaVMPtr;
    if (vm == NULL || method_notifyLauncher == NULL || h2co3_environ->bridgeClazz == NULL) {
        return JNI_FALSE;
    }
    JNIEnv *dvm_env = NULL;
    if ((*vm)->GetEnv(vm, (void **) &dvm_env, JNI_VERSION_1_4) != JNI_OK || dvm_env == NULL) {
        if ((*vm)->AttachCurrentThread(vm, (JNIEnv **) &dvm_env, NULL) != JNI_OK || dvm_env == NULL) {
            return JNI_FALSE;
        }
    }
    jsize len = action == NULL ? 0 : (*env)->GetArrayLength(env, action);
    jintArray d_action = (*dvm_env)->NewIntArray(dvm_env, len);
    if (d_action == NULL) {
        return JNI_FALSE;
    }
    if (len > 0) {
        jint *values = (jint *) malloc((size_t) len * sizeof(jint));
        if (values == NULL) {
            (*dvm_env)->DeleteLocalRef(dvm_env, d_action);
            return JNI_FALSE;
        }
        (*env)->GetIntArrayRegion(env, action, 0, len, values);
        (*dvm_env)->SetIntArrayRegion(dvm_env, d_action, 0, len, values);
        free(values);
    }
    jboolean result = (*dvm_env)->CallStaticBooleanMethod(dvm_env, h2co3_environ->bridgeClazz,
                                                          method_notifyLauncher, type, d_action);
    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        (*dvm_env)->ExceptionDescribe(dvm_env);
        (*dvm_env)->ExceptionClear(dvm_env);
        result = JNI_FALSE;
    }
    (*dvm_env)->DeleteLocalRef(dvm_env, d_action);
    return result;
}

JNIEXPORT void JNICALL
Java_org_koishi_launcher_h2co3_sdl_SdlBridge_initializeControllerSubsystems(JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    typedef int (*SDL_Init_Func)(unsigned int flags);
    void *handle = dlopen("libSDL3.so", RTLD_NOW);
    if (handle == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3-SDL", "initializeControllerSubsystems: libSDL3.so dlopen failed");
        return;
    }
    SDL_Init_Func SDL_Init = (SDL_Init_Func) dlsym(handle, "SDL_Init");
    if (SDL_Init == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, "H2CO3-SDL", "initializeControllerSubsystems: SDL_Init not found");
        return;
    }
    SDL_Init(0x2000u | 0x200u | 0x4000u);
    __android_log_print(ANDROID_LOG_INFO, "H2CO3-SDL", "initializeControllerSubsystems: SDL controller subsystems initialized");
}

typedef struct SDL_Window SDL_Window;
typedef uint32_t SDL_PropertiesID;
typedef void (*SDL_MainThreadCallback)(void *userdata);
typedef bool (*sdlStartTextInput_t)(SDL_Window *, SDL_PropertiesID);
typedef bool (*sdlStopTextInput_t)(SDL_Window *);
typedef bool (*sdlRunOnMainThread_t)(SDL_MainThreadCallback, void *, bool);

extern bool h2co3_sdl_text_input_start_real(void);
extern bool h2co3_sdl_text_input_stop_real(void);
extern bool h2co3_sdl_text_input_active_real(void);

static void sdlTextInputMainThreadCallback(void *userdata) {
    (void) userdata;
    // The native SDL Android text backend crashes in this embedded JVM; text input is served by SdlImeController.
}

JNIEXPORT jboolean JNICALL
Java_org_koishi_launcher_h2co3_sdl_SdlBridge_isSdlRenderActive(JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return sdlHookGetPrimaryWindow() != NULL ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_org_koishi_launcher_h2co3_sdl_SdlBridge_setNativeTextInputActive(JNIEnv *env, jclass clazz, jboolean active) {
    (void) env; (void) clazz;
    if (sdlHookGetPrimaryWindow() == NULL) {
        return JNI_FALSE;
    }
    void *handle = dlopen("libSDL3.so", RTLD_NOW);
    if (handle == NULL) return JNI_FALSE;
    sdlRunOnMainThread_t runOnMain = (sdlRunOnMainThread_t) dlsym(handle, "SDL_RunOnMainThread");
    if (runOnMain == NULL) return JNI_FALSE;
    bool result = runOnMain(sdlTextInputMainThreadCallback, (void *) (intptr_t) (active ? 1 : 0), JNI_FALSE);
    return result ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_org_koishi_launcher_h2co3_sdl_SdlBridge_isNativeTextInputActive(JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    if (sdlHookGetPrimaryWindow() == NULL) return JNI_FALSE;
    return h2co3_sdl_text_input_active_real() ? JNI_TRUE : JNI_FALSE;
}
