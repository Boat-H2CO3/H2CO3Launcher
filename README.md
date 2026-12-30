[简体中文](./Documents/README_cn.md) | English

# H2CO3Launcher

[![Android CI](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml/badge.svg)](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue.svg)](./LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-brightgreen.svg)](#requirements)

**H2CO3Launcher** is an Android launcher for **Minecraft: Java Edition**, derived from the open-source Fold Craft Launcher / HMCL-PE / PojavLauncher / Boat ecosystem. It bundles Java runtimes and native compatibility layers so that desktop Minecraft versions, mod loaders and modpacks can run on Android devices.

## Features

- **Multiple game versions and profiles** — manage isolated game directories and per-version settings.
- **Mod loader installation** — official releases plus Forge, NeoForge, Fabric, Quilt, OptiFine and LiteLoader.
- **Modpack support** — import and install modpacks from local files, CurseForge, Modrinth and other supported sources.
- **Accounts** — Microsoft OAuth, offline accounts and authlib-injector (Yggdrasil) authentication.
- **Game content management** — mods, resource packs, shader packs, worlds, datapacks and screenshots, including remote mod browsing and update checks.
- **Download sources** — choose official, fastest-available or mirror download providers (including BMCLAPI/MCBBS mirrors).
- **Java runtimes** — Java 8 / 11 / 17 / 21 runtime packages for different Minecraft versions.
- **Customizable controls** — on-screen touch buttons, direction pads, multiple button styles, gamepad/controller mapping and keyboard/mouse controls.
- **Multiple renderer backends** — select a renderer per version or globally:
  - Holy GL4ES / GL4ES+ (OpenGL 2.1)
  - VirGLRenderer (OpenGL 4.3)
  - VGPU (OpenGL 2.1+, 1.17 and below)
  - Vulkan Zink (OpenGL 4.6)
  - Freedreno (OpenGL 4.6, Adreno a616–a660)
  - ZRender (native GLES3 backend with OpenGL 3.3 compatibility layer)
  - Custom renderer plugins

## Project structure

| Module / directory | Description |
|---|---|
| `H2CO3` | Android application module: activities, UI pages, game controls, settings UI and app resources |
| `H2CO3Library` | Launcher core library: game/download/auth/mod/pack logic, custom views, dialogs, file browser, crash reporter |
| `H2CO3Library/native` | Native layer written in Zig 0.17.1: launcher JNI bridge, GLFW/LWJGL compatibility, driver/linker helpers, EGL/OSMesa/VirGL bridges and `libzrender.so` |
| `LWJGL-H2CO3` | LWJGL bindings for the H2CO3 backend |
| `LWJGL-POJAV` | LWJGL bindings for the Pojav backend |
| `ZipFileSystem` | ZIP filesystem helper |
| `Documents` | Additional documentation (Chinese README, blacklists, Zig native migration notes) |

## Requirements

- **Android 8.0 (API 26) or newer**
- **JDK 25** (CI uses Temurin 25)
- **Zig 0.17.1**
- **Android SDK Platform 35**
- **Android NDK 27.3.13750724** (CI-pinned; or pass `-PndkPath=<ndk-root>`)
- Gradle 8.14.5 is provided through the Gradle wrapper

## Build from source

```bash
# 1. Run native Zig unit tests
cd H2CO3Library/native
zig build test
cd ../..

# 2. Build a debug APK for all ABIs (all / arm / arm64 / x86 / x86_64)
chmod +x gradlew
./gradlew assembleDebug -Darch=all

# 3. Build a release APK for a specific architecture
./gradlew assembleRelease -Darch=arm64
```

No signing keystores or passwords are stored in this repository. Release signing reads `H2CO3_KEYSTORE_FILE` (path to a `.jks`/`.p12` keystore), `H2CO3_KEYSTORE_PASSWORD`, and optional `H2CO3_KEYSTORE_ALIAS` / `H2CO3_KEY_PASSWORD` from the environment (or `keystore.file`, `pwd`, `keystore.alias`, `key.password` in `local.properties`). Debug builds use the Android Gradle Plugin default debug keystore. In CI, set the `H2CO3_KEYSTORE_BASE64` secret to the base64-encoded release keystore. `curse.api.key` and `oauth.api.key` may also be placed in `local.properties` for local builds.

APK outputs are written to `H2CO3/build/outputs/apk/`.

### Native ABI verification

After building an APK, verify the exported symbols, `DT_NEEDED` closure, 16 KB page alignment and packaged prebuilt libraries:

```bash
python3 H2CO3Library/native/tools/verify_native.py \
  --apk H2CO3/build/outputs/apk/debug/H2CO3Launcher-debug-*-all.apk \
  --prebuilt-dir H2CO3Library/src/main/jniLibs \
  --repo-root . \
  --abis arm64-v8a,armeabi-v7a,x86_64,x86
```

## CI and downloads

- **CI workflow**: [`.github/workflows/H2CO3_main.yml`](./.github/workflows/H2CO3_main.yml)
  - Pull requests and `feat/**` branch pushes run Zig unit tests, build a debug APK for all ABIs, and run the native ABI/ELF verification.
  - Tag pushes build the release matrix and publish APKs with a `SHA256SUMS.txt` file.
- **Releases**: [GitHub Releases](https://github.com/Boat-H2CO3/H2CO3Launcher/releases)
- **CI artifacts**: [GitHub Actions](https://github.com/Boat-H2CO3/H2CO3Launcher/actions)

## Documentation

- [中文 README](./Documents/README_cn.md)
- [Zig Native Migration Notes](./Documents/ZIG_NATIVE_MIGRATION.md)
- [Blacklist](./Documents/BLACKLIST_en.md)
- [Chinese Blacklist](./Documents/BLACKLIST.md)

## Credits & License

This project is developed on top of and with reference to these open-source projects:

- [HMCL](https://github.com/huanghongxun/HMCL)
- [HMCL-PE](https://github.com/huanghongxun/HMCL-PE)
- [FoldCraftLauncher](https://github.com/FCL-Team/FoldCraftLauncher)
- [Boat](https://github.com/AOF-Dev/Boat)
- [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher)
- [authlib-injector](https://github.com/yushijinhun/authlib-injector)
- ...and all other open-source libraries used by this project.

This repository is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**. See [LICENSE](./LICENSE) for details. The upstream projects mentioned above have their own licenses; all modifications and redistribution must comply with the applicable licenses.

> H2CO3Launcher is not affiliated with Mojang Studios or Microsoft. Minecraft is a trademark of Mojang Synergies AB. This launcher does not include the Minecraft game itself.
