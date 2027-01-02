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
  - Custom renderer plugins

## Project structure

| Module / directory | Description |
|---|---|
| `H2CO3` | Android application module: activities, app shell hosting, game controls and app resources |
| `fakefx` | Pure Java observable/property library (former `h2co3core.fakefx`), no Android dependencies |
| `core` | Launcher core logic: game/download/auth/mod/pack, no Android UI dependencies |
| `native` | Native JNI/EGL bridge, plugins, keycodes and C/C++ layer under `native/src/main/jni` (built with Android ndk-build: launcher JNI bridge, GLFW/LWJGL compatibility, driver/linker helpers, EGL/OSMesa/VirGL bridges) |
| `ui` | Unified UI module (former `ui-kit`, `ui-compose` and all `feature-*` modules; namespace `org.koishi.launcher.h2co3.ui`): Compose design system (`H2CO3ComposeTheme`, Material3 shared components, Coil `H2CO3AsyncImage`), lifecycle-aware fakefx bridge (`observeAsStateWithLifecycle`), windowless dialog base (`H2CO3ComposeDialog` + `H2CO3DialogCenter`), `Navigation Compose` + `LauncherNavigator`, all launcher Compose screens and business dialogs, plus retained platform boundaries (file browser bridge, crash reporter, 3D skin renderer, `BaseActivity` on `AppCompatActivity`) and shared resources |
| `LWJGL-H2CO3` | LWJGL bindings for the H2CO3 backend |
| `LWJGL-POJAV` | LWJGL bindings for the Pojav backend |
| `ZipFileSystem` | ZIP filesystem helper |
| `Documents` | Additional documentation (Chinese README and blacklists) |

## Compose UI principles

All launcher UI is Jetpack Compose (Material3) hosted in the unified `:ui` module (with `:H2CO3` app-shell bridges). The UI is designed for landscape phones, tablets, foldables, split-screen and freeform windows rather than narrow portrait phones:

- **Responsive re-flow over fixed portrait dimensions**: dual-pane screens and dialogs use `BoxWithConstraints` with `H2CO3ResponsivePolicy` thresholds (typically `600.dp` side-by-side, `520.dp` for detail panes) and stack vertically in narrow windows. Content columns are capped with `widthIn(max = 960/1100/1200.dp)` so lines do not over-stretch on tablets.
- **Bounded dialogs with fixed actions**: dialogs set `DialogProperties(usePlatformDefaultWidth = false)`, constrain width/height via `widthIn` / `heightIn` (`H2CO3ResponsivePolicy` / `wrapContentHeight`), keep the primary action bar outside a `Modifier.weight(1f, fill = false)` scrolling body, and preserve intentional `dismissOnBackPress` / `dismissOnClickOutside` semantics.
- **Text integrity**: account names, versions, paths, mod/world/datapack names and button labels avoid `maxLines = 1` + `TextOverflow.Ellipsis`; key labels wrap within bounded heights (`maxLines = 2`–`4`) and button labels stay centered. `FlowRow` reflows button groups and tags instead of clipping them.
- **Touch targets and single interaction sources**: buttons are at least `48.dp` high, list rows `56.dp` minimum, icon actions and tree expanders have `>= 48.dp` touch areas. Rows use `clickable` before `padding` (with `clip` for ripple bounds) and nested `Checkbox` / `RadioButton` / `Switch` set `onCheckedChange = null` when the row handles the click, avoiding dual interaction sources.
- **Bounded scrolling and state feedback**: lazy lists live inside `weight(1f)` / bounded containers with stable `key`s; same-direction nested scrollables are avoided. Screens provide explicit loading, empty (`ui_state_empty`) and error/retry states.
- **Material3 tokens and spacing scale**: surfaces, content, outlines and disabled states use `MaterialTheme.colorScheme` tokens (hard-coded grays removed); destructive/remove actions use `colorScheme.error` (`H2CO3OutlinedDangerButton` or `error` text/icon tint) and keep their original confirmation callbacks. Spacing follows the `4 / 8 / 12 / 16 / 24.dp` scale (`H2CO3Spacing`).
- **Insets and lifecycle safety**: shell and dialogs respect window safe-area insets; standalone `ComposeView` hosts (`ComposePage`, `createCrashComposeView`) bind `ViewTreeLifecycleOwner` / `SavedStateRegistryOwner` / `ViewModelStoreOwner`, and fakefx properties are observed via `observeAsStateWithLifecycle` / `DisposableEffect`.
- **Native rendering & touch boundaries stay native**: game `TextureView`, `TouchPad` / `ControlButton` / `ViewManager`, `GameMenu` `DrawerLayout` skeleton (`baseLayout`, `logWindow`, `fps`, `cursor`, `gameItemBar`), 3D `SkinCanvas`/`SkinRenderer` and `KeycodeView` remain native; Compose only overlays the surrounding menus/panels without adding full-screen click interceptors over touch/mouse simulation layers.
## Requirements

