//
// 适配头：FCL 的 driver_helper/glxshim/glxshim.c 以 ../../ctxbridges/egl_loader.h
// 引入 getProcAddress() 声明；H2CO3 的 EGL 加载器位于 h2co3/runtime/ctxbridges/egl_loader.h。
// 这里仅做 include 转发并补充 getProcAddress 声明，不修改 FCL glxshim.c 的任何逻辑。
// 来源：FCL-Team/FoldCraftLauncher main @ 37b9b1a9e50e21b5442c512d3578d0f9c2981f5f
//       (FCL/src/main/jni/ctxbridges/egl_loader.h:43)
//
#ifndef H2CO3_CTXBRIDGES_EGL_LOADER_ADAPTER_H
#define H2CO3_CTXBRIDGES_EGL_LOADER_ADAPTER_H

#include "../h2co3/runtime/ctxbridges/egl_loader.h"

#ifdef __cplusplus
extern "C" {
#endif

void *getProcAddress(const char *procname);

#ifdef __cplusplus
}
#endif

#endif // H2CO3_CTXBRIDGES_EGL_LOADER_ADAPTER_H
