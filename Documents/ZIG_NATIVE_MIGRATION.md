# H2CO3Launcher Native 层 Zig 迁移与补全方案

> 目标工具链：Zig **0.17.1**（本机已安装，要求 `minimum_zig_version = "0.17.1"`）+ Android NDK sysroot（`minSdk = 26`）+ Gradle 8.14.5 / AGP 8.10.0。
>
> 约束顺序：本文档先行给出完整迁移方案，随后按方案实施代码替换与功能补全。

---

## 1. 现状盘点与范围边界

### 1.1 纳入迁移的源码

仓库中所有 C/C++ 源码都位于 `H2CO3Library/src/main/jni`（共 37 个 `.c`、1 个 `.cpp`、32 个 `.h`，以及 `Android.mk`、`Application.mk`），其他 Gradle 模块没有 C/C++ 源码。当前 ndk-build 产出 8 个项目自有共享库：

| 产物 `.so` | 当前来源 | 外部契约要点 |
|---|---|---|
| `libh2co3_launcher.so` | `h2co3_launcher/` 4 个 `.c` | 导出变量 `h2co3Launcher`、C 桥函数（事件/窗口/剪贴板/光标/注入回调）、`nominal_exit`、`printVulkanInfo`、12 个 `H2CO3LauncherBridge` JNI、`JNI_OnLoad`；链接 `bytehook` |
| `libglfw.so` | `glfw/` 15 个 `.c` | H2CO3 后端 GLFW；供 LWJGL-H2CO3 `dlsym("glfw*")` 的完整 C ABI、`glfwGetEGL*`, OSMesa 辅助函数、`maybe_load_vulkan`、`Java_org_lwjgl_vulkan_VK_getVulkanDriverHandle`、`JNI_OnLoad` |
| `libdriver_helper.so` | `driver_helper/` 2 个 `.c` | `linker_ns_load`、`linker_ns_dlopen`、`linker_ns_dlopen_unique`、`patch_elf_soname`，以及 Adreno/Turnip 辅助导出 |
| `liblinkerhook.so` | `linkerhook.cpp` + `linkerns.c` | 纯符号插桩（无 JNI）：`linker_hook_set_handles`、`set_handles`、`android_dlopen_ext`、`dlopen_ext`、`android_load_sphal_library`、`load_sphal_library`、`atrace_get_enabled_tags`、`hook_atrace_get_enabled_tags`；需要进入 namespace 全局符号组 |
| `libawt_headless.so` | 零源文件占位 | 保留同名 `.so` 作为 `libawt_xawt.so` 的 `DT_NEEDED` 目标；不抢占 JRE 自带真库（Java 先 `dlopen` JRE 内真 `libawt_headless.so`） |
| `libawt_xawt.so` | `awt_xawt/xawt_fake.c` | 精确导出 34 个 AWT/UNIXToolkit JNI 符号；`DT_NEEDED libawt_headless.so`；Java 在运行时把它复制覆盖到 JRE 目录 |
| `libpojavexec_awt.so` | `awt/awt_bridge.c` | 双 VM（Dalvik ↔ 内嵌 JRE）Cacio AWT 屏幕帧/输入/剪贴板/窗口/URL 桥；导出 5 个 `H2CO3LauncherBridge` JNI + Cacio/桌面 JNI + `JNI_OnLoad` |
| `libpojavexec.so` | `pojav/` 13 个 `.c` | Pojav 后端：13 个 `pojav*` 动态入口 + `load_vulkan`/`maybe_load_vulkan`、双 VM 输入桥（`RegisterNatives` 8 个输入方法 + 关键方法 `Java_*`/`JavaCritical_*`）、LWJGL `ndlopen` hook、`forkAndExec` hook、EMUI mitigation、`CriticalNative` 探测、`VMLauncher.launchJVM`（`JLI_Launch`）、GL4ES `RendererInit` JNI、VirGL、JVM 退出/崩溃兜底 |

### 1.2 明确不重写、不删除的外部依赖

- **`H2CO3Library/src/main/jniLibs/<abi>` 下 81 个已跟踪预编译 `.so` 全部保留不动**（`liblwjgl.so`、`liblwjgl_opengl.so`、OpenAL、OSMesa、gl4es、ANGLE、Turnip `libvulkan_freedreno.so`、VirGL server、vgpu、stb、sqlitejdbc、unpack200 等）。已核对它们没有任何未定义符号反向依赖我们 8 个 `.so` 的内部符号。
- **`com.bytedance:bytehook:1.0.10`（预编译 AAR）保留**。退出捕获只使用 ByteHook 的 C API，本项目不再用 C++ 编译器链接或编译任何 C++ 源码。
- Java 层整体保持双后端与双 VM 架构（`H2CO3LauncherBridge.BACKEND_IS_H2CO3` 选择 `libglfw` 或 `libpojavexec`）。只对与 native ABI 直接冲突的 Java 小契约做最小修正（如 `LWJGL-POJAV GLFW.java` 的按键缓冲越界与计时器量纲 FIXME），并把改动逐条列出。
- 刻意设计的兼容桩保留并写清注释，不盲目“改成真实现”：
  - `xawt_fake` 中 23 个 `initIDs` 与 UNIXToolkit GTK 探测恒 `JNI_FALSE`：Cacio 是纯 Java peer，返回 `FALSE` 是为了阻止 Java 加载 GTK。
  - `Java_java_awt_AWTEvent_nativeSetSource`：已用 `javap -c` 核对 `AWTEvent.setSource`，Java 在调用该 native 方法**之前**已经写好了 `source` 字段，native 方法参数是 `ComponentPeer`（用于原生 peer 通知），headless 下安全 no-op 是正确语义，只去掉误导性的 `// Maybe implement this?` 注释并写明原因。
  - `SharedLibraryUtil.getLibraryPath` EMUI 修复恒返回 0：仅在设置 `POJAV_EMUI_ITERATOR_MITIGATE` 时注册，用于避免华为 linker 在 `dl_iterate_phdr` 内 `dlopen` 死锁。
  - `glfwGetPlatform()` 保留返回 `GLFW_PLATFORM_X11`（Minecraft/LWJGL 3.3 的窗口输入分支依赖非零已知平台），但补齐 `GLFWNativeX11` 的 6 个 `apiGetFunctionAddress` 导出符号为安全返回 0/NULL 的函数，避免类初始化因 required function 缺失而抛 `NullPointerException`；同时实现真正缺失的 `glfwGetEGLConfig`。

---

## 2. 基线审计发现的问题（迁移时必须修复，不做原样 bug 复刻）

### 2.1 构建与链接层面

1. **NDK 28+ 编译失败**：项目 `build.gradle` 锁定 `ndkVersion '27.0.12077973'`，本机只有 NDK 30；`nsbypass.c` 的 `find_branch_label()` 在所有 ABI 下无条件使用 `PAGE_SIZE`（NDK 28+ 移除该宏），导致 `libdriver_helper.so` 在所有 ABI 编译失败并连带阻断依赖它的 `libglfw.so`、`libpojavexec.so`。迁移到 Zig 后页大小用 `sysconf(_SC_PAGESIZE)`（兼容 4K/16K 内核页）。
2. **基线语义未定义符号/错链**：`pojav/virgl.c:34` 传入 `OSMesaMakeCurrent` 的缓冲区参数写的是 `setbuffer` —— 这是 libc 的 stdio 函数名（`setbuffer@LIBC`），它会把渲染像素写进 libc 代码段或立刻触发段错误。通过给每个 Zig 目标开启 `-z defs` 并改用真实分配的像素缓冲区根除。
3. **陈旧配置与大小写失配**：`vulkan.c` 检查 `_GLFW_H2CO3LAUNCHER`（全大写），配置头是 `_GLFW_H2CO3Launcher` 且未被包含，导致 Vulkan loader 去 `dlopen("libvulkan.so.1")`（Android 只有 `libvulkan.so`），且 `VK_KHR_android_surface` 分支永不生效。
4. **`env_init` 全局构造函数跨库同名**：`libh2co3_launcher` 与 `libpojavexec` 都导出名为 `env_init` 的 constructor，存在符号插桩/串扰风险。Zig 版改为私有（非导出）`.init_array` 构造函数，不导出 `env_init`。

### 2.2 Turnip / linker namespace / linkerhook

- 两套并行的 Turnip 加载代码：`driver_helper.c` 找 `linker_hook_set_handles`（正确），而 `egl_bridge.c` 本地 `load_turnip_vulkan` 找旧符号 `app__pojav_linkerhook_pass_handles`（本库根本没导出）→ Pojav 分支永远失败回退系统 Vulkan。统一收敛为 `libdriver_helper.so` 一份实现，供 `libglfw` 与 `libpojavexec` 共同调用，并删除重复实现。
- `egl_bridge.c` 重复导出 `checkAdrenoGraphics`（与 `driver_helper` 同名）；`loadTurnipVulkan` 顶层声明与内部 `load_turnip_vulkan` 命名不一致。
- `nsbypass`：
  - `find_branch_label` 无扫描边界、只认 `BL` 不认尾调用 `B`、26 位偏移不做有符号扩展；对代码段 `mprotect(..., PROT_READ|PROT_WRITE|PROT_EXEC)` 既未页对齐（EINVAL）也触发 Android W^X/SELinux `execmod` 拒绝。改为先 dlsym/受限地址范围解码，扫描限定在可执行映射范围内，支持 `B`/`BL` 及常见 PLT 跳板（ADRP+LDR+BR），失败安全返回 false 走系统 Vulkan，不崩溃。
  - `linker_ns_load` 不检查 `driver_namespace` 是否为 NULL 就调用 `android_link_namespaces`。
  - `linker_ns_dlopen` 在 `driver_namespace == NULL` 时仍传 `ANDROID_DLEXT_USE_NAMESPACE`，改为显式判空。
  - `linker_ns_dlopen_unique`：`patch_id` 从不自增（永远写 `000` 到固定 `0_p.so`）；`mmap` 用 `!target` 判断（MAP_FAILED 是 `-1`）；`patch_elf_soname` 内 `close(realfd)` 后调用方又 `close`（double-close，可能误关刚复用的 fd）；`patch_fd` 泄漏；单次 `read` 未处理短读/EINTR；未校验 ELF magic/shoff/strtab 边界、字符串长度直接覆写；临时文件不清理；未加 `O_CLOEXEC`。Zig 重写全部修正：原子自增 8 位 hex SONAME 前缀（长度保持且不越界）、`O_CREAT|O_EXCL|O_CLOEXEC` 后立即 `unlink`（通过 `/proc/self/fd` + `ANDROID_DLEXT_USE_LIBRARY_FD` + `ANDROID_DLEXT_FORCE_LOAD` 加载）、`pread` 循环读满、`MAP_FAILED` 正确判断、完整 ELF 边界校验、`real_fd/patch_fd` 单次关闭、`munmap` 全路径释放、非零/空名安全处理。
- `checkAdrenoGraphics`：固定 `EGL_CONTEXT_CLIENT_VERSION=3`（ES2-only 设备失败）；直接改调用线程 EGL 上下文为检测上下文且不恢复原上下文/surface（把游戏/调用者 GL 状态弄丢）；`eglMakeCurrent` 失败后继续 `glGetString`；`eglTerminate` 可能波及其他线程；`strcmp(vendor,...)` NULL 保护不全。改为：动态加载系统 `libEGL.so`/`libGLESv2.so`，保存调用线程 `eglGetCurrentContext`/`eglGetCurrentSurface`(READ/DRAW) 与 `eglQueryAPI`，ES3 失败回退 ES2 context，恢复调用者原 EGL 绑定与 API，不强制 terminate 共享 display，并校验 Turnip 驱动库是否存在可加载（而非只写 TODO）。
- `liblinkerhook`：`strstr(filename,...)` 未判空；`load_sphal_library` 找不到 exported namespace 时仍传 `USE_NAMESPACE` + NULL；`get_exported_namespace_impl` 未判空。Zig 版全部加空值回退（回退到普通 `dlopen` 或 `extinfo=null`）。`driver_helper` 加载 `liblinkerhook.so` 使用 `RTLD_GLOBAL | RTLD_NOW`，使其进入该 namespace 全局符号组（替代原 Makefile 的 `-z global` 效果，避免 Zig 链接器缺少 `-z global` 字段的问题）。

### 2.3 `libh2co3_launcher.so`（启动器桥、事件、日志、退出）

- `pushEvent` 在互斥锁内 `EventQueue_add` 失败时直接 `return` 不释放锁 → 永久死锁；生产者持锁向可能已满的 pipe 做阻塞 `write` → 管道满死锁；`pipe`/`epoll` 未设 `O_NONBLOCK`/`FD_CLOEXEC`（fork 子进程继承读端导致 EOF 永不到达）；重复 `setEventPipe` 泄漏旧 fd 并重新 init 已使用的 mutex；`EventQueue.capacity` 初始化后从不设置/使用。
  - **修复**：互斥锁保护的动态队列（或固定大容量环形队列）与“仅作唤醒信号的非阻塞 `O_CLOEXEC` pipe + epoll”解耦：生产者先在锁内入队、解锁后再非阻塞写 1 字节（EAGAIN 忽略，因为已有字节代表有唤醒）；消费者 `PollEvent` 在队空时排空 pipe 残留字节。保证无锁内阻塞、无丢唤醒、可重复安全初始化、支持 `postEmptyEvent` 唤醒 `glfwWaitEvents`。
- `setH2CO3LauncherNativeWindow` 未判 `surface==null`/`ANativeWindow_fromSurface` 返回值就直接 `getWidth`；换 surface 不释放旧引用。改为先转换判空，交换全局指针后释放旧 `ANativeWindow` 引用并加锁保护读取。
- `redirectStdio`：`dup2` 用 `&&` 导致第一个成功后第二个 `stderr` 根本不执行；忽略 `path` 参数；`logFile = fdopen(写端)` 若未调用 `redirectStdio` 则所有 `H2CO3LAUNCHER_INTERNAL_LOG` 对 NULL `FILE*` `fprintf` 崩溃；日志线程 `read` 返回 0（EOF）时 `continue` 无休眠忙等占满 CPU；跨 chunk 切断 UTF-8 后按 C 字符串处理；`correctUtfBytes` 对截断的多字节序列向后越界读写；`path` 日志文件不落盘。
  - **修复**：所有 native 内部日志函数改为直接对写端 fd 做加锁 `write()`（未初始化时回退 `__android_log_print` 到 logcat，绝不空指针解引用）；`dup2` 两次分别执行再统一检查；`redirectStdio` 幂等清理旧资源、设置 `FD_CLOEXEC`（stdout/stderr 副本除外）、打开 `path`（追加写 `O_CREAT|O_WRONLY|O_APPEND|O_CLOEXEC`，创建失败不阻断重定向）由 logger 线程 tee 落盘；logger 线程按 `read > 0` 循环、`EINTR` 重试、EOF（0）正常退出并仅在自己 attach 的情况下 detach；维护跨 chunk 行缓冲，使用有边界的安全 UTF-8/Modified-UTF-8 清洗后经 UTF-16 `NewString` 生成 Java 字符串回调 `receiveLog`，`DeleteLocalRef` 清理。
