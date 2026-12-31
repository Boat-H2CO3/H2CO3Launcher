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
| `H2CO3` | Android application module: activities, UI pages, game controls, settings UI and app resources |
| `fakefx` | Pure Java observable/property library (former `h2co3core.fakefx`), no Android dependencies |
| `core` | Launcher core logic: game/download/auth/mod/pack, no Android UI dependencies |
| `native` | Native JNI/EGL bridge, plugins, keycodes and C/C++ layer under `native/src/main/jni` (built with Android ndk-build: launcher JNI bridge, GLFW/LWJGL compatibility, driver/linker helpers, EGL/OSMesa/VirGL bridges) |
| `ui-kit` | Legacy UI kit library (former `H2CO3Library`): custom views, page framework, dialogs, file browser, crash reporter, 3D skin |
| `app-core` | Non-UI application logic extracted from the app shell: settings/config/profiles/accounts/download providers, game repository & launch helpers, update checker, document provider, non-UI utils |
| `ui-compose` | Compose foundation layer: H2CO3 Compose theme (palette/typography/dynamic color), shared components (settings rows, buttons, cards, progress and loading indicators), fakefx `observeAsState` adapter |
| `feature-welcome` | Compose first-launch flow (Welcome, EULA, storage permission, runtime install) as a `WelcomeStep` state machine |
| `feature-settings` | Compose launcher settings screen (language, update check, cache, log export, cursor/menu icon, download source, download threads), version settings screen (memory, renderer/driver/plugin, Java/controller, icon, advanced arguments), and about/community link pages, help documentation index (categories, localized articles, refresh/retry), Compose settings shell (five tabs), and Compose Java management dialog (version list with internal marker, selection/Auto, delete confirmation, import progress/action shell), and Compose launcher update dialog (scrollable version/date/type/description details with ignore, netdisk, update and cancel actions) |
| `feature-main` | Compose launcher main screen (test-build notice, announcement card, selected version card with launch/Jar actions, account card); Compose app shell (navigation rail, top bar actions and page container host); legacy dialogs and game launch stay behind a host bridge |
| `feature-manage` | Compose manage world list page (show-all filter, refresh, world rows with info/datapacks/export actions), mod updates page (update candidate list with checkboxes, export/update/cancel actions), datapack list page (pack rows with active checkbox, row selection, enable/disable/add/remove/refresh actions) and local mod list page (search, enable checkbox, selection actions, add/check updates/refresh, mod info/rollback, remote title and icon lookup), and installer list page (installed mod loader rows, incompatibility state, install/change/remove actions, offline installer import), plus manage home page (directory shortcuts and instance actions), and world info page (level.dat summary, editable game rules/difficulty/player data), plus modpack export type selection page (MCBBS/MultiMC/server option cards) and modpack export info form (profile fields, optional file API/JVM args/origins/memory/authlib/force-update sections, export folder and archive name) and modpack export file selection page (async scanned directory tree with tri-state checkboxes, expand/collapse, file comments and whitelist submission), local mod info dialog (icon extraction from mod zip, name/loader-version/file name/description/website), mod rollback version picker dialog, world import rename dialog (loading-disabled confirm/cancel with toast rejection) and world export dialog (name/archive validation before starting export), and Compose manage shell (five tabs); file pickers/dialogs, update task and export task stay behind host bridges |
| `feature-version` | Compose version management: version selection dialog (profile sidebar with selection/deletion/refresh/new-profile actions, version list with icons, library badges, modpack tags, mod counts, selection and deletion, refreshed on version-load events), version rename dialog (name input, loading-disabled actions, future completion), version duplicate dialog (name validation/conflict check, copy settings checkbox) and new-profile dialog (name/path inputs, folder picker button, empty/duplicate validation); profile storage, folder picking, version deletion and duplicate callback stay behind host bridges |
| `feature-download` | Compose download feature: download search page (source/game-version/category/sort selectors, keyword search, paged result cards with icon/title/tags/description, loading/error/retry and pagination controls, installed-mod marker, modpack install and add-on detail entry points), remote add-on details page (header with localized title/tags/description, icon, MCMod and website links, screenshot list with loading/failure retry and empty state, filtered game-version list with recommended version and click-through to version list, installed-mod marker), remote version list page (version name, release/snapshot and loader tags, published date, selection routed to dependency details or direct download/save-as host flow), remote version details page (version name/tag/publish date, dependency groups with localized names and click-through to dependency details, loading/error retry and Download/Save As/Cancel actions), modpack import chooser (local .zip/.mrpack file selection with document-URI copy and remote URL/manifest download entry), local/remote modpack import form (archive name input, modpack name/version/author summary, description dialog, manually-created modpack warning and validation, install confirmation and installer dispatch), game/installer version list pages (shared Compose list with release/snapshot/historical filters, game-version search on the install-game page, remote refresh with loading/failed-retry states, version cards with loader/type icons, release tags, dates and Minecraft wiki links), new-game installer page (instance name input with generated loader suffix and manual-edit protection, library compatibility rows with icons, compatible/incompatible/selected states, remove and select actions, Fabric API warning and version chooser bridge, install validation and task dialog dispatch), download shell (Compose top tab bar for games/modpacks/mods/resource packs/worlds/shader packs with the legacy page manager container embedded for page and temp-page navigation, back handling and profile/version updates, including shader-pack page routing) plus add-on download filename dialog, remote modpack URL dialog, Kotlin app-side modpack install task/dialog helper, and Compose shared task progress dialog (stage list with pending/running/done/failed icons and counters, active task progress bars with localized task names, download speed indicator, cancel action and auto-close on executor stop); repositories, downloads and navigation stay behind host bridges |
| `feature-controller` | Compose controller tab shell hosting the page manager container, Compose controller upload temp page (metadata overview, QQ group and share entry), Compose controller download/detail temp page (screenshot list, author/version/device/description details, history dialog and latest download entry, Glide image loading), Compose controller repository search page (source/language/category/device filters, query regex/plain search, remote controller list with Glide icons, update check), Compose controller manage page (controller list with selection/delete, import/create/download actions, selected controller name/version/author/description details, upload/share/edit info/edit controller actions), Compose controller metadata info dialog (name/version/code/author/description validation, more-info toggle) and Compose controller upload/share dialog (metadata fields, language/device selection, icon/screenshot pickers with 16-image limit); file import, upload packaging/sharing and edit activity stay behind host bridges |
| `feature-account` | Compose main account dialog: account list with selection border, avatar/name/type bindings, portable storage toggle, refresh progress, skin upload entry and delete, plus authlib-injector server list with add/select/delete and offline/Microsoft account create entries; Compose authlib-injector server add dialog (two-step URL input/resolve with metadata preview, loading-disabled actions and error notification); Compose OAuth re-login dialog (device-code clipboard copy event, login/cancel actions with loading-disabled state and error alert); Compose account creation dialog (offline / Microsoft / authlib-injector method tabs with persisted preferred login type, offline username rule warning, server name with homepage/register links, credential fields and loading-disabled login/cancel); Compose character selector dialog (avatar/name list with cancel, blocking the login worker until a selection is made); Compose classic password re-login dialog (username display, password field, loading-disabled login/cancel and error alert); Compose launch-time login failure dialogs (retry/skip/cancel after authentication failure and skip/confirm when credentials expire); legacy 3D offline skin dialog stays behind the host bridge; account refresh, re-login and skin upload task orchestration live in app-side AccountActions |
| `LWJGL-H2CO3` | LWJGL bindings for the H2CO3 backend |
| `LWJGL-POJAV` | LWJGL bindings for the Pojav backend |
| `ZipFileSystem` | ZIP filesystem helper |
| `Documents` | Additional documentation (Chinese README and blacklists) |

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

No signing keystores or passwords are stored in this repository. Release signing reads `H2CO3_KEYSTORE_FILE` (path to a `.jks`/`.p12` keystore), `H2CO3_KEYSTORE_PASSWORD`, and optional `H2CO3_KEYSTORE_ALIAS` / `H2CO3_KEY_PASSWORD` from the environment (or `keystore.file`, `pwd`, `keystore.alias`, `key.password` in `local.properties`). Debug builds use the Android Gradle Plugin default debug keystore. In CI, set the `H2CO3_KEYSTORE_BASE64` secret to the base64-encoded release keystore. `curse.api.key` and `oauth.api.key` may also be placed in `local.properties` for local builds.

APK outputs are written to `H2CO3/build/outputs/apk/`.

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
