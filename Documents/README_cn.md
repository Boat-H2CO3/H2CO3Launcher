[English](../README.md) | 简体中文

# H2CO3Launcher

[![Android CI](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml/badge.svg)](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue.svg)](../LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-brightgreen.svg)](#环境要求)

**H2CO3Launcher** 是一款面向 **Minecraft: Java Edition** 的 Android 启动器，基于 Fold Craft Launcher（FCL）、HMCL / HMCL-PE、PojavLauncher、Boat 的开源生态开发。它内置 Java 运行时与原生兼容层，让桌面版 Minecraft 的各个版本、模组加载器与整合包可以在 Android 设备上运行。

## 主要功能

- **游戏版本与档案** — 相互隔离的游戏目录，以及按版本保存的设置。
- **游戏安装与模组加载器** — 官方版本，以及 Forge、NeoForge、Cleanroom、Fabric、Legacy Fabric、Quilt、OptiFine 与 LiteLoader。
- **整合包支持** — 从本地压缩包及受支持的远程来源安装整合包，包括 CurseForge、Modrinth、MCBBS、MultiMC、服务端整合包与 HMCL 整合包。
- **账户** — Microsoft OAuth、离线账户以及 authlib-injector（Yggdrasil）认证。
- **游戏内容管理** — 管理模组、世界与数据包，支持远程模组浏览与更新检查。
- **下载** — 浏览并下载模组、整合包、资源包与光影包；版本管理页可直接打开资源包与光影包文件夹。下载源包括官方源、自动/均衡策略以及 BMCLAPI 等镜像源。
- **运行时管理** — 欢迎流程会按需安装或更新 Cacio、JNA、LWJGL 与 Java 8 / 11 / 17 / 21 / 25 运行时。
- **渲染后端** — 可按版本或全局选择：
  - Holy-GL4ES（OpenGL 2.1）
  - GL4ES+
  - VGPU（OpenGL 2.1+）
  - VirGLRenderer
  - Freedreno
  - Zink（Kopper Zink，OpenGL 4.6）
  - Krypton Wrapper（OpenGL 3.1+）
  - MobileGlues（OpenGL 4.0）

  插件管理器中还支持渲染器、驱动与本地库插件，并提供 SFPEW 兼容层以及 Vulkan 能力检查与驱动配置。
- **可自定义的控制方式** — 屏幕触控按钮、方向键、按钮样式与布局编辑，支持手柄（SDL 与直连手柄输入）、键盘/鼠标与键码，以及手柄配置档案管理。
- **启动器工具** — 内置文件浏览器（游戏请求打开文件夹时也同样使用）、Jar 执行器、Shell 终端、3D 皮肤预览、崩溃报告、公告与更新检查。
- **现代化界面** — Jetpack Compose（Material 3）界面，支持响应式布局与多语言界面字符串。

## 项目结构

| 模块 / 目录 | 说明 |
|---|---|
| `H2CO3/` | Android 应用模块（`org.koishi.launcher.h2co3`）。Compose 界面分布在 `compose/`（主题、通用组件、对话框、生命周期绑定）与 `ui/`（`account`、`controller`、`download`、`main`、`manage`、`setting`、`version` 及共享的对话框/任务界面）。`control/` 存放游戏内输入层与布局编辑器；`game/` 存放启动、游戏仓库与整合包辅助逻辑；`setting/` 存放配置模型。其余包包括 `activity/`、`browser/`、`component/`、`crash/`、`navigation/`、`skin/`、`upgrade/`、`util/` 与 `welcome/`。`com.mio.*` 保留与上游兼容的渲染器、插件、Vulkan 检查与 Flite TTS 包。`src/main/assets/` 内含控制器、游戏文件以及 `runtime/`（Java 运行时、JNA、LWJGL 与 Cacio）。 |
| `H2CO3Core/` | 核心库（`org.koishi.launcher.h2co3core`），包含 `auth`、`download`、`event`、`fakefx`、`game`、`message`、`mod`、`task` 与 `util`。它不依赖界面层；版本数据位于 `src/main/resources/assets/game/versions.txt`，模组翻译数据位于 `src/main/assets/mod_data.txt` 与 `src/main/assets/modpack_data.txt`。 |
| `H2CO3Backend/` | 原生运行时与后端库（`org.koishi.launcher.h2co3launcher`），包含 `bridge`、`launch`、`plugins`、`keycodes`、`sdl` 与 `utils`，以及 `org.lwjgl.glfw`、`org.libsdl.app` 桥接。`src/main/jni/Android.mk` 通过 ndk-build 构建 JNI 与原生兼容模块：`h2co3`、`glfw`、`driver_helper`、`linkerhook`、`osshim`、`awt_headless`、`awt_xawt`、`h2co3exec_awt`、`jsound`、`vulkan_check`、`vkshim`、`glxshim`、`flite` 以及 Flite 封装与语音模块。 |
| `LWJGL/` | LWJGL 3.x 绑定工程，含两个 sourceSet：`h2co3`（LWJGL 3.3.3 标准引擎）与 `compat341`（LWJGL 3.4.1 兼容引擎）。`h2co3Jar` 与 `compat341Jar` 任务将 jar 输出到 `H2CO3/src/main/assets/runtime/lwjgl-h2co3/` 下。 |
| `scripts/` | `verify-compose-guardrails.ps1` — 针对界面与资源约定的只读静态检查脚本。 |
| `gradle/` | Gradle wrapper 配置（Gradle 8.14.5）。 |
| `Documents/` | 简体中文 README 以及黑名单文档。 |
| `.github/workflows/` | 持续集成工作流：`H2CO3_main.yml` 与 `cleanup-artifacts.yml`。 |

## 界面与架构

- 启动器界面使用 Jetpack Compose（Material 3），由单一应用模块承载。页面、对话框与状态持有者沿用 FCL 风格的功能分包：界面位于 `ui/<domain>/`；共享的 Compose 基础设施（主题、设计 token、通用组件、生命周期感知的 fakefx 绑定与 `H2CO3ComposeDialog` 基类）位于 `compose/`。
- 与 Android 紧密相关的部分保留原生实现：游戏窗口与渲染表面、多点触控层（`control/view/`、`GameMenu`）、键码输入矩阵（`KeycodeView`）以及 OpenGL 3D 皮肤预览（`skin/`）。
- 原生运行时组件（JNI 桥接、GLFW/LWJGL 兼容、驱动与 shim）由 `H2CO3Backend` 通过 ndk-build 构建；`LWJGL` 生成随包附带的 LWJGL 3.3.3 与 3.4.1 两个 jar。
- 认证、下载、安装、整合包处理与通用工具等纯逻辑位于 `H2CO3Core`，由 JVM 单元测试覆盖，不依赖界面层。

## 环境要求

- **Android 8.0（API 26）或更高版本**
- **JDK 17**（CI 使用 Temurin 17）
- **Android SDK Platform 35**（`compileSdk` / `targetSdk` 35）
- **Android NDK 27.0.12077973**（在 `H2CO3Backend/build.gradle` 中固定）
- 通过 Gradle wrapper 使用 **Gradle 8.14.5**（Android Gradle Plugin 8.10.0，Kotlin 2.0.21）

## 从源码构建

使用 Gradle wrapper 构建（`./gradlew`，Windows 下为 `gradlew.bat`）。`-Darch` 用于选择目标 ABI：`all`（默认）、`arm`、`arm64`、`x86` 或 `x86_64`。

```bash
# 单一 ABI 的 Debug APK
./gradlew assembleDebug -Darch=arm64

# 所有 ABI 的 Debug APK
./gradlew assembleDebug -Darch=all

# 指定 ABI 的 Release APK
./gradlew assembleRelease -Darch=arm64
```

也可以直接构建应用模块，例如 `./gradlew :H2CO3:assembleDebug -Darch=arm64`。本地快速迭代时可使用 `-PfastDebug`，它会把随包的 `runtime/` 资产排除在 APK 之外；仅应在设备已通过完整构建解包出运行时的前提下使用。

APK 输出到 `H2CO3/build/outputs/apk/`，文件名为 `H2CO3Launcher-<buildType>-<versionName>-<abi>.apk`（构建全部 ABI 时 `<abi>` 为 `all`）。

### 签名与 API 密钥

本仓库不保存任何密钥库、密码或 API 密钥。

- **Release 签名** 读取环境变量 `H2CO3_KEYSTORE_FILE`（`.jks` 或 `.p12` 密钥库路径）、`H2CO3_KEYSTORE_PASSWORD`、`H2CO3_KEYSTORE_ALIAS`（默认 `app_key`）与 `H2CO3_KEY_PASSWORD`（默认使用密钥库密码），或 `local.properties` 中对应的 `keystore.file`、`pwd`、`keystore.alias` 与 `key.password`。如果密钥库配置不完整，Release APK 将以未签名形式输出。
- **Debug 构建** 使用 Android Gradle Plugin 默认的 debug 密钥库。
- **CurseForge 与 OAuth API 密钥** 可通过环境变量 `CURSE_API_KEY` 与 `OAUTH_API_KEY` 提供，也可以写入 `local.properties` 的 `curse.api.key` 与 `oauth.api.key`。
- **CI 密钥**：`H2CO3_KEYSTORE_BASE64`（base64 编码的密钥库）、`H2CO3_KEYSTORE_PASSWORD_V2`、`H2CO3_KEYSTORE_ALIAS`、`H2CO3_KEY_PASSWORD`、`CURSE_API_KEY` 与 `OAUTH_API_KEY`。

## 测试与检查

```bash
# 应用模块与核心模块的 JVM 单元测试
./gradlew :H2CO3:testDebugUnitTest :H2CO3Core:testDebugUnitTest
```

```powershell
# Compose 界面与资源的只读静态守护检查
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-compose-guardrails.ps1
```

JVM 单元测试目前共有 21 个套件 / 121 个用例（应用模块：20 个套件、119 个用例；核心模块：1 个套件、2 个用例），全部通过。守护检查脚本目前的 11 项检查全部通过，覆盖 Gradle 模块布局、Compose 对话框与生命周期约定、保留的 XML 布局、图片 drawable 命名以及字符串资源分片。原生渲染、触摸输入等设备端流程仍需在真机上手动验证。

## CI 与下载

- **Android CI**：[`.github/workflows/H2CO3_main.yml`](../.github/workflows/H2CO3_main.yml)
  - `DebugBuild` 处理拉取请求、`feat/**` 分支推送以及 fork 构建：执行 `./gradlew assembleDebug -Darch=all`，上传 `app-debug-all` 产物。
  - 在 `Boat-H2CO3` 仓库中，tag 推送与手动 `workflow_dispatch` 使用 `H2CO3Build`：针对 `all`、`arm`、`arm64`、`x86`、`x86_64` 的 Release 矩阵，执行 `./gradlew assembleRelease -Darch=<arch>` 并上传 `apk-<arch>` 产物。tag 推送时，`Release` 任务会将 APK 与生成的 `SHA256SUMS.txt` 附加到 GitHub Release。
  - 仅修改 `**.md` 文件或 `version_map.json` 的推送会被忽略；产物保留 3 天。构建任务运行在 `ubuntu-24.04`，使用 Temurin JDK 17 与 Android NDK 27.0.12077973。
- **旧产物清理**：[`.github/workflows/cleanup-artifacts.yml`](../.github/workflows/cleanup-artifacts.yml) 可手动触发，用于清理超过 2 天的工作流产物。
- **正式发布**：[GitHub Releases](https://github.com/Boat-H2CO3/H2CO3Launcher/releases)
- **CI 产物**：[GitHub Actions](https://github.com/Boat-H2CO3/H2CO3Launcher/actions)

## 文档

- [English README](../README.md)
- [Blacklist (English)](./BLACKLIST_en.md)
- [黑名单（中文）](./BLACKLIST.md)

## 致谢与许可

本项目在以下开源项目的基础上开发并参考了它们的实现：

- [HMCL](https://github.com/huanghongxun/HMCL)
- [HMCL-PE](https://github.com/huanghongxun/HMCL-PE)
- [FoldCraftLauncher](https://github.com/FCL-Team/FoldCraftLauncher)
- [Boat](https://github.com/AOF-Dev/Boat)
- [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher)
- [authlib-injector](https://github.com/yushijinhun/authlib-injector)
- ……以及本项目使用的其他所有开源库。

本仓库采用 **GNU Affero General Public License v3.0（AGPL-3.0）** 开源，详情请查看 [LICENSE](../LICENSE)。上述上游项目各自适用其原始开源协议，所有修改与分发行为均需遵守对应协议。

> 本项目与 Mojang Studios、Microsoft 无关。Minecraft 是 Mojang Synergies AB 的商标。本启动器不包含 Minecraft 游戏本体。