- `dlopen` JNI 在 `return` 后才 `ReleaseStringUTFChars`（不可达）→ 每次调用泄漏 JNI 字符串缓冲。修复为先保存返回值、释放 UTF 字符再 return，并对 `dlerror()` 做日志。
- `setLdLibraryPath` 两个私有符号都找不到时直接 NULL 调用 → 崩溃；补 NULL 检查与 `LD_LIBRARY_PATH` 环境变量回退并释放 UTF。
- 剪贴板 `GetStringUTFChars` 不释放、`clipboard_string` 无锁并发读写、`object_H2CO3LauncherBridge` 重复设置不释放旧 GlobalRef、反向 JNI 调用不查对象/方法/异常 → 全部用锁与 GlobalRef 替换生命周期管理修复。
- `nominal_exit` / `custom_exit`：ByteHook 宏用 Zig 显式等价实现（`bytehook_get_prev_func` + `@returnAddress()` + `bytehook_get_mode()==BYTEHOOK_MODE_AUTOMATIC` 时 `bytehook_pop_stack`），`nominal_exit` 保留导出 C 符号 `_Noreturn void nominal_exit(int)`；在 JNI 失败兜底 `killpg` 后使用阻塞 `pause` 循环而非死循环烧 CPU，并在最终退出前做幂等 GlobalRef 保护。模块关闭 frame pointer 省略以保证 `@returnAddress()` 可靠。
- `printVulkanInfo`：`VkInstanceCreateInfo.sType` 写成 `APPLICATION_INFO`、属性函数指针声明成 `PFN_vkGetPhysicalDeviceFeatures`、`gpu_count==0` 读 `gpus[0]`、`handle==NULL` 崩溃、内存/实例泄漏 → 用 `vk` 绑定里的正确类型完整重写（正确的 `INSTANCE_CREATE_INFO`/`ApplicationInfo`、`VkPhysicalDeviceProperties`、所有函数指针与返回值判空、`VK_INCOMPLETE` 循环、`gpu_count==0` 分支、释放 gpus、销毁 instance）。
- `fps` 跨线程读写竞争 → 原子自增/交换读取清零（同时保留 `H2CO3LauncherInternal` 结构布局与导出 `h2co3Launcher` 指针兼容）。

### 2.4 GLFW（`libglfw.so`）与 LWJGL 调用契约

- **缺失导出**：`GLFWNativeEGL` 必需的 `glfwGetEGLConfig`；13 个 joystick/gamepad 公共 API（供直接 dlsym 的外部调用方）；6 个 X11 native accessor 安全导出。补齐后 `libglfw.so` 导出的 `glfw*` 覆盖原基线 131 个 + 上述补全。
- **C ABI 精确性**：LWJGL-H2CO3 用 `JNI.invoke*` 调函数指针，`extern struct` 与 `callconv(.c)` 严格对应 GLFW 3.3 类型（`GLFWvidmode`、`GLFWgammaramp`、`GLFWimage`、回调函数指针），不以 Java 注释猜测签名。
- **初始化/错误/计时**：`glfwInitHint` 原为空 → 实现 `init_hints` 更新；错误回调、每线程 TLS 错误对象（含 `_glfwMainThreadError` 在未 init 时兜底）、`errorLock` mutex 完整实现；计时器 `CLOCK_MONOTONIC` + `glfwGetTime/SetTime` 正确量纲；`glfwInitAllocator` 参数记录。
- **光标链表死循环**：`glfwDestroyCursor` 原为空实现导致 `glfwTerminate` 在创建过 cursor 时永久死循环 → 实现真实 cursor 对象分配、链表摘除、销毁和 `SetCursor`。
- **事件与光标状态**：`mWindow` 缓存指向已销毁 window 悬空 → 改为事件分发使用传入/当前有效窗口并判空；`GetCursorPos` 恒 `(0,0)`、`SetCursorPos` 只记注释 → 维护库内光标位置状态并在 MotionNotify/SetCursorPos 时更新，`glfwGetCursorPos` 返回真实跟踪值；`PostEmptyEvent` 接通唤醒 pipe 解决 `glfwWaitEvents` 无法唤醒。
- **平台空桩合理化**：Android 无窗口边框/标题栏/最小化概念的接口保持无副作用但同步维护 `window` 属性缓存（visible/iconified/maximized/focused/opacity/decorated/resizable/floating），使 `glfwGetWindowAttrib` 返回一致状态；`glfwWindowHintString`/`SetWindowTitle` 安全处理 NULL。显示器单一逻辑显示器、视频模式 `refreshRate` 默认 60（替代 0），尺寸变化同步更新；软件保存 gamma ramp 数组（256 项线性初始值），让 `glfwGetGammaRamp/SetGammaRamp/SetGamma` 正常返回而不触发平台错误（Android 无硬件 LUT 控制）。
- **EGL 上下文**：`sonames[]` 只有 1 个元素却按 NULL 结尾遍历（越界读）→ 正确两元素 + 兜底 `libEGL.so`（环境变量 `LIBEGL_NAME` 为空或 dlopen 失败都回退 `libEGL.so`；ANGLE 判断保持）；`ChooseConfig` 加入必需入口判空；`EGLConfig` 改为栈变量（消除 malloc 指针被覆盖泄漏）；`strcmp(getenv(...))`/`strtol(getenv(...))` 全部做 NULL 保护；`LIBGL_ES` 钳制有效范围；client 库 `dlopen(LIBGL_NAME)`（如 `libgl4es_114.so`）作为 `dlsym` 句柄供 `getProcAddressEGL` 优先查找，找不到再 `eglGetProcAddress`（修复 `KHR_get_all_proc_addresses` 为真时 `window` 为空也解引用、且绕过 gl4es 符号的问题）；非 `KHR_get_all_proc_addresses` 时 Android soname 用 `libGLESv2.so`/`libGLESv1_CM.so`（替代 Linux `.so.2`）；创建 surface/context 失败路径清理已分配资源；`destroy` 顺序先销毁 surface/context 再释放 client handle 并清理 TLS。
- **OSMesa 与 VirGL**：
  - `LIB_MESA_NAME`/`LIBGL_NAME` 都为 NULL 时 `dlopen(NULL)` 错误返回主程序句柄 → 增加默认 `libOSMesa_8.so` 兜底，8 个必需 OSMesa 入口全部判空。
  - 原先每个窗口 `malloc` 覆盖泄漏、全局共享单个 `ANativeWindow_Buffer buf` 与 `stride`（多窗口/多线程竞争）、每次 makeCurrent 都 `ANativeWindow_lock` 造成重复加锁死锁、swap 后立刻 lock 导致下一帧渲染写到已解锁 buffer、销毁不 unlock、线程入口 `makeContextCurrentEGL` 缺返回值、VirGL 每窗口起 `vtest_main` 且固定 `usleep(100ms)` 竞态、`extensionSupportedOSMesa` 恒 false。
  - **重写为按 window 持有呈现状态**：每个 OSMesa window 持有自己的后备缓冲与锁定状态（非 VirGL 时 `ANativeWindow_lock` 绑定 → 应用渲染 → `swapBuffers` 先 `glFinish` 再 `unlockAndPost` → 立即锁下一块并绑定供下一帧绘制；窗口不可见/锁失败时使用按窗口分配的足够尺寸后备内存缓冲，绝不写 4 字节全局小数组）；销毁前安全 unlock、释放后备内存；OSMesa 上下文优先用 `OSMesaCreateContextAttribs`（若导出）支持版本/profile，回退 `OSMesaCreateContext`；`extensionSupportedOSMesa` 查询真实 GL 扩展串。
  - VirGL：`vtest_main` 进程内只启动一次（互斥/once + 条件变量握手 + 超时保护替代裸 `usleep`），EGL 初始化线程入口正确 `return null` 并 detach；窗口用自有像素缓冲；`vtest_swap_buffers` 判空调用。
- **Vulkan**：动态 loader 走 `libvulkan.so` 并与 `maybe_load_vulkan()` 缓存句柄协同（不重复 dlclose 非自有句柄）；正确设置 `KHR_surface`/`KHR_android_surface` 并 `terminate` 时完全清零句柄与标志；`vkGetInstanceProcAddr` 为空的回退与错误清理；`glfwGetRequiredInstanceExtensions` 返回 `VK_KHR_surface` 和 `VK_KHR_android_surface` 且 count=2；`CreateWindowSurface` 使用正确 `VkAndroidSurfaceCreateInfoKHR` 与 `vkCreateAndroidSurfaceKHR`；`GetPhysicalDevicePresentationSupport` 用 `vkEnumerateDeviceExtensionProperties` 查询 `VK_KHR_swapchain`（无副作用，不占用 window surface 连接）。
- **LWJGL dlopen hook**：保留 `JNI_OnLoad` 中 `vm != h2co3Launcher->android_jvm` 时在 JRE 侧对 `org/lwjgl/system/linux/DynamicLinkLoader.ndlopen(JI)J` 做 `RegisterNatives` 的逻辑，先判类/方法异常并清除；`filename` 为 0 时安全转 `dlopen(NULL, mode)`；Vulkan/`RENDERER_HANDLE` 覆盖逻辑保留。

### 2.5 Pojav 后端（`libpojavexec.so`）

- **状态与渲染桥表**：`POJAV_ENVIRON` 共享指针保留（私有 constructor 幂等初始化、互斥锁初始化一次，避免同名导出 `env_init`）；`bridge_tbl.h` 在头文件里定义全局变量导致的脆弱性在 Zig 单模块内消除；`POJAV_RENDERER` 未识别时 `br_*` 为 NULL 却被后续解引用，且 `pojavInit` 恒返回 1、`virglInit` 恒返回 0、`pojavInitOpenGL` 恒返回 0 → 统一返回 `1` 表示成功、`0` 表示失败，未知渲染器明确报错并返回 0；`pojavSetWindowHint` 对未知 client API 不再 `abort()`（处理 `GLFW_NO_API`、`GLFW_OPENGL_API`、`GLFW_OPENGL_ES_API`，其他安全忽略并记日志）。
- **`pojavTerminate` 清理错对象**：原 GL4ES 分支去销毁全零的 `potatoBridge` 而不是 `gl_bridge` 的真实 display/surface/context，VirGL/Zink 分支空实现 → 各桥实现真正的 `terminate`（遍历/清理上下文与 surface、释放 window bundle 和 `ANativeWindow` 引用、必要时 `eglTerminate`/`eglReleaseThread`、OSMesa 释放后备缓冲与上下文、VirGL 释放 OSMesa/EGL 资源），`potatoBridge` 仅保留导出兼容变量并在使用它的路径同步。
- **EGL 桥（GL4ES）**：
  - `dlsym_EGL` 只检查了 `eglGetProcAddress`，其余 19 个函数指针不判空就返回 true → 检查全部必需指针（`eglGetProcAddress` 对部分核心函数可能返回 NULL，结合 `dlsym(dl_handle, name)` 兜底，尤其 EGL 1.0 核心入口用 `dlsym` 优先、`eglGetProcAddress` 兜底）。
  - `pojavWindow` 重复 setup 与 release 引用计数 → 明确持有规则：`pojavWindow` 持 1 个引用；`newNativeSurface` 排队的也持 1 个引用（替换时释放旧的）；消费时把所有权转移给 `nativeSurface` 并把 `newNativeSurface` 置 NULL；用互斥锁保护交接，彻底消除 use-after-free/double-release。
  - `gl_make_current`/`gl_swap_buffers` 空指针保护、surface 切换与 pbuffer fallback 创建失败处理、context 创建 `malloc` 判空与失败清理。
  - `Java_org_lwjgl_opengl_RendererInit_nativeInitGl4esInternals` 用 `CallLongMethodA` + `NewStringUTF` 后 `DeleteLocalRef` + 异常清理，安全解析 `set_getmainfbsize`。
- **OSMesa 桥（Zink/Freedreno/Custom）**：
  - 原实现用全局 4 字节 `no_render_buffer`、不跟踪 `locked` 状态（`osm_swap_surfaces` 对未 lock 的窗口调 `unlockAndPost`）、在 `swap_buffers` 里先 lock 再 rebind 再 unlock（应用在 lock 前画的内容根本没画进刚 lock 的 buffer，且下一帧往已 unlockAndPost 的 buffer 画）→ 按上文正确的“pre-lock → bind → 应用绘制 → `glFinish` → unlockAndPost → pre-lock 下一块并 bind”模型重写，提供按 bundle 分配的足够后备缓冲用于无窗口/隐藏状态；修复 `osm_make_current` 与 `osm_swap_surfaces` 重复重置 buffer、`ROW_LENGTH`/`Y_UP` 状态缓存、所有 `setNativeWindowSwapInterval` 与空指针检查。
