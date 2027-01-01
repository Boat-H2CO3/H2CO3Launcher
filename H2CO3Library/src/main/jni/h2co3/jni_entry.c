#include <jni.h>

/* 原 h2co3_launcher_bridge.c 的 JNI_OnLoad 主体，负责 h2co3Launcher 环境初始化 */
extern jint h2co3_launcher_onload(JavaVM *vm);
/* 原 input_bridge_v3.c 的 JNI_OnLoad 主体，负责 CallbackBridge/Dalvik 与 guest JVM 初始化 */
extern jint h2co3_runtime_onload(JavaVM *vm);

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void) reserved;
    h2co3_launcher_onload(vm);
    return h2co3_runtime_onload(vm);
}
