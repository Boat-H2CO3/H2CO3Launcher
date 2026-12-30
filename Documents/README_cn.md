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
  - ZRender（原生 GLES3 后端，提供 OpenGL 3.3 兼容层）
  - 自定义渲染器插件

## 项目结构

| 模块 / 目录 | 说明 |
|---|---|
| `H2CO3` | Android 应用模块：Activity、UI 页面、游戏控制、设置界面及应用资源 |
| `H2CO3Library` | 启动器核心库：游戏/下载/认证/模组/整合包逻辑、自定义控件、对话框、文件浏览器、崩溃上报 |
| `H2CO3Library/native` | 使用 Zig 0.17.1 编写的原生层：启动器 JNI 桥、GLFW/LWJGL 兼容层、驱动与 linker 辅助、EGL/OSMesa/VirGL 桥接以及 `libzrender.so` |
| `LWJGL-H2CO3` | H2CO3 后端使用的 LWJGL 绑定 |
| `LWJGL-POJAV` | Pojav 后端使用的 LWJGL 绑定 |
| `ZipFileSystem` | ZIP 文件系统辅助模块 |
| `Documents` | 附加文档（中文 README、黑名单、Zig 原生迁移说明等） |

## 环境要求

- **Android 8.0（API 26）及以上**
- **JDK 25**（CI 使用 Temurin 25）
- **Zig 0.17.1**
- **Android SDK Platform 35**
- **Android NDK 27.3.13750724**（CI 固定版本；也可通过 `-PndkPath=<ndk-root>` 指定 NDK 路径）
- Gradle 8.14.5 由 Gradle Wrapper 提供

## 从源码构建

```bash
# 1. 运行原生层 Zig 单元测试
cd H2CO3Library/native
zig build test
cd ../..

# 2. 构建全架构 Debug APK（all / arm / arm64 / x86 / x86_64）
chmod +x gradlew
./gradlew assembleDebug -Darch=all

# 3. 构建指定架构的 Release APK
./gradlew assembleRelease -Darch=arm64
```

仓库中不再保存任何签名 keystore 或密码。Release 签名通过环境变量 `H2CO3_KEYSTORE_FILE`（`.jks`/`.p12` keystore 路径）、`H2CO3_KEYSTORE_PASSWORD` 以及可选的 `H2CO3_KEYSTORE_ALIAS` / `H2CO3_KEY_PASSWORD` 读取（也可写在 `local.properties` 的 `keystore.file`、`pwd`、`keystore.alias`、`key.password` 中）。Debug 构建使用 Android Gradle Plugin 默认 debug keystore。CI 中需配置 `H2CO3_KEYSTORE_BASE64` secret（release keystore 的 base64 内容）。本地构建还可在 `local.properties` 中配置 `curse.api.key` 和 `oauth.api.key`。

APK 输出目录为 `H2CO3/build/outputs/apk/`。

### 原生 ABI 校验

构建 APK 后，可使用校验脚本检查导出符号、`DT_NEEDED` 依赖闭包、16KB 页对齐和预编译库打包情况：

```bash
python3 H2CO3Library/native/tools/verify_native.py \
  --apk H2CO3/build/outputs/apk/debug/H2CO3Launcher-debug-*-all.apk \
  --prebuilt-dir H2CO3Library/src/main/jniLibs \
  --repo-root . \
  --abis arm64-v8a,armeabi-v7a,x86_64,x86
```

## CI 与下载

- **CI 工作流**：[`.github/workflows/H2CO3_main.yml`](../.github/workflows/H2CO3_main.yml)
  - Pull Request 与 `feat/**` 分支推送会执行 Zig 单元测试、构建全架构 Debug APK，并运行原生 ABI/ELF 校验。
  - Tag 推送会构建 Release 矩阵并发布 APK 及 `SHA256SUMS.txt`。
- **正式发布**：[GitHub Releases](https://github.com/Boat-H2CO3/H2CO3Launcher/releases)
- **CI 产物**：[GitHub Actions](https://github.com/Boat-H2CO3/H2CO3Launcher/actions)

## 相关文档

- [English README](../README.md)
- [Zig 原生层迁移说明](./ZIG_NATIVE_MIGRATION.md)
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