- **大核亲和（`bigcore_set_affinity`）**：修 `read` 返回负值/满缓冲越界写 `freq_buffer[read_count]`；遍历 `_SC_NPROCESSORS_CONF` 范围内 CPU 不因单个节点缺失直接 break；只在读到合法正频率时参与比较；读取当前线程 `sched_getaffinity` 允许掩码，只在允许的核心里选最高频大核（尊重 Android cpuset 限制）；找不到有效大核时不强绑 CPU0，失败写 logcat。
- **输入桥（重点重写，修复原注释“Active development / Works with some bugs”）**：
  - **队列并发与批量语义**：原无锁环形队列 `inEventIndex` 多生产者竞争、`eventCounter` 用 acquire 做 fetch_add/sub 内存序错误、`targetIndex = index + counter` 只减一次容量（counter > capacity 时溢出）、消费者读未写完槽位 → 改为互斥锁保护的环形生产者队列 + `StartPumping` 时原子交换 `prod_buf`/`pump_buf` 双缓冲快照，回调期间不持锁（可重入安全）；队列满时丢弃最旧事件而不是越界写；每个 Java 窗口调用 `PumpEvents` 都从快照头开始遍历（保持原“向每个窗口分发”语义）；`StopPumping` 清空当前快照并复位 `shouldUpdateMouse`/`shouldUpdateMonitorSize` 标志（尺寸更新只在新事件到达时触发，避免消费竞态）。
  - **事件类型完整分发**：补 `EVENT_TYPE_CURSOR_ENTER`（1002，原先入队但 switch 漏掉直接丢）、`EVENT_TYPE_CURSOR_POS`（1003）与原有 CHAR/CHAR_MODS/KEY/MOUSE/SCROLL/FRAMEBUFFER_SIZE/WINDOW_SIZE；`SCROLL` 在事件结构里保存完整 `f64` 偏移（不再 `(int)xoffset` 把 0.1 滚轮变 0）；`handleFramebufferSizeJava` 用当前 `pojavPumpEvents(window)` 的 window 句柄（不是可能过期的全局 `showingWindow`）调用 `(JII)V`，并在当前 VM/线程用 `JavaVM` 获取 JNIEnv（修复跨线程用缓存 `JNIEnv*` 崩溃），检查 `vmGlfwClass` 非空与异常。
  - **回调指针 setter**：9 个 `nglfwSet*Callback` 原先把字段覆盖后再读 `*oldCallback` 返回新回调 → 改为先保存 `old` 局部变量、写入新值（原子/锁保护）、返回旧值。
  - **按键/鼠标状态缓冲**：原只在回调非空且 inputReady 时写 `keyDownBuffer`/`mouseDownBuffer`（纯轮询无回调时状态永不更新），且按键下标无上界检查、鼠标按钮无边界检查 → 改为只要 `isInputReady` 且缓冲非空就更新状态数组，并用 `GetDirectBufferCapacity` 记录的容量做硬边界检查（`max(0, key-31)` 与原 Java `glfwGetKey` 读取公式一致，同时修正 Java 侧缓冲 317→318 与越界返回 0），鼠标按钮 `0 <= button < capacity` 检查。
  - **JNIEnv 线程作用域**：新增统一 `AttachScope`（先 `GetEnv`，仅 `JNI_EDETACHED` 才 `AttachCurrentThread`，析构时只 detach 自己 attach 的线程），替换所有“无条件 Attach 后无条件 Detach”（后者会把已 attach 的 Java 线程 detach 掉导致 ART 崩溃）和缓存全局 `JNIEnv*` 跨线程使用。
  - **剪贴板 `nativeClipboard`**：原把没有 NUL 终止的 `byte[]` 直接当 C 字符串 `NewStringUTF`（越界读堆），且硬编码 detach → 用 `GetArrayLength` + `GetByteArrayRegion` 按精确长度读取字节，按 UTF-8 解码成 UTF-16 后用 Dalvik `NewString` 创建字符串（正确处理多字节 emoji 与内嵌 NUL），调 `accessAndroidClipboard` 后把返回的 `jstring` 通过 `GetStringRegion`(UTF-16) + JRE `NewString` 原样跨 VM 复制（不走 UTF-8 有损中转），正确 `DeleteLocalRef`、异常清理、只 detach 自己 attach 的线程。
  - **`nativeSetGrabbing` / `nativeSetWindowAttrib`**：用 `AttachScope` 与线程本地 `JNIEnv`，判空 VM/类/方法 ID，检查 JNI 异常。
  - **补齐缺失 JNI `Java_org_lwjgl_glfw_CallbackBridge_nativeSendData(ZILjava/lang/String;)V`**：Java `CallbackBridge` 声明了该 public native 但无任何实现。实现为：字符串参数安全复制；`isAndroid` 或 `type == ANDROID_TYPE_GRAB_STATE(0)` 时将字符串解析为布尔/整数并在 Dalvik 侧触发 grab 状态回调或转发到 Android `H2CO3LauncherBridge` 输入方法；否则按 `type`（1000..1008 常量）解析参数进入对应输入事件分发（CHAR 解析码点、KEY/MOUSE 解析整数、SCROLL 解析 double 等），未知类型记日志并安全忽略。
  - **`forkAndExec` hook**：`orig_ProcessImpl_forkAndExec` 或目标 `jclass` 为 NULL 时安全跳过注册（不崩）；复制 `prog` 字节数组带长度判空后再比较 basename；处理 `xdg-open` 时不再把整个 `argBlock`（首串是 `argv[0]="xdg-open"`）传给 clipboard，而是按数组长度与 `argc` 边界扫描 NUL 分隔参数，提取 `argv[1]`（目标 URL，找不到非空参数则回退首个非空串）并直接以 `String` 调用 Dalvik `accessAndroidClipboard(2002, url)`；支持可选 `POJAV_FFMPEG_PATH` 环境变量重写 `ffmpeg` 可执行文件与库路径（保留原环境变量，若环境块替换则保留现有 env 再替换 `LD_LIBRARY_PATH`/`PATH` 而非粗暴清空）；非拦截命令把局部字节数组用 `JNI_ABORT` 释放后调用真实 orig。
  - **CriticalNative 探测**：保留原 ABI 探测逻辑（`testCriticalNative` 临时注册 `CriticalNativeTest` → `invokeTest` → `UnregisterNatives`），修正返回 `jclass` local ref 与异常处理；Dalvik `CallbackBridge` 的 8 个输入 native 按探测结果注册 `critical_fcns`（无 JNIEnv 参数签名）或 `noncritical_fcns`，检查 `RegisterNatives` 返回值并在失败时 `ExceptionClear`。
  - **LWJGL `ndlopen` hook 与 EMUI 修复**：用当前传入的 `JNIEnv*` 注册到 `org/lwjgl/system/linux/DynamicLinkLoader`（只在类存在时注册，`FindClass` 失败清异常）；`maybe_load_vulkan` 缓存句柄与并发加载加锁（避免多线程同时 `dlopen` 与 `setenv` 竞争）；`RENDERER_HANDLE` 字符串解析安全支持 0x 前缀与十进制。
- **JVM 启动器（`jre_launcher`）**：
  - `argsArray == null` 原返回 0（成功）→ 抛 `IllegalArgumentException`（或返回 `-1`，保证 Java 能感知失败）并返回 -1。
  - `argv` 分配 `argc + 1` 并设置 `argv[argc] = NULL`（C 约定）；`GetStringUTFChars` 判空；`JLI_Launch` 返回后逐个 `ReleaseStringUTFChars` 并 `free` 指针数组本身（原代码只 release 不 free 数组，且重新 `GetObjectArrayElement` 增加局部引用压力，改为一次取出保存局部引用或逐个 DeleteLocalRef）。
  - `sigaction` 原只赋值 `sa_handler`，`sa_mask` 和 `sa_flags` 是未初始化栈垃圾（可能带 `SA_SIGINFO` 导致 handler 签名错位崩溃）→ `memset` 清零 + `sigemptyset` + 明确 `sa_flags`（0）+ 跳过 `SIGKILL`/`SIGSTOP`；abort handler 中写完 pipe 后调用 `pause()` 挂起（async-signal-safe）替代 `while(1){}` 忙转；waiter 线程用循环 `read` 读满 `sizeof(int)`，遇 EOF/错误正常退出不拿垃圾信号去 `nominal_exit`；pipe 加 `FD_CLOEXEC`；线程 detach。
  - 修复 FIXME 中硬编码 `FULL_VERSION="1.8.0-internal"`/`DOT_VERSION="1.8"`：从 `getenv("JAVA_HOME")` 读取 `release` 文件的 `JAVA_VERSION="..."`（例如 `"17.0.12"`/`"1.8.0_..."`），静态缓冲填充真实版本号传给 `JLI_Launch`（读取失败再回退默认），`pname`/`lname` 传 `"java"`/`"openjdk"`，保留经验证的 `javaargs=false/cpwildcard=true/javaw=false/ergo=0` 参数组合，`libjli` 用 `RTLD_LAZY|RTLD_GLOBAL`（Java 已按绝对路径预加载过，会命中已加载 SONAME）。

### 2.6 AWT 桥（`libpojavexec_awt.so` 与 `libawt_xawt.so`）

- `JNI_OnLoad` 保留“首次加载为 Dalvik、第二次不同 VM 为 JRE”的判定并加锁与判空（`FindClass` 失败清异常，`GetMethodID` 判空，`GetEnv` 返回值检查）。
- 所有函数不再使用全局缓存的 `runtimeJNIEnvPtr_GRAPHICS/INPUT` 跨线程调用：每次通过对应 `JavaVM` + `AttachScope` 获取当前线程的合法 `JNIEnv*`，结束时 `deinit`。
- `openFile`/`openUri`：原先在 `env` 上取 UTF 字符后在 `dalvikEnv` 上 `NewStringUTF` 且不释放 `dalvik` 局部引用、出错时不检查异常 → 用跨 VM UTF-16 `jstring` 复制（`GetStringLength`/`GetStringRegion` → `NewString`），不依赖 `GetStringUTFChars` 生命周期，调用 Dalvik `openLink` 静态方法后清理引用与异常。
- `clipboardCopy`、`nQuerySystemClipboard`、`nPutClipboardData`（含 `net.java.openjdk.cacio` 与 `com.github.caciocavallosilano.cacio` 两个包名共 4 个 JNI 导出）：统一跨 VM UTF-16 字符串复制（`mime`/`data` 允许 null），消除多次 `NewStringUTF` 临时引用泄漏；`class_CTCClipboard` 与 `method_SystemClipboardDataReceived` 首次用哪个 `env` 初始化改用传入的真实当前 `env` 创建 GlobalRef 并加锁只初始化一次（原代码混用 `env` 与缓存 JNIEnv）。
- `renderAWTScreenFrame`：查找 `CTCScreen` 两个包名变体（中间清异常，不用 `assert` 在 Release 崩溃）、检查 `getCurrentScreenRGB` 方法与数组；`jreRgbArray` 用完后 `DeleteLocalRef`；`GetIntArrayElements` 用 `JNI_ABORT` 释放只读数据并判空；`androidRgbArray` 判空与长度一致；每次调用使用当前线程 `JNIEnv`。
- `nativeSendData`、`nativeClipboardReceived`、`nativeMoveWindow`：获取当前线程 JRE `JNIEnv`、缓存 global `jclass` 与方法 ID（加锁一次）、清理局部引用、检查 `ExceptionCheck` 后安全清理跨线程调用产生的未处理异常（避免在后续 JNI 调用时 FatalError），`nativeMoveWindow` 用 `PushLocalFrame`/`PopLocalFrame` 包住循环，`frames`/`rectangle` 为 null 时提前返回。

---

## 3. 工程与构建架构

### 3.1 目录结构

旧目录 `H2CO3Library/src/main/jni`（含 `Android.mk`、`Application.mk`、所有 `.c/.cpp` 和仅供旧 C 编译的头文件）在迁移完成后删除；新建纯 Zig native 工程：

```
H2CO3Library/
  native/
    build.zig                  # Zig 0.17 构建入口，交叉编译 8 个 .so（按目标 ABI）
    build.zig.zon              # minimum_zig_version = "0.17.1"
    ffi/
      common.h                 # 仅供 build.zig 的 translate-c 步骤包含 NDK 系统头（无项目 C 实现）
      vulkan.h                 # VK_USE_PLATFORM_ANDROID_KHR + <vulkan/vulkan.h>
    src/
      common/                  # JNI 封装、UTF 转换、AttachScope、日志、跨 DSO 共享状态类型、ELF 工具
      launcher/                # libh2co3_launcher.so
      driver/                  # libdriver_helper.so
      linkerhook/              # liblinkerhook.so
      glfw/                    # libglfw.so（GLFW 3.3 API + H2CO3 平台 + EGL/OSMesa/VirGL/Vulkan）
      pojav/                   # libpojavexec.so
      awt/                     # libpojavexec_awt.so
      xawt/                    # libawt_xawt.so + 空 awt_headless 入口
    tools/
      elf_set_dt_flags1.zig      # 宿主 ELF DT_FLAGS_1 后处理工具（纯 Zig）
      smoke/smokehelper.zig     # 仅测试 APK 使用的 JNI 探针（纯 Zig，-Donly=smokehelper）
      verify_native.py          # 离线 ABI/符号/DT_NEEDED/版本/16KB 对齐核验脚本（CI/本地手动运行）
Documents/
  ZIG_NATIVE_MIGRATION.md      # 本文档
```

说明：`ffi/*.h` 只是 `#include <系统头>` 列表，不包含任何业务 C 代码，不生成或编译任何 `.c/.cpp` 文件；它们仅在构建期喂给 Zig 自带的 `zig translate-c` 生成 `.zig` FFI 类型声明模块。业务逻辑 100% 为 Zig 源码。

### 3.2 Zig 0.17 关键适配（已用本机 Zig 0.17.1 + NDK 27/30 实测通过）

1. **Zig 0.17 移除了 `@cImport`**：不能在 `.zig` 中写 `@cImport`。
2. **构建期 FFI 生成**：`build.zig` 对每个 ABI 创建独立的 `translate-c` 步骤：
   - 可执行文件用 `b.graph.zig_exe`，参数：
     `translate-c <common.h 或 vulkan.h> -target <triple> --libc <libc.txt> -D_GNU_SOURCE -D__ANDROID_API__=26 -D__ANDROID_MIN_SDK_VERSION__=26 -D__ANDROID__=1 -DBIONIC_IOCTL_NO_SIGNEDNESS_OVERLOAD=1 -isystem <sysroot>/usr/include -isystem <sysroot>/usr/include/<ndk_triple>`。
     - 必须定义 `_GNU_SOURCE`：NDK 27 及更早版本的 `<unistd.h>` 用 `#if defined(__USE_GNU)` 包裹 `pipe2` 等 GNU 扩展声明，不定义时 `translate-c` 生成的绑定缺少 `pipe2`，CI 使用 NDK 27.3 会编译失败（NDK 30 已无条件声明，故本机 NDK 30 构建不暴露该问题）。
   - 生成文件：由于 `translate-c` 输出到 stdout，用 `run.captureStdOut(.{})` 捕获，再用独立的 `WriteFiles` 步骤 `wf_bindings.addCopyFile(stdout_lazy, "common_<abi>.zig")` 复制成 `.zig` 后缀文件（直接拿无 `.zig` 后缀的 stdout 缓存路径作 `root_source_file` 会导致模块导入失败；且不能与写 `libc.txt` 的 `WriteFiles` 共用同一个 step，否则产生依赖环）。已实测验证。
   - `libc.txt` 按 ABI 写入 `include_dir`/`sys_include_dir = <sysroot>/usr/include`，`crt_dir`/`cc_dir = <sysroot>/usr/lib/<ndk_triple>/26`。
