//
// H2CO3 适配：FCL 的 getProcAddress() 定义在 ctxbridges/egl_loader.c（pojavexec 导出）；
// H2CO3 对应的库是 h2co3（h2co3/runtime/ctxbridges/egl_loader.c），它提供同名的
// eglGetProcAddress_p 与 dlsym_EGL()，但没有 getProcAddress()。
// 本文件按 FCL 原实现（FCL/src/main/jni/ctxbridges/egl_loader.c:104-110）为
// libglxshim.so 提供该转发入口，不改动 FCL glxshim.c。
// 来源：FCL-Team/FoldCraftLauncher main @ 37b9b1a9e50e21b5442c512d3578d0f9c2981f5f
//
#include "../../ctxbridges/egl_loader.h"

void *getProcAddress(const char *procname) {
    // SDL 路径不经过 pojavInitOpenGL，首次调用时补齐 EGL 符号解析
    if (eglGetProcAddress_p == NULL && !dlsym_EGL()) return NULL;
    return eglGetProcAddress_p(procname);
}
