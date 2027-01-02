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
| `H2CO3` | Android 应用模块：Activity、应用主壳宿主、游戏控制及应用资源 |
| `fakefx` | 纯 Java 可观察属性库（原 `h2co3core.fakefx`），不依赖 Android |
| `core` | 启动器核心逻辑：游戏/下载/认证/模组/整合包，不依赖 Android UI |
| `native` | 原生 JNI/EGL 桥、plugins、keycodes 与 `native/src/main/jni` 原生 C/C++ 层（使用 Android ndk-build 构建：启动器 JNI 桥、GLFW/LWJGL 兼容层、驱动与 linker 辅助、EGL/OSMesa/VirGL 桥接） |
| `ui` | 统一 UI 模块（合并原 `ui-kit`、`ui-compose` 与全部 `feature-*` 模块；namespace `org.koishi.launcher.h2co3.ui`）：Compose 设计系统（`H2CO3ComposeTheme`、Material3 通用组件、Coil `H2CO3AsyncImage`）、生命周期安全 fakefx 桥（`observeAsStateWithLifecycle`）、去窗口化弹窗基座（`H2CO3ComposeDialog` + `H2CO3DialogCenter`）、`Navigation Compose` + `LauncherNavigator`、全部启动器 Compose 页面与业务弹窗，以及保留的平台边界（文件浏览器桥、崩溃上报、3D 皮肤渲染器、基于 `AppCompatActivity` 的 `BaseActivity`）与共享资源 |
| `LWJGL-H2CO3` | H2CO3 后端使用的 LWJGL 绑定 |
| `LWJGL-POJAV` | Pojav 后端使用的 LWJGL 绑定 |
| `ZipFileSystem` | ZIP 文件系统辅助模块 |
| `Documents` | 附加文档（中文 README、黑名单等） |

## Compose UI 设计规范

启动器界面已全部采用 Jetpack Compose（Material3），集中在统一 `:ui` 模块（应用主壳桥接在 `:H2CO3`）。界面面向横屏手机、平板、折叠屏、分屏与自由窗口设计，而非按手机竖屏写死尺寸：

- **响应式重排优先于竖屏固定尺寸**：双栏页面与弹窗使用 `BoxWithConstraints` 配合 `H2CO3ResponsivePolicy` 阈值（主分栏通常 `600.dp`，详情分栏 `520.dp`）在宽窗口左右分栏、窄窗口上下重排；主内容用 `widthIn(max = 960/1100/1200.dp)` 限制最大行宽，避免平板超宽拉伸。
- **弹窗尺寸有界、底栏固定**：弹窗统一设置 `DialogProperties(usePlatformDefaultWidth = false)`，用 `widthIn` / `heightIn` 约束最大宽高（`H2CO3ResponsivePolicy` / `wrapContentHeight`），主按钮栏放在 `Modifier.weight(1f, fill = false)` 可滚动内容区之外，不被挤出屏幕；保留原有的 `dismissOnBackPress` / `dismissOnClickOutside` 业务语义。
- **关键文本完整显示**：账户名、版本号、路径、模组/世界/数据包名称与按钮文字避免 `maxLines = 1` + `TextOverflow.Ellipsis`，关键文本允许在有界行数内换行（`maxLines = 2`–`4`），按钮文字保持居中；按钮组与标签用 `FlowRow` 自适应换行。
- **触控热区与单一交互源**：按钮高度 ≥ `48.dp`、列表项最小高度 ≥ `56.dp`，图标按钮与目录展开箭头热区 ≥ `48.dp`；整行点击遵循 `clickable` 在 `padding` 之前（配 `clip` 约束波纹范围），行内嵌套 `Checkbox` / `RadioButton` / `Switch` 在整行处理点击时设 `onCheckedChange = null`，消除双重触发。
- **滚动有界与状态完备**：`LazyColumn` 等惰性列表放在 `weight(1f)` 或有界高度容器内并设置稳定 `key`，避免同方向滚动嵌套；页面具备加载中、空状态（`ui_state_empty`）与失败重试展示。
- **Material3 Token 与间距体系**：背景、文字、边框与禁用态统一使用 `MaterialTheme.colorScheme`（已清理硬编码灰色文字）；删除/移除等危险操作使用 `colorScheme.error`（`H2CO3OutlinedDangerButton` 或 `error` 文字/图标色），并保留原有确认回调逻辑。间距遵循 `4 / 8 / 12 / 16 / 24.dp` 体系（`H2CO3Spacing`）。
- **安全区与生命周期安全**：主壳与弹窗适配窗口安全区 insets；独立 `ComposeView` 宿主（`ComposePage`、`createCrashComposeView`）均绑定 `ViewTreeLifecycleOwner` / `SavedStateRegistryOwner` / `ViewModelStoreOwner`；fakefx 属性通过 `observeAsStateWithLifecycle` / `DisposableEffect` 订阅。
- **原生渲染与触控边界保持原生**：游戏 `TextureView`、`TouchPad` / `ControlButton` / `ViewManager`、`GameMenu` 原生 `DrawerLayout` 骨架（`baseLayout`、`logWindow`、`fps`、`cursor`、`gameItemBar`）、3D `SkinCanvas`/`SkinRenderer` 与 `KeycodeView` 保持原生实现；Compose 仅承载其周边菜单与面板，不新增覆盖触控/鼠标模拟层的全屏点击拦截容器。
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