3. **Target Query**（`android_api_level = 26`）：
   - `arm64-v8a`：`cpu_arch = .aarch64`, `abi = .android`（默认 CPU baseline）
   - `armeabi-v7a`：`cpu_arch = .arm`, `abi = .androideabi`, `cpu_model = .{ .explicit = &std.Target.arm.cpu.cortex_a8 }`（实测 ELF 为 ARMv7 / VFPv3；`android_api_level` 配合 `26` 库目录）
   - `x86_64`：`cpu_arch = .x86_64`, `abi = .android`
   - `x86`：`cpu_arch = .x86`, `abi = .android`，target 字符串 `x86-linux-android.26`（NDK 库目录仍为 `i686-linux-android`）
   - 模块 `link_libc = true`，并 `setLibCFile(libc_lazy)`；`addSystemIncludePath` 加 `usr/include` 与架构子目录；`addLibraryPath` 只加 `<sysroot>/usr/lib/<ndk_triple>/26`（保证链接器只看到 API ≤ 26 的系统符号版本，不会链入高 API 的 `libc.so` 新版符号；实测依赖版本仅 `LIBC` 和 `LIBC_N`）。
4. **链接参数与依赖图**：
   - 每个共享库 `.linkage = .dynamic`，`link_z_max_page_size = 16384`、`link_z_common_page_size = 16384`（实测 `LOAD` `p_align = 0x4000`），`link_z_defs = true`（链接期拒绝未解析符号）。
   - 需要的 NDK 库用 `linkSystemLibrary(name, .{ .needed = true })`（使用 Android 公共库：`c`（自动）、`m`、`dl`、`log`、`android`；GL 相关 `EGL`/`GLESv2` 仅 arm64 按原 `Android.mk` 条件硬链接以对齐原 `DT_NEEDED` 图；`libpojavexec_awt` 日志走编译期关闭的 `diag` 包装以保持原基线不含 `liblog.so`）。
   - 原 `Android.mk` 中 `linkerhook.cpp` 属 C++ 模块，ndk-build 自动为其写入了 `DT_NEEDED libc++_shared.so`（即使未使用 C++ 标准库符号）。为与原 `DT_NEEDED` 图严格 100% 一致，`build.zig` 对 `liblinkerhook.so` 显式链接 `c++_shared`（`.needed = true`）。最终原 8 个库 4 ABI 共 32 组 `DT_NEEDED` 集合与原 C 基线 **0 差异**。
   - `libh2co3_launcher.so` 链接预编译 ByteHook：从解包后的 AAR 目录取 `prefab/modules/bytehook/libs/android.<abi>/libbytehook.so`，通过 `m.addObjectFile(lazy_path)` 或 `linkSystemLibrary("bytehook", .{ .needed = true })` 链接（已实测生成 `DT_NEEDED libbytehook.so`）。AAR 预编译 `libbytehook.so` 本身静态包含 C++ runtime，不依赖 `libc++_shared.so`。
   - **跨库链接不用 `m.linkLibrary(otherLib)`**（它会往 `.so` 写入构建缓存路径 `DT_RUNPATH`），改用 `m.addObjectFile(otherLib.getEmittedBin())`（实测产生干净的 `DT_NEEDED libxxx.so` 且无 RUNPATH/RPATH），同时正确建立构建顺序依赖。
   - `liblinkerhook.so` 不写构建路径 RPATH，由 `driver_helper` 用 `RTLD_GLOBAL | RTLD_NOW` 加载进目标 driver namespace。
   - 每个 `.so` 显式控制导出：Zig 中只有 `export fn` / `export var` 进入动态导出表（`linkerhook` 的 interpose 符号全部显式 `export`），内部函数默认私有。
5. **`libc++_shared.so` 兼容保留**：原 `Application.mk` 的 `APP_STL := c++_shared` 使 ndk-build 把 `libc++_shared.so` 装进 APK。我们的 Zig `.so` 虽不再依赖它，但为保证 JRE/外部渲染插件若依赖它时行为不变，在 `build.zig` 的安装步骤中从 `<sysroot>/usr/lib/<ndk_triple>/libc++_shared.so` 复制一份到输出 `<abi>/libc++_shared.so`。不复制 `libbytehook.so` 到该目录，避免与 AGP 从 AAR `jni/` 打包的 `libbytehook.so` 重复（原有 `pickFirsts` 保留作为兜底）。
6. **输出与 Gradle 集成**：
   - `zig build -Dprefix=<H2CO3Library/build/zig-jniLibs> ...` 安装出 `<prefix>/<abi>/lib*.so` 与 `<prefix>/<abi>/libc++_shared.so`（标准 jniLibs 目录层级，用 `b.getInstallStep()` 或 `-Dprefix` 配合自定义 `InstallDir` 步实现，并带默认 `b.installArtifact` 方便单独调试）。
   - `H2CO3Library/build.gradle`：
     - 删除 `externalNativeBuild { ndkBuild ... }` 与 `ndkVersion '27.0.12077973'`（不再触发 AGP 下载 NDK 27；Zig 只使用已安装 NDK 的 sysroot 与头文件）。
     - 新增仅含 `'com.bytedance:bytehook:1.0.10@aar'` 的 non-transitive configuration（例如 `bytehookLinkAar`），用 Gradle `copy`/解包 task 只把 AAR 展开到 `build/bytehook-aar` 供 Zig 链接用；`implementation 'com.bytedance:bytehook:1.0.10'` 与 `buildFeatures { prefab true }`（可关闭 prefab，因为 Zig 不用 AGP prefab CMake/ndk-build 导入，关闭 `prefab` 减少配置）按实际构建验证调整；保留 AAR 依赖本身让 AGP 打包 `libbytehook.so`。
     - `sourceSets.main.jniLibs.srcDir(layout.buildDirectory.dir("zig-jniLibs"))`（`srcDir` 是追加，不覆盖 `src/main/jniLibs` 中的 81 个预编译 `.so`）。
     - 注册 `buildZigNative`（`Exec`）执行 `zig build`（传入 `-Dzig` 不需要，直接 `zig` 或 `-PzigPath`/`ZIG` 环境变量指定的可执行文件路径；参数 `-Dabis=<逗号分隔 ABI>` 默认跟随 `-Darch`：all→4 ABI、arm→armeabi-v7a、arm64→arm64-v8a、x86→x86、x86_64→x86_64；`-Doptimize` 按 buildType debug→Debug、release→ReleaseFast；`-Dbytehook-aar-dir=<解包目录>`；`-Dndk-sysroot=<解析后的 sysroot>`；`--cache-dir` 指向 `build/zig-cache`，`--global-cache-dir` 用默认或 `build/zig-global-cache`）。
     - 把所有 `merge*JniLibFolders`（以及 `merge*NativeLibs`）`dependsOn buildZigNative`，并声明 `inputs.dir('native/src')`、`inputs.dir('native/ffi')` 与 `build.zig` 参与任务 up-to-date 检查。
     - NDK sysroot 解析优先级：`-PndkPath` / `-Pandroid.native.ndkPath` → `ANDROID_NDK_HOME`/`ANDROID_NDK_ROOT`（若含 sysroot）→ `local.properties` 的 `sdk.dir` 或 `ANDROID_HOME` 下 `ndk/` 中版本号最大的已安装 NDK → 报错提示通过 `-PndkPath` 指定。本机将自动选中 NDK `30.0.16248370`。
   - `H2CO3/build.gradle` 保持 `useLegacyPackaging true`（与 ELF 16KB 对齐配合可正常解压加载）及 `-Darch` splits 逻辑不变；如需与 `buildZigNative` 的 ABI 过滤配合，在 `H2CO3Library` 中也读取同一个 `System.getProperty("arch", "all")`（CI 用 `-Darch=...` 传入的是 system property，两边一致）。
   - CI `.github/workflows/H2CO3_main.yml`：增加 Zig 0.17.1 安装步骤（使用 `mlugg/setup-zig@v2` 固定 `version: 0.17.1`，备选官方压缩包 URL），构建使用 JDK 25（已移除未使用的 `kotlin-kapt` 插件以兼容 JDK 25，`ZipFileSystem` 的 source/target 提升至 17 以消除 JDK 25 的 Java 8 弃用警告）。

### 3.3 跨 `.so` 共享 ABI 与符号保留清单

- `libh2co3_launcher.so` 必须导出：
  - 数据：`h2co3Launcher`（`export var` 指针变量）
  - C 函数：`h2co3LauncherGetEventFd`, `h2co3LauncherGetNativeWindow`, `h2co3LauncherGetPrimaryClipString`, `h2co3LauncherPollEvent`, `h2co3LauncherSetCursorMode`, `h2co3LauncherSetHitResultType`, `h2co3LauncherSetInjectorCallback`, `h2co3LauncherSetPrimaryClipString`, `h2co3LauncherWaitForEvent`, `nominal_exit`, `printVulkanInfo`，以及新增的 `h2co3LauncherPostEmptyEvent`、`h2co3LauncherSwapFps`（供 `libglfw` 安全递增/清零 FPS，不再直接跨线程非原子改结构字段；同时 `fps` 字段仍保留在结构原位置）。
  - JNI：`H2CO3LauncherBridge` 的 12 个（`chdir`, `dlopen`, `nativeGetFps`, `pushEvent`, `redirectStdio`, `refreshHitResultType`, `setEventPipe`, `setH2CO3LauncherBridge`, `setH2CO3LauncherNativeWindow`, `setLdLibraryPath`, `setenv`, `setupExitTrap`）+ `JNI_OnLoad`。
- `H2CO3LauncherEvent` C 布局（`time: i64` + `type,state,button,message,x,y,keycode,keychar,width,height: i32`，`extern struct`）与事件常量值（KeyPress=2 等）完全不变，两个 `.so` 的 Zig 代码共享同一份 Zig 类型定义文件（同一编译参数/ABI 下布局一致）。
- `libdriver_helper.so` 导出 `linker_ns_load`, `linker_ns_dlopen`, `linker_ns_dlopen_unique`, `patch_elf_soname`, `checkAdrenoGraphics`, `loadTurnipVulkan`；`libglfw.so` 与 `libpojavexec.so` 通过 extern 声明 + `addObjectFile` 链接它。
- `libpojavexec_awt.so` 继续导出属于它的 5 个 `H2CO3LauncherBridge` JNI（`nativeClipboardReceived`, `nativeMoveWindow`, `nativeSendData`, `renderAWTScreenFrame` 共 4 个 + 核对 Java 类总声明为 16 个 native：12 个在 `h2co3_launcher`，另外 4 个在 `pojavexec_awt`，加上 Cacio/JRE 与桌面 JNI；迁移后脚本按 Java 声明与两个 `.so` 的并集校验 16/16 全覆盖）+ `JNI_OnLoad`。
- `libpojavexec.so` 保留基线所有 `pojav*`、JNI/`JavaCritical_*`、`Java_net_kdt_pojavlaunch_utils_JREUtils_releaseBridgeWindow`、`Java_org_lwjgl_vulkan_VK_getVulkanDriverHandle`、`Java_org_lwjgl_opengl_RendererInit_nativeInitGl4esInternals`、`JNI_OnLoad`、`pojav_environ` 导出变量，并新增 `Java_org_lwjgl_glfw_CallbackBridge_nativeSendData`。`RegisterNatives` 方法名与签名严格按 Java 实际声明。

---

## 4. 公共 Zig 基础层（避免各模块重复踩坑）

1. **`c` 与 `vk` 模块**：所有模块通过 `@import("c")` 引入当前 ABI 的 NDK 绑定（不要直接写 `c.MAP_FAILED`、`c.PTHREAD_MUTEX_INITIALIZER`、`c.JNIEXPORT` 这类翻译失败的 `@compileError` 宏；`MAP_FAILED` 用 `@intFromPtr` 等于 `maxInt(usize)` 判断，互斥锁在初始化函数里 `pthread_mutex_init`）。
2. **JNI 封装 `common/jni.zig`**：
   - `tbl(env)` 返回 `&env[0].*`，`jvmTbl(vm)` 返回 `&vm[0].*`（已通过本机 `-z defs` 交叉编译验证）。
   - `AttachScope.init(vm)` / `defer scope.deinit()`：只有 `should_detach` 为真才 `DetachCurrentThread`。
   - 全部 `Call*Method` 使用非变参 `*A` 版本并传 `jvalue` 数组（避免 x86_64 SysV `%al` 变参向量计数问题）；`NewObjectA` 同理。
   - `crossVmString(src_env, src_str, dst_env)`：用 `GetStringLength` + `GetStringRegion` 读取 UTF-16 到临时 buffer，再用 `dst_env` 的 `NewString` 创建；跨 VM 不共享 `jstring` 引用，不用 UTF-8 有损往返；UTF-16 缓冲长度上限保护。
   - `utf8ToJavaString(env, bytes)` 与 `javaStringToUtf8(env, str, alloc)`：前者在 Zig 内做 UTF-8 解码（非法字节安全替换 U+FFFD，不越界）后 `NewString`；后者优先用 `GetStringLength`/`GetStringRegion` 转 UTF-16 再编码标准 UTF-8（需要时供 UTF-8 文件/路径，路径再用 `GetStringUTFChars` 也可，必须成对 release）。
   - 辅助 `findClassOrNull(env, name)`、`getMethodOrNull`/`getStaticMethodOrNull`、`clearExceptionIfAny`、`deleteLocalIfNonNull`、`globalRefSwap`（锁保护）。
3. **日志封装 `common/log.zig`**：优先 `__android_log_print`（logcat 永远可用），需要写 launcher pipe 的地方通过 `libh2co3_launcher` 内部加锁 fd 写接口写完整格式化行（单缓冲格式化后一次 `write`，避免多行宏多次 fprintf 交错）。
4. **私有构造函数约定**：使用局部函数指针放入 `linksection(".init_array")`（私有常量、不导出符号）完成各 `.so` 的共享状态结构分配、env 地址字符串注册（`H2CO3LAUNCH_ENVIRON` / `POJAV_ENVIRON`）与 mutex 初始化；并保留在 `JNI_OnLoad` 中懒初始化兜底（若构造器未跑或指针为空则加锁初始化一次），保证极端加载顺序下也不会空指针。跨 `.so` 共享指针沿用环境变量十六进制地址字符串契约。

---

## 5. Java 最小配套修正清单（仅修与 native 契约直接相关的明确 bug）

1. `LWJGL-POJAV/src/main/java/org/lwjgl/glfw/GLFW.java`：
   - `keyDownBuffer` 由 `allocateDirect(317)` 改为 `allocateDirect(318)`，使 `key - 31` 在最大标准键 348 时索引 317 不越界；`glfwGetKey` 与 `glfwGetMouseButton` 加边界检查（越界返回 0，避免 `IndexOutOfBoundsException`）。
   - `glfwGetTimerValue` 由 `System.currentTimeMillis()` 改为 `System.nanoTime()`，`glfwGetTimerFrequency` 由 `60` 改为 `1000000000L`，消除 FIXME 量纲错误（与 `glfwGetTime()` 的纳秒尺度一致）。