- **Android 8.0 (API 26) or newer**
- **JDK 17** (CI uses Temurin 17)
- **Android SDK Platform 35**
- **Android NDK 27.0.12077973** (pinned by `native/build.gradle`)
- Gradle 8.14.5 is provided through the Gradle wrapper

## Build from source

```bash
# Build a debug APK for all ABIs (all / arm / arm64 / x86 / x86_64)
chmod +x gradlew
./gradlew assembleDebug -Darch=all

# Build a release APK for a specific architecture
./gradlew assembleRelease -Darch=arm64
```

No signing keystores or passwords are stored in this repository. Release signing reads `H2CO3_KEYSTORE_FILE` (path to a `.jks`/`.p12` keystore), `H2CO3_KEYSTORE_PASSWORD`, and optional `H2CO3_KEYSTORE_ALIAS` / `H2CO3_KEY_PASSWORD` from the environment (or `keystore.file`, `pwd`, `keystore.alias`, `key.password` in `local.properties`). Debug builds use the Android Gradle Plugin default debug keystore. In CI, set the `H2CO3_KEYSTORE_BASE64` secret to the base64-encoded release keystore and the `H2CO3_KEYSTORE_PASSWORD_V2` secret to the keystore password. `curse.api.key` and `oauth.api.key` may also be placed in `local.properties` for local builds.

APK outputs are written to `H2CO3/build/outputs/apk/`.

### Compose verification & architecture guardrails

```powershell
# JVM unit tests (pure logic, dialog queue, navigation, ColorHexCodec, control editors)
.\gradlew.bat :ui:testDebugUnitTest --console=plain

# Local static guardrails (single :ui module, no Rikka/MaterialDialog, H2CO3ComposeDialog-only,
# observeAsStateWithLifecycle-only, layout XML whitelist, img_* drawable contract, strings_* shards)
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-compose-guardrails.ps1
```

UI is consolidated in the single `:ui` module. Native boundaries kept intentionally: game `TextureView` (`JVMActivity` / `ControllerActivity` Compose shells), multi-touch sampling kernel (`TouchPad` / `ControlButton` / `ControlDirection` / `ViewManager` / `GameMenu` drawer skeleton), `SkinCanvas` / `SkinRenderer` GL preview, and the `KeycodeView` input matrix (loaded via `AndroidView` from the only two remaining layout XMLs, `dialog_select_keycode.xml` and `view_keyboard.xml`). Business dialogs never open separate `MaterialDialog` windows; they render through `H2CO3ComposeDialog` and Compose `Dialog` inside composition. All native-touch / on-device UI flows require real-device manual verification.

## CI and downloads

- **CI workflow**: [`.github/workflows/H2CO3_main.yml`](./.github/workflows/H2CO3_main.yml)
  - Pull requests and `feat/**` branch pushes run a debug build for all ABIs.
  - Tag pushes build the release matrix and publish APKs with a `SHA256SUMS.txt` file.
  - Release builds decode the keystore from the `H2CO3_KEYSTORE_BASE64` secret; no keystore is stored in the repository.
- **Releases**: [GitHub Releases](https://github.com/Boat-H2CO3/H2CO3Launcher/releases)
- **CI artifacts**: [GitHub Actions](https://github.com/Boat-H2CO3/H2CO3Launcher/actions)

## Documentation

- [中文 README](./Documents/README_cn.md)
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
