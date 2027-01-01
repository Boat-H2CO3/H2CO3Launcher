[English](../README.md) | 简体中文

# H2CO3Launcher

[![Android CI](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml/badge.svg)](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue.svg)](../LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-brightgreen.svg)](#环境要求)

**H2CO3Launcher** 是一款运行在 Android 上的 **Minecraft: Java Edition** 启动器，基于 Fold Craft Launcher、HMCL-PE、PojavLauncher、Boat 等开源项目生态衍生开发。内置 Java 运行时与原生兼容层，让桌面版 Minecraft 及各类模组加载器、整合包可以在 Android 设备上运行。

## 主要功能

- **多版本与多配置档案** — 支持多游戏目录隔离及每个版本独立设置。
- **模组加载器安装** — 支持官方版本及 Forge、NeoForge、Fabric、Quilt、OptiFine、LiteLoader。
- **整合包支持** — 支持从本地文件、CurseForge、Modrinth 等来源导入和安装整合包。
- **账号登录** — 支持微软 OAuth、离线账号以及 authlib-injector（Yggdrasil）认证。
- **游戏内容管理** — 管理模组、资源包、光影包、存档、数据包和截图，支持远程模组浏览、更新检查等。
- **下载源选择** — 支持官方源、最快可用源、镜像源（包括 BMCLAPI、MCBBS 等）。
- **Java 运行时** — 提供 Java 8 / 11 / 17 / 21 运行时资源，适配不同 Minecraft 版本。
- **可自定义操作方式** — 屏幕触控按钮、方向键、多种按钮样式、手柄映射以及键鼠操作。
- **多种渲染后端** — 可为全局或单个版本选择渲染器：
  - Holy GL4ES / GL4ES+（OpenGL 2.1）
  - VirGLRenderer（OpenGL 4.3）
  - VGPU（OpenGL 2.1+，仅支持 1.17 及以下）
  - Vulkan Zink（OpenGL 4.6）
  - Freedreno（OpenGL 4.6，支持 Adreno a616–a660）
  - 自定义渲染器插件

## 项目结构

| 模块 / 目录 | 说明 |
|---|---|
| `H2CO3` | Android 应用模块：Activity、UI 页面、游戏控制、设置界面及应用资源 |
| `fakefx` | 纯 Java 可观察属性库（原 `h2co3core.fakefx`），不依赖 Android |
| `core` | 启动器核心逻辑：游戏/下载/认证/模组/整合包，不依赖 Android UI |
| `native` | 原生 JNI/EGL 桥、plugins、keycodes 与 `native/src/main/jni` 原生 C/C++ 层（使用 Android ndk-build 构建：启动器 JNI 桥、GLFW/LWJGL 兼容层、驱动与 linker 辅助、EGL/OSMesa/VirGL 桥接） |
| `ui-kit` | 旧 UI 控件库（原 `H2CO3Library`）：自定义控件、旧对话框、文件浏览器、崩溃上报、3D 皮肤 |
| `app-core` | 从应用壳抽离的非 UI 应用逻辑：设置/配置/账号/下载源、游戏仓库与启动辅助、更新检查、文档 Provider、非 UI 工具类 |
| `ui-compose` | Compose 基础层：H2CO3 Compose 主题（色板/字体/动态取色）、通用组件（设置项、按钮、卡片、进度条与加载指示器）、fakefx `observeAsState` 状态适配器 |
| `feature-welcome` | Compose 首次启动流程（Welcome、EULA、存储权限、运行环境安装），以 `WelcomeStep` 状态机管理 |
| `feature-settings` | Compose 启动器设置页（语言、更新检测、缓存清理、日志导出、光标/菜单图标、下载源、下载并发数）、版本设置页（内存、渲染器/驱动/插件、Java/控制器、图标、高级参数）与关于/社区链接页、帮助文档索引页（分类、按语言过滤文章、刷新/重试）Compose 设置页外壳（五个标签页）与 Compose Java 管理对话框（版本列表与内置标记、选择/自动、删除确认及导入进度/操作外壳）与 Compose 启动器更新对话框（可滚动展示版本/日期/类型/更新说明，含忽略/网盘/更新/取消操作） |
| `feature-main` | Compose 启动器主界面（测试版提示、公告卡片、当前版本卡片与启动/Jar 操作、账户卡片）；单一 Compose 主壳（导航栏、顶栏操作与当前标签页宿主直出内容）；旧账户/版本选择对话框与游戏启动由宿主桥接保留 |
| `feature-manage` | Compose 管理页世界列表（显示全部筛选、刷新、世界条目的信息/数据包/导出操作）、模组更新页（更新候选列表、勾选、导出/更新/取消）、数据包列表页（数据包条目、启用勾选、行选择、启用/禁用/添加/移除/刷新）与本地模组列表页（搜索、启用勾选、选择操作、添加/检查更新/刷新、模组信息与回滚、远程标题与图标查询）及安装器列表页（已安装模组加载器条目、不兼容状态、安装/更换版本/移除、离线安装包导入）与管理主页（目录快捷入口与实例操作）及世界详情页（level.dat 基本信息、可编辑游戏规则/难度/玩家数据）与整合包导出类型选择页（MCBBS/MultiMC/服务端选项卡片）及整合包导出信息表单（名称/作者/版本、按类型显示的文件 API/JVM 参数/来源/MCBBS 帖号/最小内存/外置登录服务器/强制更新、导出目录与压缩包名）与整合包导出文件选择页（异步扫描目录树、三态复选框、展开/折叠、文件说明与白名单提交）与本地模组信息弹窗（从模组压缩包提取图标、名称/加载器与版本/文件名/描述/官网跳转）、模组回滚版本选择弹窗、世界导入重命名弹窗（提交期间禁用按钮、失败提示）与世界导出弹窗（校验世界名与压缩包名后开始导出），以及 Compose 管理页外壳（五个标签页）；文件选择与弹窗、更新任务与导出任务由宿主桥接保留 |
| `feature-version` | Compose 版本管理：版本选择弹窗（左侧目录列表的选择/删除/刷新/新建目录，右侧版本列表的图标、加载器徽标、整合包标签、模组数量、选择与删除，并随版本加载事件刷新）、版本重命名弹窗（名称输入、提交期间禁用操作、完成 future）、版本复制弹窗（名称合法性/冲突检查、复制设置勾选）与新建目录弹窗（名称/路径输入、目录选择按钮、空值与重名校验）；目录存储、目录选择、版本删除与复制回调由宿主桥接保留 |
| `feature-download` | Compose 下载功能：下载搜索页（来源/游戏版本/分类/排序选择、关键词搜索、分页结果卡片含图标/标题/标签/描述、加载/失败/重试与翻页控制、已安装模组标记、整合包安装与附加内容详情入口）、远程附加内容详情页（头部展示本地化标题/标签/描述、图标、MCMod 与官网链接，截图列表含加载/失败重试与空状态，可搜索的游戏版本列表含推荐版本并可进入版本列表，已安装模组标记）、远程版本列表页（版本名称、正式/快照与加载器标签、发布日期，选择后按宿主流程进入依赖详情或直接下载/另存为）、远程版本详情页（版本名称/标签/发布日期，按类型分组的依赖列表含本地化名称并可进入依赖详情，加载/失败重试与下载/另存为/取消操作）、整合包导入选择页（本地 .zip/.mrpack 文件选择与文档 URI 拷贝、远程 URL/清单下载入口）、本地/远程整合包导入表单（压缩包名称输入、整合包名称/版本/作者信息、描述弹窗、手动创建整合包提示与名称校验、安装确认与安装任务分发）、游戏/安装器版本列表页（共用 Compose 列表，支持正式/快照/历史筛选、安装游戏页的游戏版本搜索、远程刷新与加载/失败重试状态、版本卡片含加载器/类型图标、版本标签、日期与 Minecraft wiki 链接）、新建游戏安装页（实例名称输入与自动加载器后缀/手动修改保护、加载器兼容性列表含图标与兼容/不兼容/已选状态、移除与选择操作、Fabric API 提示与版本选择桥接、安装校验与任务弹窗分发）、下载页外壳（Compose 顶部标签栏覆盖游戏/整合包/模组/资源包/世界/光影包，每个标签页独立 Compose 路由栈承载页面与临时页导航、返回处理与档案/版本更新，并补齐光影包页面路由）附加内容下载文件名弹窗、远程整合包 URL 弹窗、Kotlin 侧整合包安装任务/弹窗辅助，以及 Compose 共用任务进度对话框（阶段列表含待处理/进行中/完成/失败图标与计数、活动任务进度条含本地化任务名、下载速度指示、取消操作与执行器停止自动关闭）；仓库查询、下载与页面跳转由宿主桥接保留 |
| `feature-controller` | Compose 手柄 Tab 外壳（自带 Compose 路由栈）、Compose 手柄上传临时页（元数据概览、QQ 群与分享入口）、Compose 手柄下载详情临时页（截图列表、作者/版本/设备/描述信息、历史版本对话框与最新版下载入口、Glide 图片加载）、Compose 手柄仓库搜索页（来源/语言/分类/设备筛选、普通与正则查询、远程手柄列表与 Glide 图标、更新检查）、Compose 手柄管理页（手柄列表的选择/删除、导入/创建/下载操作，选中手柄的名称/版本/作者/描述详情，上传/分享/编辑信息/编辑手柄操作）、Compose 手柄信息对话框（名称/版本/版本号/作者/描述校验、更多信息折叠开关）与 Compose 手柄上传分享对话框（元数据、语言/设备选择、图标/截图选择与 16 张上限）；文件导入、上传打包/分享与编辑 Activity 由宿主桥接保留 |
| `feature-account` | Compose 主账户对话框：账户列表（选中边框、头像/名称/类型绑定、便携存储切换、刷新进度、皮肤上传入口与删除）及认证服务器列表（添加/选择/删除与离线/Microsoft 创建账户入口）；Compose 认证服务器添加对话框（两步式 URL 输入/解析与元数据预览、加载时禁用操作、错误通知）；Compose OAuth 重新登录对话框（设备码事件复制到剪贴板、登录/取消操作与加载禁用状态、错误弹窗）；Compose 创建账户对话框（离线 / Microsoft / 认证服务器方式切换并持久化首选登录方式、离线用户名规则警告、服务器名称与主页/注册链接、凭据输入及登录/取消加载禁用状态）；Compose 角色选择对话框（头像/名称列表、取消按钮，登录工作线程阻塞等待选择结果）；Compose 经典账户密码重新登录对话框（用户名展示、密码输入、加载禁用的登录/取消及错误弹窗）；Compose 启动时登录失败对话框（认证失败后的重试/跳过/取消，以及凭据过期时的跳过/确认）；旧 3D 离线皮肤对话框保留在宿主桥接中；账户刷新、重新登录与皮肤上传任务编排由应用侧 AccountActions 处理 |
| `LWJGL-H2CO3` | H2CO3 后端使用的 LWJGL 绑定 |
| `LWJGL-POJAV` | Pojav 后端使用的 LWJGL 绑定 |
| `ZipFileSystem` | ZIP 文件系统辅助模块 |
| `Documents` | 附加文档（中文 README、黑名单等） |

## 环境要求

- **Android 8.0（API 26）及以上**
- **JDK 17**（CI 使用 Temurin 17）
- **Android SDK Platform 35**
- **Android NDK 27.0.12077973**（由 `native/build.gradle` 固定）
- Gradle 8.14.5 由 Gradle Wrapper 提供

## 从源码构建

```bash
# 构建全架构 Debug APK（all / arm / arm64 / x86 / x86_64）
chmod +x gradlew
./gradlew assembleDebug -Darch=all

# 构建指定架构的 Release APK
./gradlew assembleRelease -Darch=arm64
```

仓库中不再保存任何签名 keystore 或密码。Release 签名通过环境变量 `H2CO3_KEYSTORE_FILE`（`.jks`/`.p12` keystore 路径）、`H2CO3_KEYSTORE_PASSWORD` 以及可选的 `H2CO3_KEYSTORE_ALIAS` / `H2CO3_KEY_PASSWORD` 读取（也可写在 `local.properties` 的 `keystore.file`、`pwd`、`keystore.alias`、`key.password` 中）。Debug 构建使用 Android Gradle Plugin 默认 debug keystore。CI 中需配置 `H2CO3_KEYSTORE_BASE64` secret（release keystore 的 base64 内容）。本地构建还可在 `local.properties` 中配置 `curse.api.key` 和 `oauth.api.key`。

APK 输出目录为 `H2CO3/build/outputs/apk/`。

## CI 与下载

- **CI 工作流**：[`.github/workflows/H2CO3_main.yml`](../.github/workflows/H2CO3_main.yml)
  - Pull Request 与 `feat/**` 分支推送会构建全架构 Debug APK。
  - Tag 推送会构建 Release 矩阵并发布 APK 及 `SHA256SUMS.txt`。
  - Release 构建从 `H2CO3_KEYSTORE_BASE64` secret 解码 keystore，仓库中不保存 keystore。
- **正式发布**：[GitHub Releases](https://github.com/Boat-H2CO3/H2CO3Launcher/releases)
- **CI 产物**：[GitHub Actions](https://github.com/Boat-H2CO3/H2CO3Launcher/actions)

## 相关文档

- [English README](../README.md)
- [黑名单（中文）](./BLACKLIST.md)
- [Blacklist (English)](./BLACKLIST_en.md)

## 致谢与开源协议

本项目基于并参考以下开源项目开发：

- [HMCL](https://github.com/huanghongxun/HMCL)
- [HMCL-PE](https://github.com/huanghongxun/HMCL-PE)
- [FoldCraftLauncher](https://github.com/FCL-Team/FoldCraftLauncher)
- [Boat](https://github.com/AOF-Dev/Boat)
- [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher)
- [authlib-injector](https://github.com/yushijinhun/authlib-injector)
- 以及本项目使用的其他所有开源库。

本仓库采用 **GNU Affero General Public License v3.0（AGPL-3.0）** 开源，详情请查看 [LICENSE](../LICENSE)。上述上游项目各自适用其原始开源协议，所有修改与分发行为均需遵守对应协议。

> 本项目与 Mojang Studios、Microsoft 无关。Minecraft 是 Mojang Synergies AB 的商标。本启动器不包含 Minecraft 游戏本体。