2. `H2CO3Library/src/main/java/org/koishi/launcher/h2co3launcher/H2CO3Launcher.java`：
   - 当 `FFmpegPlugin.isAvailable` 时，在插件 `libraryPath` 下检测 `libffmpeg.so` 或 `ffmpeg`，存在则设置 `POJAV_FFMPEG_PATH` 环境变量，使 native `forkAndExec` hook 能把 Java 的 `"ffmpeg"` 调用重定向到插件库文件（解决 Android 对非 `lib*.so` 命名文件不可 exec 的问题）。
3. 不改动 `LWJGL-H2CO3`/`LWJGL-POJAV` 其他 Java API 行为与桥接协议（不碰 Mojang/Minecraft 类）。

---

## 6. 实施与验证矩阵

### 6.1 分阶段实施

1. **阶段 0（已完成调研与 spike）**：基线复制到临时目录编译，导出符号与未定义符号审计、Java native 对照、`translate-c` 4 ABI 测试、跨库 `DT_NEEDED` 无 RPATH 链接测试、`AttachScope` 测试。
2. **阶段 1（基础设施）**：建 `native/` 目录、`build.zig`、FFI 头、公共 `jni.zig`/`utf.zig`/`log.zig`/共享结构；先用桩导出跑通 4 ABI 的 Zig 构建流水线与 Gradle 打包接线，然后立刻进入模块实现。
3. **阶段 2（并行模块重写）**（文件目录互不重叠，按明确接口并行编写）：
   - A：公共层 + `libh2co3_launcher`（含 ByteHook 退出钩子与 `printVulkanInfo`）+ `libdriver_helper` + `liblinkerhook`。
   - B：`libglfw`（GLFW 3.3 API、平台窗口/输入/监视器、EGL、OSMesa、VirGL、Vulkan、LWJGL hook）。
   - C：`libpojavexec`（状态/渲染桥 EGL+OSMesa、VirGL、输入桥 v3、JRE launcher、dlopen/exec hooks、bigcore）。
   - D：`libpojavexec_awt` + `libawt_xawt` + `libawt_headless` + 上述 Java 最小修正 + CI 配置。
   - 每完成一块立即单独 `zig build` 交叉编译 4 ABI，修完编译/链接错误后再整合。
4. **阶段 3（清理与验证）**：
   - 删除 `src/main/jni` 下所有 `.c/.cpp`、旧头文件与 `Android.mk`/`Application.mk`。
   - 跑 `zig build test`（或 `zig test`）运行纯逻辑单元测试（UTF-8 转换与 Modified-UTF-8 边界、环形队列/双缓冲、ARM64 分支解码、ELF SONAME 补丁边界与正常路径）。
   - 全量 `zig build` 产出 4 ABI，运行 ELF 核验脚本：
     - 8 个 `.so` 名称、SONAME、`DT_NEEDED` 闭包；
     - 关键导出符号全覆盖（基线 `glfw*`/`pojav*`/`Java_*` + 新增 `nativeSendData`/`glfwGetEGLConfig`/joystick 与 X11 accessor），Java 侧 16 个 `H2CO3LauncherBridge` native 在 `h2co3_launcher` + `pojavexec_awt` 并集中全部命中；
     - 所有 `.so` 的未定义非弱符号在链接/依赖闭包中可解析（`-z defs` + `readelf -Ws` 二次确认无类似 `setbuffer` 的意外符号）；
     - `VERNEED` 不出现高于 Android O（API 26，`LIBC_O`）的 libc 版本要求（ZRender 不依赖私有符号）；
     - ELF `LOAD` 段对齐 `p_align >= 0x4000`（16KB 页大小兼容）、无宿主路径 RPATH/RUNPATH；
     - `libglfw`/`libpojavexec`/`libh2co3_launcher` 等链接 `libandroid`/`liblog`/`libdl`/`libc`/`libbytehook` 正确；`libc++_shared` 仅按原基线出现在 `liblinkerhook.so` 的 `DT_NEEDED` 中（与 C++ 原模块一致）。
   - Gradle 完整构建验证：用本机缓存/华为镜像可用依赖执行 `:H2CO3Library:assembleDebug`、`:H2CO3:assembleDebug -Darch=arm64`（或 `bundle`/`package` 任务），用 `unzip` 检查 APK 内 `lib/<abi>/` 同时包含 8 个自研 `.so` + 原有 21 个预编译 `.so` + `libbytehook.so` + `libc++_shared.so` 且无重复遗漏。
5. **设备运行验证说明**：方案制定时本机尚未启动模拟器；实施阶段已启动本机 Android 模拟器（`h2co3_zig_test`，Android 15 / API 35，`x86_64`），并编写了独立冒烟测试 APK 生成/执行脚本 `H2CO3Library/native/tools/run_smoke_test.py` 进行真运行时加载与 JNI/C ABI 验证（结果见交付汇报与第 8 节记录）。

---

## 7. 落地后的构建与验证工具使用说明

### 7.1 Gradle 自动接线（正式构建入口）

- `H2CO3Library/build.gradle` 已移除 `externalNativeBuild`（ndk-build）与 `prefab true`，改为：
  - `extractBytehookAarForZig`：从 Maven `com.bytedance:bytehook:1.0.10@aar` 解出 `prefab/modules/bytehook/libs/android.<abi>/libbytehook.so` 到 `H2CO3Library/build/bytehook-aar-for-zig`（仅供 Zig 链接；APK 内的 `libbytehook.so` 仍由 AGP 原有依赖打包，并提供 `pickFirsts` 去重）。
  - `buildZigNativeDebug` / `buildZigNativeRelease`（`Exec`）：调用 `zig build --prefix <buildDir>/zig-jniLibs/<buildType> --cache-dir <buildDir>/zig-cache -Drequire-native=true -Dbytehook-aar-dir=... -Dndk=... -Doptimize=Debug|ReleaseFast`，并通过环境变量 `ZIG_GLOBAL_CACHE_DIR=<buildDir>/zig-global-cache` 指定全局缓存（Zig 0.17 的 `maker` 不再接受 `--global-cache-dir` 命令行参数），绝不传 `-Dlink-stubs-dir`。`--prefix` 布局 `<prefix>/<abi>/lib<name>.so` 直接通过 `jniLibs.srcDir` 追加给 AGP（不覆盖 `src/main/jniLibs` 下 81 个预编译 `.so`），同时把 NDK 的 `libc++_shared.so` 拷入同一目录供预编译库（如 `libshaderconv.so`/`libvgpu.so`）使用。
  - `merge<Variant>JniLibFolders` 与 `merge<Variant>NativeLibs` 均 `dependsOn` 对应 Zig 任务；任务每次执行前清空自己的 `stagingDir`（Zig 自身 `--cache-dir` 仍保留增量缓存），避免 `-Darch` 切换 ABI 子集时残留旧 ABI 的 `.so` 被误打包。
- 参数映射：
  - ABI 子集：JVM 系统属性 `-Darch=arm|arm64|x86|x86_64|all`（与 `H2CO3/build.gradle` 的 APK splits 一致），或 Gradle 属性 `-PnativeAbis=x86_64,arm64-v8a`。
  - NDK 路径：`-PndkPath=<path>` 或环境变量 `ANDROID_NDK_HOME` / `ANDROID_NDK_ROOT`，或自动选 `<sdk>/ndk/` 下最新版本。
  - Zig 可执行文件：`-PzigPath=<path>` 或环境变量 `ZIG`，默认 `zig`（要求 0.17.1）。
  - 优化级别：`-PzigOptimize=Debug|ReleaseFast|ReleaseSmall`（默认 debug 构建用 `Debug`、release 构建用 `ReleaseFast`）。
- 常用命令（Windows PowerShell，先设 `$env:JAVA_HOME` 为 JDK 25）：
  ```powershell
  # 仅打 x86_64 debug APK（包含运行 Zig 交叉编译）
  ./gradlew :H2CO3:assembleDebug -Darch=x86_64

  # 打全 4 ABI release APK
  ./gradlew assembleRelease -Darch=all
  ```

### 7.2 手工 Zig 构建

```powershell
$ndk = "$env:LOCALAPPDATA\Android\Sdk\ndk\30.0.16248370"
# bytehook AAR 目录可通过 Gradle 任务 :H2CO3Library:extractBytehookAarForZig 生成，或手工解压 AAR
cd H2CO3Library\native
# 纯逻辑宿主单元测试
zig build test
# 全 4 ABI Debug 构建（输出到 zig-out/<abi>/lib*.so）
zig build -Drequire-native=true -Dndk="$ndk" -Dbytehook-aar-dir="../build/bytehook-aar-for-zig" -Doptimize=Debug
# 全 4 ABI ReleaseFast 构建
zig build -Drequire-native=true -Dndk="$ndk" -Dbytehook-aar-dir="../build/bytehook-aar-for-zig" -Doptimize=ReleaseFast --prefix zig-out-rel
```
注意：`-Donly` 与 `-Dlink-stubs-dir` 仅供单模块隔离开发调试，正式整合与发布禁止使用。

### 7.3 静态 ELF / ABI / 导出符号核验：`verify_native.py`

纯 Python 实现（不依赖 `readelf`/`llvm-nm`），解析 ELF32/ELF64 program header、dynamic section、`SHT_DYNSYM`、`DT_VERNEED`：

```powershell
# 核验 zig build --prefix 或 Gradle staging 目录
python H2CO3Library/native/tools/verify_native.py --root H2CO3Library/build/zig-jniLibs/debug --prebuilt-dir H2CO3Library/src/main/jniLibs

# 核验打包后的 APK（检查 8 个自研库、全部预编译库是否齐全、libbytehook/libc++_shared/libunpack200 是否齐全且 PT_INTERP 保留）
python H2CO3Library/native/tools/verify_native.py `
  --apk H2CO3/build/outputs/apk/debug/H2CO3Launcher-debug-1.2.1-x86_64.apk `
  --prebuilt-dir H2CO3Library/src/main/jniLibs --abis x86_64
```
检查项：ELF machine/class、`ET_DYN`、`DT_SONAME` 与文件名一致、所有 `PT_LOAD` `p_align >= 0x4000` 且 offset/vaddr 同余、无 `RPATH`/`RUNPATH`、`DT_NEEDED` 必需项与包内/system 闭包可解析、`VERNEED` 中 `LIBC*` 标签不高于 `LIBC_O`（minSdk 26）、与 `expected_exports.json` **精确相等**（非 `_` 导出零多余、必导零缺失）、`liblinkerhook.so` 必须含 `DF_1_GLOBAL`（`DT_FLAGS_1 & 0x2`）、`H2CO3LauncherBridge` 16 个 JNI 在 launcher/awt 并集命中、`libpojavexec` JNI 导出齐全、无未定义 `_glfw*` 内部符号。`--root` 模式下若请求的 `--abis` 有目录缺失或集合为空会直接判失败，杜绝空集误报通过。

### 7.4 Android 运行时冒烟测试：`run_smoke_test.py`

在真实 Android ART 上验证 8 个 `.so` 的运行时行为（区别于静态符号检查）：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
python H2CO3Library/native/tools/run_smoke_test.py `
  --libs-dir H2CO3Library/build/zig-jniLibs/debug --abi x86_64 --serial emulator-5554
```
工作原理与边界：
- 脚本使用 `javac` + SDK `d8.jar` + `aapt2` + `zipalign` + `apksigner` 在临时目录离线构建一个**独立的测试专用 APK**（包名 `org.h2co3.smoketest`，临时自签名 keystore），只包含被测的 8 个 Zig `.so`、配套 `libbytehook.so`/`libc++_shared.so` 和测试探针 `libsmokehelper.so`（Zig 源码 `tools/smoke/smokehelper.zig` 由 `zig build -Donly=smokehelper` 交叉编译，**绝不打入正式 H2CO3 APK / 默认构建产物**）。
- APK 内声明与生产完全同包名/同签名的 `H2CO3LauncherBridge`（Dalvik 侧）、`org.lwjgl.glfw.CallbackBridge`（含 `@CriticalNative` 8 个输入方法）、`org.lwjgl.glfw.GLFW`、`CriticalNativeTest`（含 `invokeTest()`），在被测设备上启动 `SmokeActivity` 依次执行 13 组测试用例，把逐项 PASS/FAIL 与原因写入应用私有目录 `files/smoke_result.txt` 并输出到 logcat（tag `ZigSmoke`），脚本通过 `run-as` 回收结果、保存 logcat 与重定向后的 `native.log` 并卸载测试包。
- 覆盖内容：8 个库 `System.loadLibrary` 与构造函数（`POJAV_ENVIRON`/`H2CO3LAUNCH_ENVIRON`）、`setenv`/`getenv` 与 `chdir` 返回值、严格按生产顺序的 `setH2CO3LauncherBridge` → `redirectStdio`（验证 pipe → logger pthread → Java `receiveLog` 回调收到 stdout 探针串）→ `setEventPipe` → `pushEvent`（按键与 Motion 字段精确校验）→ `h2co3LauncherWaitForEvent`/`h2co3LauncherPollEvent`、`dlopen` 有效/无效路径、`pojavexec_awt` 在 JRE 未启动时的 Dalvik 安全语义、`libpojavexec` Dalvik `JNI_OnLoad`（`CriticalNativeTest` 探测、8 个 `RegisterNatives` 注册与输入调用、`nativeSetGrabbing` → Java 回调）、`GLFW` 回调槽位往返与光标坐标读写、`libglfw` C 导出（`glfwGetPlatform()==0x60004`、版本 3.x、计时单调性、`glfwGetEGL*` 符号）、`driver_helper` 符号与 `checkAdrenoGraphics` 实跑、`patch_elf_soname` 把 `liblinkerhook.so` 的 SONAME 前 3 字节改写为 `007`、无构造函数的 `linkerhook` 加载、`awt_headless`/`awt_xawt` 加载与 GTK 桩返回值、`setLdLibraryPath` 更新 linker 搜索路径但不修改 `LD_LIBRARY_PATH` 环境变量（防回归用例 13）。

## 8. 最终实施与验证记录

本节记录本次迁移的最终落地结果（全部改动保留在工作区，**未执行 `git commit`**）。

### 8.1 源码与模块布局

自研 native 层已用 Zig 0.17.1 重写（无 `@cImport`，通过 `translate-c` 生成 `c` / `vk` 绑定模块，跨 `.so` 依赖用 `addObjectFile` 直接链入对象，EGL/GLES/Vulkan/OSMesa 均 `dlopen`/`dlsym` 动态加载）：

