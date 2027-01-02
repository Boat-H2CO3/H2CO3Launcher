[简体中文](./Documents/README_cn.md) | English

# H2CO3Launcher

[![Android CI](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml/badge.svg)](https://github.com/Boat-H2CO3/H2CO3Launcher/actions/workflows/H2CO3_main.yml)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue.svg)](./LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-brightgreen.svg)](#requirements)

**H2CO3Launcher** is an Android launcher for **Minecraft: Java Edition**, built on the open-source Fold Craft Launcher (FCL), HMCL / HMCL-PE, PojavLauncher and Boat ecosystem. It bundles Java runtimes and native compatibility layers so that desktop Minecraft versions, mod loaders and modpacks can run on Android devices.

## Features

- **Game versions and profiles** — isolated game directories and per-version settings.
- **Game installation and mod loaders** — official releases plus Forge, NeoForge, Cleanroom, Fabric, Legacy Fabric, Quilt, OptiFine and LiteLoader.
- **Modpack support** — install from local archives and supported remote sources, including CurseForge, Modrinth, MCBBS, MultiMC, server modpacks and HMCL modpacks.
- **Accounts** — Microsoft OAuth, offline accounts and authlib-injector (Yggdrasil) authentication.
- **Game content management** — manage mods, worlds and datapacks, with remote mod browsing and update checks.
- **Downloads** — browse and download mods, modpacks, resource packs and shader packs; the version management page can open the resource-pack and shader-pack folders directly. Download providers include official, automatic/balanced and mirror sources such as BMCLAPI.
- **Runtime management** — the welcome flow installs or updates Cacio, JNA, LWJGL and Java 8 / 11 / 17 / 21 / 25 runtimes as needed.
- **Renderer backends** — choose per version or globally:
  - Holy-GL4ES (OpenGL 2.1)
  - GL4ES+
  - VGPU (OpenGL 2.1+)
  - VirGLRenderer
  - Freedreno
  - Zink (Kopper Zink, OpenGL 4.6)
  - Krypton Wrapper (OpenGL 3.1+)
  - MobileGlues (OpenGL 4.0)

  Renderer, driver and native-library plugins are supported via the plugin manager, together with the SFPEW compatibility layer and Vulkan capability checks / driver configuration.
- **Customizable controls** — on-screen touch buttons, direction pads, button styles and layout editing, gamepad (SDL and direct gamepad input), keyboard/mouse and keycode support, plus controller profile management.
- **Launcher tools** — built-in file browser (also used when a game asks to open a folder), Jar executor, Shell terminal, 3D skin preview, crash reports, announcements and update checks.
- **Modern UI** — Jetpack Compose (Material 3) interface with responsive layouts and localized UI strings.

## Project structure

| Module / directory | Description |
|---|---|
| `H2CO3/` | Android application (`org.koishi.launcher.h2co3`). Compose UI is split between `compose/` (theme, shared components, dialogs, lifecycle bindings) and `ui/` (`account`, `controller`, `download`, `main`, `manage`, `setting`, `version`, plus shared dialog/task UI). `control/` holds the in-game input layer and layout editor; `game/` the launch, repository and modpack helpers; `setting/` the configuration models. Other packages are `activity/`, `browser/`, `component/`, `crash/`, `navigation/`, `skin/`, `upgrade/`, `util/` and `welcome/`. `com.mio.*` keeps upstream-compatible renderer, plugin, Vulkan-check and Flite TTS packages. `src/main/assets/` contains controllers, game files and `runtime/` (Java runtimes, JNA, LWJGL and Cacio). |
| `H2CO3Core/` | Core library (`org.koishi.launcher.h2co3core`) containing `auth`, `download`, `event`, `fakefx`, `game`, `message`, `mod`, `task` and `util`. It has no UI dependencies and carries the version data in `src/main/resources/assets/game/versions.txt` and the mod translation data in `src/main/assets/mod_data.txt` and `src/main/assets/modpack_data.txt`. |
| `H2CO3Backend/` | Native runtime and backend library (`org.koishi.launcher.h2co3launcher`) with `bridge`, `launch`, `plugins`, `keycodes`, `sdl` and `utils`, plus `org.lwjgl.glfw` and `org.libsdl.app` bridges. `src/main/jni/Android.mk` builds the JNI and native compatibility modules with ndk-build: `h2co3`, `glfw`, `driver_helper`, `linkerhook`, `osshim`, `awt_headless`, `awt_xawt`, `h2co3exec_awt`, `jsound`, `vulkan_check`, `vkshim`, `glxshim`, `flite` and the Flite wrapper/voice modules. |
| `LWJGL/` | LWJGL 3.x bindings with two source sets: `h2co3` (LWJGL 3.3.3, standard engine) and `compat341` (LWJGL 3.4.1, compatibility engine). The `h2co3Jar` and `compat341Jar` tasks write the jars under `H2CO3/src/main/assets/runtime/lwjgl-h2co3/`. |
| `scripts/` | `verify-compose-guardrails.ps1` — read-only static checks for UI and resource conventions. |
| `gradle/` | Gradle wrapper configuration (Gradle 8.14.5). |
| `Documents/` | Simplified Chinese README and blacklist documents. |
| `.github/workflows/` | CI workflows: `H2CO3_main.yml` and `cleanup-artifacts.yml`. |

## UI and architecture

- The launcher UI is Jetpack Compose (Material 3) hosted by the single application module. Screens, dialogs and state holders follow the FCL-style feature layout: screens live under `ui/<domain>/`, while shared Compose infrastructure (theme, tokens, common components, lifecycle-aware fakefx bindings and the `H2CO3ComposeDialog` base) lives in `compose/`.
- Android-specific surfaces stay native: the game window and rendering surface, the multi-touch control layer (`control/view/`, `GameMenu`), the keycode input matrix (`KeycodeView`) and the OpenGL 3D skin preview (`skin/`).
- Native runtime pieces (JNI bridge, GLFW/LWJGL compatibility, drivers and shims) are built in `H2CO3Backend` with ndk-build; `LWJGL` produces the bundled LWJGL 3.3.3 and 3.4.1 jars.
- Pure logic for authentication, downloading, installation, modpack handling and utilities lives in `H2CO3Core`, covered by JVM unit tests and free of UI dependencies.

## Requirements

- **Android 8.0 (API 26) or newer**
- **JDK 17** (CI uses Temurin 17)
- **Android SDK Platform 35** (`compileSdk` / `targetSdk` 35)
- **Android NDK 27.0.12077973** (pinned in `H2CO3Backend/build.gradle`)
- **Gradle 8.14.5** through the Gradle wrapper (Android Gradle Plugin 8.10.0, Kotlin 2.0.21)

## Build from source

Build with the Gradle wrapper (`./gradlew`, or `gradlew.bat` on Windows). `-Darch` selects the target ABI: `all` (default), `arm`, `arm64`, `x86` or `x86_64`.

```bash
# Debug APK for one ABI
./gradlew assembleDebug -Darch=arm64

# Debug APK for every ABI
./gradlew assembleDebug -Darch=all

# Release APK for a specific ABI
./gradlew assembleRelease -Darch=arm64
```

The application module can also be built directly, for example `./gradlew :H2CO3:assembleDebug -Darch=arm64`. For fast local iteration, `-PfastDebug` excludes the bundled `runtime/` assets from the APK; use it only when the device already has the runtime unpacked from a full build.

APKs are written to `H2CO3/build/outputs/apk/` as `H2CO3Launcher-<buildType>-<versionName>-<abi>.apk` (`all` when every ABI is built).

### Signing and API keys

No keystores, passwords or API keys are stored in this repository.

- **Release signing** reads the environment variables `H2CO3_KEYSTORE_FILE` (path to a `.jks` or `.p12` keystore), `H2CO3_KEYSTORE_PASSWORD`, `H2CO3_KEYSTORE_ALIAS` (default `app_key`) and `H2CO3_KEY_PASSWORD` (defaults to the store password), or the matching `local.properties` entries `keystore.file`, `pwd`, `keystore.alias` and `key.password`. Without a complete keystore configuration the release APK is left unsigned.
- **Debug builds** use the Android Gradle Plugin's default debug keystore.
- **CurseForge and OAuth API keys** can be supplied through the `CURSE_API_KEY` and `OAUTH_API_KEY` environment variables or through `curse.api.key` and `oauth.api.key` in `local.properties`.
- **CI secrets**: `H2CO3_KEYSTORE_BASE64` (base64-encoded keystore), `H2CO3_KEYSTORE_PASSWORD_V2`, `H2CO3_KEYSTORE_ALIAS`, `H2CO3_KEY_PASSWORD`, `CURSE_API_KEY` and `OAUTH_API_KEY`.

## Tests and checks

```bash
# JVM unit tests for the application and core modules
./gradlew :H2CO3:testDebugUnitTest :H2CO3Core:testDebugUnitTest
```

```powershell
# Read-only static guardrails for the Compose UI and resources
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-compose-guardrails.ps1
```

The JVM unit tests currently total 21 suites / 121 tests (application: 20 suites, 119 tests; core: 1 suite, 2 tests), all passing. The guardrail script currently passes all 11 checks, covering the Gradle module layout, Compose dialog and lifecycle conventions, retained XML layouts, image drawable names and string resource shards. Native rendering, touch input and other on-device flows still require manual verification on a real device.

## CI and downloads

- **Android CI**: [`.github/workflows/H2CO3_main.yml`](./.github/workflows/H2CO3_main.yml)
  - `DebugBuild` handles pull requests, `feat/**` branch pushes and fork builds: `./gradlew assembleDebug -Darch=all`, uploading the `app-debug-all` artifact.
  - On the `Boat-H2CO3` repository, tag pushes and manual `workflow_dispatch` runs use `H2CO3Build`: a release matrix for `all`, `arm`, `arm64`, `x86` and `x86_64` running `./gradlew assembleRelease -Darch=<arch>` and uploading `apk-<arch>` artifacts. For tag pushes, the `Release` job attaches the APKs and a generated `SHA256SUMS.txt` to the GitHub Release.
  - Pushes that only change `**.md` files or `version_map.json` are ignored; artifacts are retained for 3 days. The build jobs run on `ubuntu-24.04` with Temurin JDK 17 and Android NDK 27.0.12077973.
- **Artifact cleanup**: [`.github/workflows/cleanup-artifacts.yml`](./.github/workflows/cleanup-artifacts.yml) can be dispatched manually to remove workflow artifacts older than 2 days.
- **Releases**: [GitHub Releases](https://github.com/Boat-H2CO3/H2CO3Launcher/releases)
- **CI artifacts**: [GitHub Actions](https://github.com/Boat-H2CO3/H2CO3Launcher/actions)

## Documentation

- [Simplified Chinese README](./Documents/README_cn.md)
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
