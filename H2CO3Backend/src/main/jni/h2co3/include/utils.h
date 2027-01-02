//
// Created by mio on 2024/8/22.
//

#ifndef H2CO3_LAUNCHER_UTILS_H
#define H2CO3_LAUNCHER_UTILS_H

#include <jni.h>

#define CLIPBOARD_OPEN 2002

void printVulkanInfo(void*);

void h2co3_runtime_installExecHook(JNIEnv *env);

JNIEXPORT jstring JNICALL Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard(JNIEnv* env, jclass clazz, jint action, jbyteArray copySrc);

#endif //H2CO3_LAUNCHER_UTILS_H