| 产物 | Zig 源文件（`H2CO3Library/native/src/`） | 非 `_` 导出数 |
| --- | --- | --- |
| `libh2co3_launcher.so` | `launcher/{main,state,events,logger,exit_trap,vulkan_info}.zig` | 28 |
| `libdriver_helper.so` | `driver/{main,nsbypass,adreno}.zig` | 6 |
| `liblinkerhook.so` | `linkerhook/main.zig` | 8 |
| `libawt_headless.so` | `xawt/headless.zig`（纯注释空模块，0 导出） | 0 |
| `libawt_xawt.so` | `xawt/main.zig`（链接 `awt_headless` 产生 `DT_NEEDED libawt_headless.so`） | 34 |
| `libpojavexec_awt.so` | `awt/main.zig`（保留与基线一致的安全语义桩） | 12 |
| `libglfw.so` | `glfw/{main,context,egl,osmesa,vulkan,window,keys,keytables_data,linux_keycodes,glfw_types,constants,state}.zig` | 146 |
| `libpojavexec.so` | `pojav/{main,environ,egl_loader,gl_bridge,hooks,input_bridge,jre_launcher,osm_bridge,osmesa_loader,virgl}.zig`（导出 51 函数 + `config`/`pojav_environ`/`potatoBridge` 3 个变量 = 54） | 54 |

公共基础模块位于 `src/common/`（`abi`/`arm64_decode`/`common`/`elf_patch`/`jni`/`log`/`utf`），FFI 头文件位于 `ffi/`。

旧 C/C++ 源码已删除：`H2CO3Library/src/main/jni/` 下受 git 跟踪的 **72 个文件**（37 个 `.c`、1 个 `.cpp`、32 个 `.h`、`Android.mk`、`Application.mk`）已全部删除，空目录 `src/main/jni` 已移除。原残留的两个构建/测试 C 工具也已全部改写为 Zig：`native/tools/elf_set_dt_flags1.zig`（宿主链接标志后处理工具）、`native/tools/smoke/smokehelper.zig`（仅按需 `-Donly=smokehelper` 构建的测试探针，**绝不进入默认构建产物、正式 APK/AAR**）。仓库跟踪的 C 语言文本仅剩 `native/ffi/common.h` 与 `native/ffi/vulkan.h` 两个**纯 `#include` FFI 头文件**（无任何实现代码，仅喂给 `zig translate-c` 生成系统 API 绑定），以及 `src/main/jniLibs/<abi>/` 下随仓预编译第三方 `.so`。

### 8.2 ABI、双 VM 与基线行为对齐要点

- **`JNI_OnLoad` / 双 VM（Dalvik ↔ 游戏 JRE）协议**：`libh2co3_launcher` 与 `libpojavexec` 保存 Dalvik VM；`libpojavexec` 第二次在 JRE 加载时走 `dalvikJavaVMPtr != vm` 分支且不重置 `pojav_environ`。`pojavexec`/`pojavexec_awt` 返回 `JNI_VERSION_1_4`，`h2co3_launcher`/`glfw` 返回 `JNI_VERSION_1_2`；`libglfw` 在 Dalvik 的 `JNI_OnLoad` 为空操作。
- **`DT_INIT_ARRAY`**：`libh2co3_launcher` 与 `libpojavexec` 恰有 1 个构造函数（Debug 与 ReleaseFast 均保留）；`liblinkerhook` 无构造函数，内部调用走已保存的真实 `dlopen` 函数指针，绝不自递归调用导出的拦截函数。
- **`liblinkerhook.so` 的 `-z global`**：旧 `Android.mk` 用 `LOCAL_LDFLAGS := -z global` 使 `android_dlopen_ext`/`dlopen_ext`/`android_load_sphal_library`/`load_sphal_library`/`atrace_get_enabled_tags` 等拦截符号进入全局符号作用域（`DT_FLAGS = 0x8`、`DT_FLAGS_1 = 0x3`）。Zig 0.17 的 `Compile`/`zig build-lib` 不透传 `-z global`，因此在 `native/build.zig` 中用宿主工具 `tools/elf_set_dt_flags1.zig` 对链接输出副本的 `PT_DYNAMIC` 表中 `DT_FLAGS_1` 原位或入 `DF_1_GLOBAL`（`0x2`），不改变文件大小与段布局。修复后所有 ABI/优化模式下 `DT_FLAGS_1 = 0x3`、`DT_FLAGS = 0x8`，与基线完全一致。
- **`libawt_headless.so` / `libawt_xawt.so` 零多余导出**：`headless.zig` 为空模块（0 导出）；`libawt_xawt.so` 通过链接目录 + `linkSystemLibrary("awt_headless", .{ .needed = true })` 建立 `DT_NEEDED libawt_headless.so`，精确复刻基线的 0 导出 / 34 导出。
- **补齐的原缺陷 / 未完成点**（native 重写范围内）：
  - `egl_loader`/`osmesa_loader`/`gl_bridge`/`osm_bridge`/`virgl` 完整实现 EGL / OSMesa / VirGL 符号动态解析与上下文桥接；
  - `driver/nsbypass.zig` + `arm64_decode.zig` 实现命名空间绕过（含 ARM64 指令解码）；`driver/adreno.zig` 实现 `checkAdrenoGraphics`；
  - `launcher/vulkan_info.zig`、`launcher/exit_trap.zig`（基于 bytehook hook `exit` 并提供 `atexit` 回退）、`launcher/logger.zig`（pipe + 日志线程 + Java `receiveLog` 回调）、`events.zig`（epoll 事件队列）；
  - `pojav/jre_launcher.zig` 的 `forkAndExec` 与 `launchJVM`、`pojav/hooks.zig` 通过 `RegisterNatives` 安装的 LWJGL `DynamicLinkLoader.ndlopen` 替换实现（含 `libvulkan.so` 预载/EMUI `dl_iterate_phdr` 规避处理）。
- **刻意的两处 Java 最小修正**（已用 JDK8 重编 `:LWJGL-POJAV:jar` 并打入 fat `assets/runtime/lwjgl/lwjgl.jar`，共 1645 个 class；另一独立运行时包 `assets/runtime/lwjgl-h2co3/lwjgl.jar` 属独立包未改动）：
  1. `LWJGL-POJAV/.../GLFW.java`：`keyDownBuffer` 由 317 扩为 318（消除最后一键越界），`glfwGetKey`/`glfwGetMouseButton` 增加上下界检查，`glfwGetTimerValue`/`glfwGetTimerFrequency` 由 `currentTimeMillis()`/`60` 修正为 `System.nanoTime()`/`1000000000L`。
  2. `H2CO3Launcher.java`：`FFmpegPlugin` 可用时设置 `POJAV_FFMPEG_PATH` 环境变量（优先 `libffmpeg.so`，回退 `ffmpeg`）。
  3. 同步更新了 `H2CO3/src/main/assets/runtime/lwjgl/version` 时间戳戳记，使 `RuntimeUtils.isLatest` 判定缓存过期并在旧设备安装新版后重新解压补丁版 `lwjgl.jar`。
  4. `H2CO3/build.gradle` 的 `packagingOptions.jniLibs.pickFirsts` 增加 `'**/libc++_shared.so'`，避免 NDK `libc++_shared.so` 与预编译目录中的同名库冲突。

### 8.3 Gradle / CI 接线结果

- `H2CO3Library/build.gradle` 移除 `externalNativeBuild.ndkBuild` 与 `prefab`（`ndkVersion` 固定也已移除，改由 `findNdkRootForZig` 从 `-PndkPath`/`ANDROID_NDK_HOME`/`<sdk>/ndk` 中选择最新已安装 NDK）。`buildZigNative<Cap>`（Exec）通过 `-Drequire-native=true` 调 `zig build`，传 `-Darch`/`-PnativeAbis` 映射的 ABI 子集、`-Doptimize`（Debug/ReleaseFast 或由 `-PzigOptimize` 指定），通过环境变量 `ZIG_GLOBAL_CACHE_DIR` 传全局缓存目录；每次执行前清空 `stagingDir`（`build/zig-jniLibs/<btName>`）避免 ABI 切换残留，并把 `stagingDir` 作为 `jniLibs.srcDir` 追加进 AGP（不覆盖 `src/main/jniLibs` 预编译库）。`extractBytehookAarForZig` 从 Maven `com.bytedance:bytehook:1.0.10` AAR 解出 `libbytehook.so` 链接输入（运行时 `libbytehook.so` 仍由 AGP 打包依赖提供）。`inputs` 覆盖 `native/src`、`native/ffi`、`native/build.zig` 和 `native/tools/elf_set_dt_flags1.zig`。
- `.github/workflows/H2CO3_main.yml` 两个构建 job 均已加入 `mlugg/setup-zig@v2`（0.17.1）和 `zig build test`；CI matrix 的 `arch`（`all`/`arm`/`arm64`/`x86`/`x86_64`）与 `build.gradle` 的 `zigAbis` 映射一致。

### 8.4 已通过的验证证据

1. **主机单测与全量交叉编译**：
   - `zig build test`、`zig build check-common` 全部 exit 0。
   - 不传 `-Donly` / `-Dlink-stubs-dir` 的全量 `zig build -Drequire-native=true`（4 ABI：`arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86`）在 `Debug` 与 `ReleaseFast` 下均 exit 0。
   - **内存受限主机提示**：在物理内存约 7.4 GB 的构建机上，默认高并发 `zig build -Doptimize=ReleaseFast` 交叉编译 LLVM 后端曾触发 `OutOfMemory`；改用 `-j1`（或 `-j2`）后 4 ABI `ReleaseFast` 全部稳定 exit 0。若本机内存较小，可在仓库外用包装脚本把 `-j1` 传给 `zig build`（通过 `-PzigPath` 指定）。
2. **64 个自研 `.so` 静态审计（8 库 × 4 ABI × Debug/ReleaseFast）**：
   - `verify_native.py` 全部通过：SONAME 正确、16KB `PT_LOAD` 对齐（`p_align >= 0x4000` 且 offset/vaddr 同余）、无 `RPATH`/`RUNPATH`、`DT_NEEDED` 闭包完整（含 `libglfw`/`libpojavexec` 对 `libh2co3_launcher.so` 和 `libdriver_helper.so` 的依赖、`libawt_xawt` 对 `libawt_headless.so` 的依赖、`libbytehook.so` 依赖）、`VERNEED` 仅 `LIBC`/`LIBC_N`（满足 `minSdk 26`）、非 `_` 导出与 `expected_exports.json` **精确相等**、`liblinkerhook.so` 的 `DT_FLAGS_1` 均为 `0x3`（含 `DF_1_GLOBAL=0x2`），`DT_NEEDED` 与原 C++ 基线一致为 `libm.so`/`libdl.so`/`libc.so`/`libc++_shared.so`（32/32 组 `DT_NEEDED` 与原 C 基线逐集合相等，0 差异）。
   - `libc++_shared.so` 拷入各 ABI 产物目录供 `libshaderconv.so`/`libvgpu.so` 等预编译库使用。
3. **Android 15（API 35, x86_64）模拟器运行时冒烟**：`run_smoke_test.py` 对修复后的 8 库输出 `SUMMARY: passed=13 failed=0` 与 `ALL_TESTS_PASSED`（13/13，含 `setLdLibraryPath` 不改 `LD_LIBRARY_PATH` 环境变量的防回归用例）。
4. **Gradle 构建与打包产物核验**：
   - `:H2CO3Library:assembleDebug`、`:H2CO3Library:assembleRelease -Darch=x86_64`、`:H2CO3:assembleDebug -Darch=x86_64` 均 `BUILD SUCCESSFUL`。
   - 全 ABI Release 打包：`./gradlew assembleRelease -Darch=all`（`-Darch=all` 不启用 ABI 分包，产出通用包）。本机没有发布密钥 `koishi_app_key.jks`（别名 `app_key`）的口令（`H2CO3_KEYSTORE_PASSWORD` 仅存于 GitHub Secrets，本机 `local.properties` 无 `pwd`），直接运行会在 `:H2CO3:packageRelease` 报 `SigningConfig "H2CO3Key" is missing required property "storePassword"`（此前的所有 Release native/AAR/合并/剥离/lint 任务均已通过）。改用临时目录中的 init script（`--init-script`）将 `H2CO3Key` 的字段指向仓库自带 `h2co3-debug.jks` 后（不改仓库任何文件），`BUILD SUCCESSFUL`，产出 `H2CO3/build/outputs/apk/release/H2CO3Launcher-release-1.2.1-all.apk`（加入 `libzrender.so` 后最终通用包约 220.2 MB）：`lib/` 下 4 个 ABI 各包含对应预编译库全集 + 9 个自研 Zig 库（含 `libzrender.so`）+ `libbytehook.so` + `libc++_shared.so`（已实测 4/4 ABI 包内均存在，满足 `liblinkerhook.so` 的 `DT_NEEDED libc++_shared.so` 与预编译库需求）。最终 APK 已用 `verify_native.py --apk ... --prebuilt-dir ... --repo-root ... --abis <4 ABI>` 全 4 ABI 复核通过（含 16KB `PT_LOAD` 对齐、SONAME、无 RPATH/RUNPATH、`liblinkerhook` `DT_FLAGS_1=0x3`、9 库非 `_` 导出与 `expected_exports.json` 精确一致）；另外独立复核了 APK 内（AGP strip 后）8 个原自研库共 **32 组 `DT_NEEDED` 与原 C 基线 0 差异**、`libzrender.so` 4 ABI 各 **127** 个非 `_` 导出。**该 APK 为临时 Debug 密钥测试签名，不能覆盖官方正式签名包（需先卸载官方包或注入 `H2CO3_KEYSTORE_PASSWORD` 重签）。**
   - `H2CO3/build/outputs/apk/debug/H2CO3Launcher-debug-1.2.1-x86_64.apk`（约 199MB）经 `verify_native.py --apk ...` 通过：`lib/x86_64/` 下恰 **31 个 `.so`**（21 个预编译含 `libunpack200.so` + 8 个 Zig 库 + `libbytehook.so` + `libc++_shared.so`；`useLegacyPackaging true` 下未压缩存储为预期配置），`libc++_shared.so` 无重复冲突；APK 内 `liblinkerhook.so` `DT_FLAGS_1 = 0x3`、`DT_FLAGS = 0x8`；AGP `stripReleaseDebugSymbols` 后的 Release staging 同样通过 `verify_native.py`；APK 内 `assets/runtime/lwjgl/lwjgl.jar` 与重打包 fat jar 字节一致。