仓库中不再保存任何签名 keystore 或密码。Release 签名通过环境变量 `H2CO3_KEYSTORE_FILE`（`.jks`/`.p12` keystore 路径）、`H2CO3_KEYSTORE_PASSWORD` 以及可选的 `H2CO3_KEYSTORE_ALIAS` / `H2CO3_KEY_PASSWORD` 读取（也可写在 `local.properties` 的 `keystore.file`、`pwd`、`keystore.alias`、`key.password` 中）。Debug 构建使用 Android Gradle Plugin 默认 debug keystore。CI 中需配置 `H2CO3_KEYSTORE_BASE64` secret（release keystore 的 base64 内容）以及 `H2CO3_KEYSTORE_PASSWORD_V2` secret（keystore 密码）。本地构建还可在 `local.properties` 中配置 `curse.api.key` 和 `oauth.api.key`。

APK 输出目录为 `H2CO3/build/outputs/apk/`。

### Compose 验证与静态架构门禁

```powershell
# JVM 单元测试（纯逻辑、Dialog 队列、导航、ColorHexCodec、控制编辑器逻辑等）
.\gradlew.bat :ui:testDebugUnitTest --console=plain

# 本地静态门禁（单一 :ui 模块、禁 Rikka/MaterialDialog、统一 H2CO3ComposeDialog、
# 强制 observeAsStateWithLifecycle、layout XML 白名单、img_* 动态 drawable 合同、strings_* 分片规范）
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-compose-guardrails.ps1
```

UI 统一收拢在单一 `:ui` 模块。明确保留的原生边界：游戏渲染 `TextureView`（`JVMActivity` / `ControllerActivity` 为 Compose 壳 + `AndroidView`）、高频多点触控采样内核（`TouchPad` / `ControlButton` / `ControlDirection` / `ViewManager` / `GameMenu` 抽屉骨架）、`SkinCanvas` / `SkinRenderer` GL 皮肤预览，以及 `KeycodeView` 键位录入矩阵（通过 `AndroidView` 加载仅存的 2 个 layout XML：`dialog_select_keycode.xml` 与 `view_keyboard.xml`）。所有业务弹窗均通过 `H2CO3ComposeDialog` 与组合树内 Compose `Dialog` 渲染，不再打开独立 `MaterialDialog` 窗口。涉及原生触控与真机交互的流程需用户在真机上自行验证。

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