5. **真实 APK 安装与设备加载验证**（模拟器 `emulator-5554`）：
   - `adb install -r -t` 安装 `org.koishi.launcher.h2co3.debug` 成功；`am start -W` 冷启动 `SplashActivity` `Status: ok`（`LaunchState: COLD`），进入 `WelcomeFragment`，进程持续存活，`logcat -b crash` 为空；应用 `nativeLibraryDir` 解压出全部 31 个 `.so`。
   - 用 `app_process64` 通过 `PathClassLoader(base.apk, nativeLibraryDir)`（线程先 `Looper.prepare()` 以满足 `CallbackBridge` 静态初始化对 `Choreographer.getInstance()` 的要求）按序 `System.loadLibrary` 依次加载 `h2co3_launcher`、`driver_helper`、`linkerhook`、`glfw`、`awt_headless`、`awt_xawt`、`pojavexec_awt`、`pojavexec` 共 8 个库全部成功，输出 `REAL_APK_ALL_8_LIBS_OK`、退出码 0（包含 `pojavexec` Dalvik 侧 `JNI_OnLoad` 与 8 个 `RegisterNatives`）。
   - 验证完成后已卸载测试调试包 `org.koishi.launcher.h2co3.debug`、删除 `/data/local/tmp` 探针文件并确认模拟器上无任何残留 `h2co3` 测试包（冒烟测试脚本亦会自动卸载 `org.h2co3.smoketest`）。
6. **真机反馈 `launchJVM` 内部 re-exec `EACCES` 回归的定位与修复验证**：
   - 真机现象（ZTE Axon 30 5G，`arm64`，Android SDK 37）：游戏启动在 `Hook success` 后立即打印 `Permission denied` / `Error: trying to exec <JAVA_HOME>/bin/java. Check if file exists and permissions are set correctly.` 并 `OpenJDK exited with code : 1`（exit trap 捕获到 `libjli` 调用的 `exit(1)`）。
   - 根因：通过反汇编 JRE21 自带 `libjli.so` 的 `CreateExecutionEnvironment` 确认，当 `getenv("LD_LIBRARY_PATH")` 包含含 `libjvm.so` 的 `lib/server`/`lib/client` 条目、但其首项又不是 `<jre>/lib/server` 时，`libjli` 会判定 `mustsetenv: TRUE` 并用 `execve` 重新执行 `argv[0]`（`<JAVA_HOME>/bin/java`）。原版 C 的 `setLdLibraryPath` **只调用 `android_update_LD_LIBRARY_PATH`**（仅改 linker 命名空间搜索路径，不改环境变量），因此 `LD_LIBRARY_PATH` 保持 `setEnv` 写入的 `/system/lib64:...`（不含 `lib/server`），`mustsetenv: FALSE` 在进程内启动 JVM。Zig 重写时多加了 `setenv("LD_LIBRARY_PATH", path_c, 1)`，而 `setLdLibraryPath` 收到的路径以 `<jre>/lib` 开头且含 `<jre>/lib/server`（`libjvm.so` 存在），恰好触发 `libjli` re-exec；`bin/java` 经 `createNewFile()` 解出无执行权限且高版本 Android 禁止 exec 应用数据目录文件，故返回 `EACCES`。
   - 修复：`native/src/launcher/main.zig` 的 `setLdLibraryPath` 彻底移除 `setenv("LD_LIBRARY_PATH", ...)`，与原版 C 一致只调用 `android_update_LD_LIBRARY_PATH`（符号缺失时仅打告警日志，不写 `LD_LIBRARY_PATH`）。修复后真机流程不再进入 re-exec；同时给 `run_smoke_test.py` 补了第 13 个防回归用例（先前 12 个用例仅声明未调用 `setLdLibraryPath`）。
   - 端到端红绿验证（在 `emulator-5554` x86_64 上用仓库真实 JRE21 `universal.tar.xz` + `bin-x86_64.tar.xz`，`bin/java` 权限设为与 Java `createNewFile()` 一致的 `0600`，通过 `app_process64` + `PathClassLoader(dex, natDir, ...)` 完整复刻 `setEnv` → `setUpJavaRuntime` → `setLdLibraryPath` → `VMLauncher.launchJVM`）：
     - 红（修复前 `libh2co3_launcher.so`）：`LD_ENV_CHANGED=true`，输出 `Error: trying to exec .../jre/bin/java.` / `Check if file exists and permissions are set correctly.` / `Permission denied`，进程退出码 `1`，与真机日志逐字一致。
     - 绿（修复后 `libh2co3_launcher.so`）：`LD_ENV_CHANGED=false`，不 re-exec，`libjli` 在进程内加载 `libjvm.so` 启动 JRE21 HotSpot 并执行 Java 主类输出 `HELLO_JLI_MAIN_OK java.version=21.0.1-internal`、`LAUNCH_JVM_RETURNED=0`，退出码 `0`。
     - 重跑 `assembleRelease -Darch=all`（沿用 Debug 密钥临时签名 init script）后，从新 APK 解出的 AGP strip 后 `lib/x86_64/libh2co3_launcher.so` 复跑上述绿侧测试同样通过；`verify_native.py --apk ...` 全 4 ABI 通过。

### 8.5 未覆盖边界（如实说明）

以下场景超出了本次自动化验证环境的能力范围，尚未实跑验证：

- **真实 Minecraft 游戏对局**：未启动实际 Minecraft 版本进入游戏世界（涉及账号/游戏资产、完整 JRE 运行时与渲染管线联调）。
- **ARM 真机与真实 GPU 驱动栈**：所有设备验证均在 x86_64 模拟器（4KB 页）上完成；`arm64-v8a`/`armeabi-v7a`/`x86` 仅做了交叉编译与 ELF 静态审计，未在 ARM 物理设备或 16KB 页物理设备上运行。
- **Turnip / Adreno 驱动命名空间绕过实跑**：`nsbypass` 与 `driver_helper` 的符号、`checkAdrenoGraphics` 与链接标志已在模拟器验证，但未在搭载 Adreno GPU 并加载 Turnip 驱动的真机上验证命名空间隔离绕过效果。
- **JRE 内实际 OpenGL/Vulkan 渲染与 AWT 画面**：`libpojavexec` 第二次在 JRE `JNI_OnLoad` 的分支逻辑、`launchJVM` 之后的完整 Minecraft 渲染循环、以及 JRE 内 AWT 渲染（`pojavexec_awt` 在非 Dalvik 或 `pojavexec` JRE 环境下的完整帧上屏）未做实机画面验证（注：`launchJVM` 本身拉起真实 JRE21 `libjli`/`libjvm` 在进程内启动 JVM 并运行 Java `main` 已在 x86_64 模拟器端到端验证通过，见 8.4 第 6 项；ARM 真机上的 `launchJVM` 待用户安装修复后的包复测）；`libawt_xawt`/`libpojavexec_awt` 保留的安全语义桩与基线行为一致，本身即为刻意桩实现而非未完成遗漏。
- **CI 远端执行**：`.github/workflows/H2CO3_main.yml` 已更新但尚未在 GitHub Actions 远端跑过。

---

## 9. 第 9 个自研库 `libzrender.so`（从零编写）与依赖库下载不全 Bug 修复

### 9.1 `libzrender.so` 定位、边界与接线

- **从零编写的纯 Zig 原生渲染器**（`H2CO3Library/native/src/zrender/main.zig`、`glsl.zig`），不包装、不链接、不内嵌 GL4ES / Zink / OSMesa / ANGLE，也不使用 `ANativeWindow_lock` 做 CPU 像素拷贝上屏。所有 OpenGL 命令直接转发给设备系统原生 GLES 驱动（`libGLESv3.so`），呈现走原生 `libEGL.so` 的 `ANativeWindow` EGL window surface（`eglCreateWindowSurface` + `eglSwapBuffers`），GPU 交换链直接上屏。
- **SONAME 与导出契约**：`DT_SONAME = libzrender.so`；非 `_` 前缀 defined 动态符号精确 **127 个**，与 `expected_exports.json` 精确相等（零多余、零缺失），包含窗口/平台所需的 `glXGetProcAddress`、`glXGetProcAddressARB` 等入口以及核心 GL/GLES 入口包装；其余 Minecraft/LWJGL 请求函数经 `glXGetProcAddress`/`dlsym` 落回系统 `libGLESv3.so`。`DT_NEEDED` 仅 `libdl.so`、`libEGL.so`、`libGLESv3.so`、`liblog.so`、`libc.so`。同样满足 16KB `PT_LOAD` 对齐、无 `RPATH`/`RUNPATH`、`-z defs`。
- **GLSL / 桌面 GL 兼容层（`glsl.zig`）**：
  - 对外报告 `GL_VERSION = "3.3.0 zrender"`、`GL_SHADING_LANGUAGE_VERSION = "3.30"`；在 `glShaderSource` 内把桌面 `#version 330` GLSL 转换为 Android 原生 GLES 可编译的着色器（去除桌面 `#version` 指令、改写 token/限定符、两遍隐式 `int`→`float` 字面量/表达式转换且不换行、`texelFetch` 重映射），使只提供桌面 GLSL 3.30 源码的模组/游戏可直接在原生 GLES 驱动上编译链接。
  - 支持客户端数组/桌面兼容路径到 VBO/VAO 的适配；`glDrawElementsBaseVertex` 在 ES ≥ 3.2 且指针非空时直通原生实现，否则自动走软件 u32 EBO 回退（`ZRENDER_FORCE_BV_FALLBACK=1` 可强制测试回退路径）。
- **纹理缓冲对象（TBO）**：设备 GLES ≥ 3.1 时直接走原生 TBO；GLES 3.0 设备（如 x86_64 模拟器 SwiftShader）自动使用 256 像素宽影子 2D 纹理（`uploadTboShadow` + `refreshTbosForBuffer`）模拟 TBO 读取。
- **GLFW / Java / 资源接线**：
  - `src/glfw/egl.zig`：`isZRender()`（`LIBGL_NAME`/`LIBEGL_NAME` 指向 `libzrender`）时禁用 ANGLE 分支，`first_name="libEGL.so"`，跳过 `gl4es_once`，`EGL_RENDERABLE_TYPE=EGL_OPENGL_ES3_BIT_KHR`，`libgl_es=3`，绑定 `EGL_OPENGL_ES_API`。
  - Java：`H2CO3LauncherConfig.Renderer` 新增 `RENDERER_ZRENDER("ZRender:libzrender.so:libEGL.so")`；`H2CO3Launcher.java` 增加对应 `LIBGL_NAME`/`LIBEGL_NAME` 环境变量分支；`RendererUtil.kt` 将 position 6 映射到渲染器菜单第 7 项 `settings_h2co3Launcher_renderer_zrender = "ZRender (Native GLES3, OpenGL 3.3)"`（`strings.xml`）。
  - `libzrender.so` 随 `build.zig` 自动安装进 `<staging>/<abi>/libzrender.so`，由 `buildZigNative<Cap>` 打包进 APK 4 个 ABI（`src/main/jniLibs` 预编译库不覆盖）。

### 9.2 指针 ↔ Java `long` 位模式修复（≥2^63 地址 panic）

Java `long` 传原生指针（或 `dlopen`/`dlsym`/EGL 句柄返回值转回 `long`）时，64 位地址可能 ≥ 2^63；Zig 中 `@intCast` 会把负 `jlong` 视为越界并触发 `integerOutOfBounds` panic。已在以下位置统一改为无损位模式转换（32 位目标先 `@truncate` 到显式 `usize` 变量再 `@ptrFromInt`）：
- 转 `long` 返回 Java：`@as(c.jlong, @bitCast(@as(u64, @intFromPtr(p))))`（`launcher/main.zig` `dlopen`、`pojav/hooks.zig` `ptrToLong`）。
- 从 `long` 取指针：`const addr: usize = @truncate(@as(u64, @bitCast(jval)));` 后 `@ptrFromInt(addr)`（`pojav/main.zig` Vulkan handle、`pojav/input_bridge.zig`、`glfw/main.zig` `ndlopen_bugfix`）。

### 9.3 `libzrender.so` 实测证据（x86_64 模拟器，SwiftShader GLES 3.0）

- **原生像素与 GL 语义测试**（`run_zr_native_test.py`，直接加载 `libzrender.so`）：
  - 默认路径与 `ZRENDER_FORCE_BV_FALLBACK=1` 强制软件 BaseVertex 回退路径两轮均为 `checks=208 failures=0 shaders=85/85 linked=34/34`、`ZRENDER_NATIVE_TEST_PASSED`。
- **Minecraft 真实着色器源码转换验证**：765/765 个 MC 着色器变体经 `glsl.zig` 转换后在原生 GLES 编译通过；640 组真实 `(vsh, fsh)` 配对达到 **1280/1280 编译通过、640/640 链接通过**。
- **真实 LWJGL 端到端测试**（`run_zr_lwjgl_e2e.py`，游戏 JRE21 + LWJGL 走 `libglfw.so` + `libzrender.so` + 原生 `libEGL.so` window surface）：**`ZRENDER_LWJGL_E2E_PASSED checks=13`** —— 创建 OpenGL 3.3 core forward-compatible 窗口、GL 3.3 及以下版本入口可用而 4.0+ 与桌面专属扩展为 false、`GL_VERSION`/`GLSL` 伪装正确、`glfwGetProcAddress` 与 LWJGL FunctionProvider 解析 `glDrawElementsBaseVertex` 地址一致、GL20 `glShaderSource` 转换 `#version 330` 后编译成功、VAO 创建、`glClear` 无 GL 错误、`glfwSwapBuffers` 原生窗口交换成功。上述测试在最终 ReleaseFast 重编后再次复跑通过。

### 9.4 性能来源与诚实能力边界

- **性能提升来源**：① 直接调用手机自带 GPU 厂商原生 GLES 驱动（Adreno/Mali 的硬件编译器与优化器，而非经 GL4ES 把桌面固定管线/立即模式在 CPU 侧模拟翻译）；② 使用原生 EGL window surface 交换链（`eglSwapBuffers` 由 GPU/SurfaceFlinger 合成上屏），完全消除 OSMesa/软渲染路径里 CPU 光栅化 + `ANativeWindow_lock` + 逐帧 CPU 像素 `memcpy` 的开销；③ 无桌面固定管线模拟层的额外 CPU 开销与内存拷贝。
- **这不是从零编写 GPU 硬件驱动**：GPU 内核驱动、用户态硬件 GLES 编译器/驱动仍是手机系统自带的（如 Qualcomm Adreno KGSL/ kgsl + `libGLESv3_adreno.so`）。ZRender 重写的是**安卓上的 OpenGL 入口/窗口/EGL 桥接与 GLSL 翻译层**。
- **适用与不适用场景**：面向本身使用现代 OpenGL 3.3 core / shader 管线的游戏与模组（在 ES 驱动上直跑收益最大）；**重度依赖 GL1/GL2 固定管线**的老游戏或老模组在固定管线模拟路径上仍建议用 GL4ES。
- **未在真机验证的路径**：测试环境只有 x86_64 模拟器（SwiftShader GLES 3.0），因此 **GLES ≥ 3.1 原生 TBO 直通**与 **GLES ≥ 3.2 原生 `glDrawElementsBaseVertex` 直通**分支未在用户的 ZTE Axon 30 5G（Adreno 650）真机上实跑（Adreno 650 支持 ES 3.2，预期命中原生直通，但仍需真机验证）。此外真实 Minecraft 完整进世界的长时间帧率稳定性尚未做账号内实机对局测试。

### 9.5 依赖库下载不全 Bug（根因与红→绿修复证据）

- **根因**（提交 `d47a989` “Sync changes to the FCL” 引入回归）：
  1. `GameLibrariesTask` 删除了 `@Override public List<Task<?>> getDependencies() { return dependencies; }`。基类默认返回空集合后，子任务列表从不被任务执行器调度，但父任务自身仍返回成功——结果是**大量依赖库根本没下载却显示安装完成**。
  2. `shouldDownloadLibrary` 在 `integrityCheck == false`（普通启动）时对已存在文件直接 `return false`（跳过下载），连 **0 字节文件、半截下载的截断 `.jar`、损坏 ZIP** 都不再重下。
  3. `LibraryDownloadTask` 命中本地缓存目录时无条件 `cached = true` 并直接复制损坏缓存（例如只有 `PK\x03` 3 字节头的坏 zip），污染目标库目录。
- **修复内容**（保持最小改动，不动 OptiFine 1.20.4 `mods.toml` 相关补丁）：
  - `GameLibrariesTask.java`：恢复 `getDependencies()` 返回 `dependencies`；`execute()` 开头 `dependencies.clear()` 保证重复执行幂等不重复追加；`shouldDownloadLibrary` 对 `!file.isFile() || file.length() == 0` 一律重下，并在文件存在时**始终**校验 SHA-1（有 hash 值时）/`checksums` 列表以及 `.jar`/`.zip` 的 `ZIP_INTEGRITY_CHECK_HANDLER` ZIP 结构完整性，摘要 IO 异常也视为需重下。
  - `LibraryDownloadTask.java`：从缓存复制前新增 `isCachedLibraryValid()` 检查（非空 + SHA-1/`checksums` 匹配 + ZIP 完整性），校验通过才置 `cached = true`，失败打 warning 并继续走网络下载。
- **红 → 绿测试证据**（可复现运行器已入库，不依赖 Gradle 单元测试里的 `android.jar` 桩限制）：
  - 位置：`H2CO3Library/native/tools/download_regression/`（`GameLibrariesTaskTest.java` 5 个 JUnit4 测试，内置 `HttpServer` 提供真实 zip jar 与损坏响应；`run_download_regression.py` + `android_test_stubs/`）。
  - 运行命令：`python H2CO3Library/native/tools/download_regression/run_download_regression.py`（脚本自动编译 debug classes 与 `git show HEAD:` 的未修复类做 classpath 遮蔽对照，并校验红/绿预期结果，输出 `DOWNLOAD_RED_GREEN_VERIFIED`）。
  - **RED（HEAD 未修复类）**：exit=1，`Tests run: 5, Failures: 5`（① `getDependencies()` 返回 0 而非 2；② 缺失库经执行器未下载；③ `integrityCheck=false` 下 0 字节 jar 不重下；④ 已存在截断 jar 不重下（74 vs 148 字节）；⑤ 3 字节坏缓存被当 `cached` 复制）。
  - **GREEN（修复后类）**：exit=0，`OK (5 tests)`。
  - 注：测试故意放在 `native/tools/download_regression/` 而非 `src/test`，因为测试需要具体可实例化的 `android.content.Context` 行为替身与 JDK 的 `com.sun.net.httpserver.HttpServer`，放在 `src/test` 会触发 AGP `android.jar` 抽象类/缺包编译错误而破坏 `./gradlew test`；因此 `H2CO3Library/build.gradle` 的 `dependencies` 未新增任何测试依赖。


## 10. 真机 ZRender 启动崩溃修复（Pojav 后端 `Failed to initialize GLFW`）

- **现象与根因**：ZTE Axon 30 5G（Android SDK 37，arm64，MC 1.21.11）选择 ZRender 启动即抛 `java.lang.IllegalStateException: Failed to initialize GLFW, errors: `。主界面默认入口未将 `H2CO3LauncherBridge.BACKEND_IS_H2CO3` 置为 `true`，实际走 Pojav 后端（`assets/runtime/lwjgl/lwjgl.jar` 的 `GLFW` 绑定 `libpojavexec.so` 的 `pojavInit` 等函数指针）。`H2CO3Launcher.addRendererEnv` 的 `RENDERER_ZRENDER` 分支此前只设置 `LIBGL_*` 后直接 `return`，漏设 `POJAV_RENDERER`；`libpojavexec.so` 的 `pojavInitOpenGL` 在 `POJAV_RENDERER` 未设置时直接返回 `0`，导致 `glfwInit()` 返回 false（桩 `glfwGetError` 恒返回 0，故 `errors:` 为空）。
- **修复内容**（未新增任何导出符号，未改动 `GLFW.java`、`lwjgl.jar`、`lwjgl/version`）：
  1. `H2CO3Library/src/main/java/org/koishi/launcher/h2co3launcher/H2CO3Launcher.java`：`RENDERER_ZRENDER` 分支在 `!BACKEND_IS_H2CO3` 时补充 `POJAV_RENDERER=zrender` 与 `POJAVEXEC_EGL=libEGL.so`（保留原 `LIBGL_*` 供 H2CO3 后端与识别兜底使用）。
  2. `H2CO3Library/native/src/pojav/main.zig`：新增私有 `isZRenderRenderer()`（识别 `POJAV_RENDERER=zrender`、`LIBGL_STRING=ZRender` 或 `LIBGL_NAME` 以 `libzrender.so` 结尾），在 `POJAV_RENDERER` 缺失报错之前优先命中 ZRender 分支：设置内部 `configRenderer = RENDERER_GL4ES` 并复用现有原生 EGL `gl_bridge` 表（`tbl.init` + `tbl.setup_window`），输出 logcat 标记 `ZRender renderer active: initializing native EGL bridge`。GL 函数地址仍由 LWJGL `GL$1` 通过 `libzrender.so` 的 `glXGetProcAddress` 解析，不走 GL4ES 渲染。
  3. `H2CO3Library/native/src/pojav/gl_bridge.zig`：新增私有 `isZRenderBridge()`，ZRender 模式下 `eglChooseConfig` 的 `EGL_RENDERABLE_TYPE` 取 `EGL_OPENGL_ES2_BIT | 0x40`（`EGL_OPENGL_ES3_BIT_KHR`），配合 `LIBGL_ES=3`（`EGL_CONTEXT_CLIENT_VERSION=3`）避免 Adreno 因 ES2-only config 报 `EGL_BAD_MATCH`。
- **本地验证（未做模拟器/ADB 测试，交由用户真机自测）**：
  - Zig 0.17.1 以 `-j1` 完成 4 ABI（`arm64-v8a`/`armeabi-v7a`/`x86_64`/`x86`）`ReleaseFast` 交叉编译，Gradle `:H2CO3:assembleRelease` `BUILD SUCCESSFUL`。
  - `verify_native.py`（staging 与 `--apk`）与 `verify_apk_dynamic.py` 全部通过：4 ABI 导出符号集合与 `expected_exports.json` 完全一致（`libpojavexec.so` 精确 54 个 = 51 个 `export fn` + 3 个导出全局变量 `config, pojav_environ, potatoBridge`，与改动前完全一致；`libzrender.so` 精确 127 个），`DT_NEEDED` 与原 C 基线一致，无 `RPATH`/`RUNPATH`，16KB `PT_LOAD` 对齐，`liblinkerhook.so` `DT_FLAGS_1` 含 `DF_1_NOW`，`libc++_shared.so` 与全部原预置 `.so` 均在包内。
  - 直接解包最终 APK 验证：4 ABI 的 `libpojavexec.so` 均含新 ZRender 分支日志字符串，DEX 含 `POJAV_RENDERER`/`POJAVEXEC_EGL`/`zrender`。


---

## 11. ZRender 第二轮真机修复：`samplerBuffer` 在 GLES 3.1 下缺少 `GL_EXT_texture_buffer` 声明（2026-12-27）

- **现象**：用户 ZTE Axon 30 5G（SM8350 / Adreno 660，Android SDK 37，arm64，MC 1.21.111）选 ZRender 启动，GLFW、`pojavInit`、原生 EGL 上下文与 `libzrender.so` 加载均成功，随后所有 core shader 编译失败并报 `Failed to load required shader programs`（exit code -1）。Adreno 驱动报错：`ERROR: 0:11/12/13: 'samplerBuffer'/'isamplerBuffer'/'usamplerBuffer' : requires extension GL_EXT_texture_buffer to be enabled`，部分 shader（如 `CloudFaces`）还在 `0:18` 报 `isamplerBuffer`。
- **根因**：
  1. 按 GLES 规范与 NDK 头文件（`GLES3/gl31.h` 无 TBO，`GLES3/gl32.h` 才引入 `GL_TEXTURE_BUFFER`/`glTexBuffer`），TBO 在 **GLES 3.2 / GLSL ES 3.20 才进核心**；GLES 3.1 下必须同时具备 `GL_EXT_texture_buffer`（或 `GL_OES_texture_buffer`）扩展，且在 GLSL 源里写 `#extension ... : require`。
  2. Khronos `EXT_texture_buffer` 规范 Dependencies 明确要求 **OpenGL ES 3.1 + GLSL ES 3.10**（因此 `#version 310 es` 下开扩展合法，不能放进 `#version 300 es`），且规定 `samplerBuffer`/`isamplerBuffer`/`usamplerBuffer` **无默认精度**，必须显式写 `precision highp ...`。
  3. 原 `main.zig` 错误地把 `native_es_major >= 3 && native_es_minor >= 1` 当成原生 TBO 可用（`native_tbo_ok`），`glShaderSource` 在 ES 3.1 下选 `.es310` 并无条件输出 `HeaderEs310Extra` 的 3 行 `precision highp [i/u]samplerBuffer;`（恰好对应报错行 11/12/13），却没写 `#extension GL_EXT_texture_buffer`。同时 `zrender` 把 `GL_VERSION` 伪装成 `3.3.0 zrender`，MC 按桌面 GL 3.3 认为 TBO 是核心特性，原 shader 直接写 `uniform isamplerBuffer ...` 不带 `#extension`。
- **修复内容**（未新增任何 `export fn`，未改 JNI/SONAME/导出表）：
  1. `H2CO3Library/native/src/zrender/glsl.zig`：`Target` 调整为 `.es300` / `.es310`（无扩展兜底：替换为 `sampler2D`/`isampler2D`/`usampler2D` 并把 2 参 `texelFetch(s, i)` 改写为 256 宽 2D 阴影纹理的 `texelFetch(s, ivec2((i) & 255, (i) >> 8), 0)`，不输出任何 `samplerBuffer` 字样和 precision）、`.es310_ext`（`#version 310 es` 后紧接 `#extension GL_EXT_texture_buffer : require`，再输出 precision 与 TBO precision，保留原生 `samplerBuffer` 与 2 参 `texelFetch`）、`.es310_oes`（同理使用 `GL_OES_texture_buffer`）、`.es320`（`#version 320 es` 原生核心 TBO，无需 `#extension`）。修正 `textureSize` 类型推导使 `samplerBuffer`/`isamplerBuffer`/`usamplerBuffer` 返回标量 `int`（区分新增 `.isamplerbuffer`/`.usamplerbuffer`），`texelFetch` 参数不做隐式 int->float 转换。
  2. `H2CO3Library/native/src/zrender/main.zig`：`ensureContextProbed()` 直接通过原生 `N.glGetIntegerv(GL_NUM_EXTENSIONS)` + `N.glGetStringi(GL_EXTENSIONS, i)`（并以 `glGetString(GL_EXTENSIONS)` 兜底）遍历驱动真实扩展列表，并通过 `dlsym(libGLESv3.so)` + `eglGetProcAddress` 解析 `glTexBuffer` / `glTexBufferEXT` / `glTexBufferOES` 函数指针。据此设置 `native_tbo_ok` 与 `tbo_shader_target`：ES>=3.2 且有函数指针 -> `.es320`；ES>=3.1 且有 `GL_EXT_texture_buffer` -> `.es310_ext`；ES>=3.1 且有 `GL_OES_texture_buffer` -> `.es310_oes`；否则强制 `native_tbo_ok = false`、`tbo_shader_target = .es300`（即使上下文是 ES 3.1 也输出 `#version 300 es` 走 2D 阴影纹理兜底）。`glTexBuffer` 原生分支改为直接调用缓存的原生 `glTexBuffer` 函数指针；`lookupProc` 增加 `eglGetProcAddress` 兜底。logcat（tag `ZRender`）新增 `ZRender context probed: native GLES %d.%d, tbo_ext=%d, tbo_oes=%d, texBufferFn=%d, native_tbo=%d, target=%d` 便于真机确认所选路径。
- **本地验证（按用户要求未做模拟器/ADB 测试，交用户真机自测）**：
  - 主机单测：`zig test H2CO3Library/native/src/zrender/glsl.zig` 8/8 通过；`zig build test` 通过。
  - 交叉编译：Zig 0.17.1 `-j1` 4 ABI `ReleaseFast` 编译退出码 0；Gradle `:H2CO3:assembleRelease` `BUILD SUCCESSFUL`。
  - 静态审计：`verify_native.py`（staging 与 `--apk`）和 `verify_apk_dynamic.py` 全部通过（`DT_NEEDED` 与原 C 基线一致，`libzrender.so` `DT_NEEDED` 仍为 `libdl.so`/`libEGL.so`/`libGLESv3.so`/`liblog.so`/`libc.so`）。直接解包最终 APK 核对 4 ABI：`libzrender.so` 非 `_` defined `.dynsym` 精确 127 个且集合与 `expected_exports.json` 完全一致，包含 `GL_EXT_texture_buffer`/`GL_OES_texture_buffer`/`#extension GL_EXT_texture_buffer : require` 字符串；`libpojavexec.so` 精确 54 个导出；9 个 Zig 库无 `RPATH`/`RUNPATH`、16KB 对齐；`liblinkerhook.so` `DT_FLAGS_1 = 0x3`；`libc++_shared.so`、`libbytehook.so` 与全部 HEAD 预置 `.so` 均在包内。
