# 全量 Compose UI 重构：行为基线与验收清单

本文件记录 H2CO3Launcher 全量 Compose UI 重构的范围边界、已确认决策、必须保持不变的用户可见行为，以及各阶段验证与真机手测清单。

## 1. 已确认架构决策

1. **UI 模块策略**：所有 UI 保持单一 `:ui` Gradle 模块，不再拆 `feature-*` 子模块；`:ui` 内部用包分层。`:H2CO3` 逐步收敛为 Activity 薄壳、游戏 JVM/Surface 桥接与原生触控容器。
2. **范围边界（决策 1 = A）**
   - 100% Compose：启动器全部页面、全部业务对话框、进度/任务弹窗、颜色选择器、文件浏览器界面、两个崩溃页界面、消息通知浮层、控制按键样式与键位编辑的配置对话框、手柄菜单编辑界面。
   - Compose 外壳 + `AndroidView` 嵌入原生内核：离线皮肤 3D 预览（`SkinCanvas` / `GLSurfaceView`）、`JVMActivity` 中的游戏渲染 `TextureView`。
   - 保留原生：运行中虚拟按键的高频多点触控采样内核（`TouchPad`、`ControlButton`/`ControlDirection` 的 `MotionEvent` 分发、`ViewManager`）与游戏 GL 渲染器。
3. **视觉幅度（决策 2 = A）**：行为等价 + 细节统一。保留 Rikka/Material3 配色语义、动态色默认开启（Android 12+）、`Josefin Sans` 字体与各页面信息架构；统一圆角、间距、弹窗样式与转场。
4. **状态持有者（决策 3 = A）**：保留 `*Controller` 类名，演进为继承 `androidx.lifecycle.ViewModel`，内部输出 `StateFlow<UiState>`，UI 通过 `collectAsStateWithLifecycle()` 订阅；Screen 拆分为有状态接线的 `Route` 与无状态纯 UI 的 `Screen(state, onAction)`。
5. **导航（决策 4 = A）**：`navigation-compose:2.8.5` + `@Serializable` 类型安全路由 + `LauncherNavigator` 门面；顶层 5 个主 Tab 各自独立 back stack（`saveState`/`restoreState`）。
6. **图片加载（决策 5 = A）**：`io.coil-kt:coil-compose:2.7.0`，统一封装 `H2AsyncImage`，替换 7 处 Glide `ImageView` `AndroidView`。

## 2. 环境与技术版本护栏

- JDK 17（`C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot`），Android SDK（`%LOCALAPPDATA%\Android\Sdk`）。
- 冻结编译器与 BOM：AGP `8.10.0`、Kotlin `2.0.21`、Compose Compiler Plugin `2.0.21`、Compose BOM `2024.10.01`（重构期间不升级）。
- 新增依赖基线：`lifecycle-*:2.8.7`、`navigation-compose:2.8.5`、`kotlinx-serialization-json:1.7.3`、`kotlinx-coroutines-*:1.7.3`、`coil-compose:2.7.0`。
- `androidx.appcompat:appcompat` 策略（Phase 6A-2 已解除排除）：`dev.rikka.rikkax.material` 与 `material-preference` 依赖及 `exclude group: 'androidx.appcompat', module: 'appcompat'` 护栏已全部移除；`BaseActivity` 改继承官方 `androidx.appcompat.app.AppCompatActivity`（保留 `Theme.Material3.*` XML 主题上下文与 Compose `setContent` 能力），`ui` 直接声明官方 `androidx.appcompat:appcompat:1.7.0`；themes.xml 不再引用 Rikka 主题覆盖。

## 3. 测试真实性约束

- 已移除模板占位测试 `ExampleUnitTest`（`2+2=4`）。
- 每次报告“单元测试通过”时，必须检查 `build/test-results/testDebugUnitTest/*.xml` 中的 `tests` 总数与 `failures`/`errors`，确认 `tests > 0` 且全部通过，不以 `NO-SOURCE` 任务成功冒充测试通过。
- 遵循用户约束：不运行模拟器、`adb`、`adb shell`、`emulator` 命令；真机测试由用户完成。

## 4. 不变行为合同（各阶段不得回退）

- 启动流程：`SplashActivity` → 首次/权限/EULA 引导（`WelcomeFlow`）→ 主壳 `H2CO3MainActivity`；默认选中 HOME Tab。
- 主壳 5 个一级 Tab：HOME（`app_name` 标题）、MANAGE（无选中版本时自动落到 DOWNLOAD 并显示下载标题）、DOWNLOAD、CONTROLLER、SETTING。
- 主题与语言：默认跟随系统深浅色；Android 12+ 默认动态取色；语言支持系统默认、英语、简体中文、俄语、巴西葡萄牙语、波斯语，切换后 UI 文案即时生效。
- 下载与管理跨 Tab 共享：管理 Tab 中可进入整合包安装/导出、Mod 更新、安装器版本选择（复用下载域页面），返回时回到管理 Tab 原路径。
- 账户流程：离线、正版（Microsoft OAuth）、第三方 Authlib-Injector、外置登录/角色选择、皮肤设置均可用，任务失败给出可读错误提示。
- 文件选择：支持文件单选/多选、文件夹选择、后缀过滤（如 `.jar`/`.zip`/`.litemod`），`content://` Uri 能复制到缓存目录后按路径处理。
- 游戏崩溃与日志：`JVMCrashActivity` 保持在 `:crash` 独立进程运行，支持查看、复制、分享、重启；`FLAG_SECURE` 保留。
- 动态图片资源：`AppEnv.getDrawable("img_...")` 动态引用的 `img_*` drawable 资源必须保留，不得被静态未使用资源清理删除。

## 5. 每阶段通用验证命令

```powershell
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :ui:testDebugUnitTest --console=plain
.\gradlew.bat :H2CO3:assembleDebug -Darch=all --console=plain
# 静态架构门禁（无需设备，检查单一 :ui、禁 Rikka/MaterialDialog、H2ComposeDialog、layout 白名单、img_*、strings_*）：
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-compose-guardrails.ps1
# 关键里程碑（P0 后可选、P3/P4/P6 必跑）：
.\gradlew.bat :H2CO3:assembleRelease -Darch=arm64 --console=plain
```

## 6. 阶段进度与真机手测清单

- [x] Phase 0：测试护栏、依赖对齐、基线文档（commit `7060787` 已推送 `origin/Compose`）
  - 验证记录：20 个真实 JVM 单测通过（XML 核对 `tests=20, failures=0`），Debug 全 ABI 构建通过。真机未测。
- [x] Phase 1：设计系统 2.0、图片 Coil 化、fakefx 生命周期安全桥、全屏沉浸现代化与语言即时重组（真机未测）
  - 实现要点：新增 `H2Spacing`/`H2Shapes` Token 与 `H2InputComponents.kt`（TextField/SearchBar/Slider/Checkbox/Radio/TopBar/EmptyState）；`H2AsyncImage`（Coil）替换 `:ui` 全部 7 处 `AndroidView` 图片（含截图 loading/failed/retry 状态）；`ObservableValue.asFlow()`（`Channel.CONFLATED` 保证高频更新不丢终值）与 `observeAsStateWithLifecycle()`（旧 `observeAsState()` 保留至 Phase 6 统一清理，避免大批量弃用警告）；`H2EventBus`/`H2Events`/`H2DialogQueue`/`H2EventHost` 挂载于 `MainShellScreen` 根 `Box`（组合树内 `AlertDialog` + `SnackbarHost`）；`ThemeUtils.applyFullscreen` 改用 `WindowInsetsControllerCompat` 保持隐藏系统栏沉浸（未用 `enableEdgeToEdge` 显示状态栏，避免视觉变化）；`ShellScreen` 增加 `imePadding`；`BaseActivity.setTheme` 前移到 `super.onCreate` 前；语言切换经 `H2LocaleState.applyLanguage` 刷新 Resources 缓存 + 递增 `revision` 驱动 `H2ComposeTheme` 内 `LocalConfiguration` 与 `key` 重组（不包裹全屏 Box，不影响 Dialog `wrap_content`）。
  - 验证记录：`:ui` 单测 XML 核对 `tests=28, failures=0, errors=0, skipped=0`；`:H2CO3:assembleDebug -Darch=all` 构建通过。真机未测。
  - 真机手测：5 Tab 切换视觉正常；系统状态栏/导航栏/挖孔无遮挡；切换语言后各页面文案立即变化；深色模式切换正常；Mod 图标与截图加载正常。
- [x] Phase 2：统一 Navigation Compose 导航与 `LauncherNavigator`
  - [x] P2A：顶层 `LauncherNavigator` 门面 + 类型安全 `LauncherRoute` + 主壳顶层 `NavHost`（5 主 Tab `saveState`/`restoreState`/`launchSingleTop`）；MANAGE 无选中版本自动落 DOWNLOAD 合同保留；主壳标题改为随当前路由和 `stringResource` 即时计算；`MainTabHost` 改为 `HomeActions` 桥接并删除 `getInstance()` 静态单例（账户弹窗改走 `LauncherNavigator.Default.homeActions`）；`ManageTabHost` 回 HOME 改走 `LauncherNavigator`；删除 `H2CO3MainActivity.onKeyDown(KEYCODE_BACK)` 拦截与 `System.exit(0)`，统一由 `OnBackPressedCallback` 处理（返回优先级：当前子 Host 临时栈 → 顶层回 HOME → 回桌面 `moveTaskToBack(true)` 不强杀进程）。验证：32 个 JVM 单测全过（XML 核对），Debug 全 ABI 构建通过。真机未测。
  - 真机手测：5 Tab 切换保留各自页面栈；二级页面连续进入后逐级返回；跨 Tab 跳转（如无版本时点 MANAGE 跳 DOWNLOAD）；手势返回与返回键均优先关弹窗、再退子页、再回 HOME。
  - [x] P2B：`RoutePayloadRegistry` + `RoutePayloadHolderViewModel`（非序列化运行时参数/Controller 通过 UUID token 放入类型安全 Route，绑定 `NavBackStackEntry` 的 `ViewModelStore` 自动释放，`getAs` 用 `clazz.isInstance` 防泛型擦除）；`SettingTabHost`（5 子 Tab）与 `ControllerTabHost`（Manage/Repo/Download/Upload 子栈）迁入域内嵌套 `NavHost`；`SettingShellController` 增加 `syncSelection` 在返回弹栈时同步 TabRow 高亮；`ControllerTabHost` 补齐 `onDestroy` 清理。验证：36 个 JVM 单测全过（XML 核对），Debug 全 ABI 构建通过。真机未测。
  - [x] P2C-1：ManageTabHost（5 子 Tab + 9 种临时页）迁入域内嵌套 NavHost（navigation<ManageTabGraph.X>(startDestination = ManageLeaf.YRoot) 保留各二级子 Tab 独立 back stack；RoutePayloadRegistry 增加 group 分组与 releaseGroup，支持 dismissAllTempPages / dismissAllTempPagesCreatedByPage 按分组释放并 dispose；DomainNavDispatcher 缓冲 NavHost 未就绪或离开组合期间的外部 ManageNavigator 调用，就绪后 FIFO 执行；域级 BackHandler 按 LIFO 覆盖 NavHost 默认返回处理，返回优先级为「退当前子 Tab 临时页 → 回顶层 HOME」，ManageShellController.syncSelection 同步根页高亮；ManageNavigator 所有 @JvmStatic 签名保持不变）。验证：43 个 JVM 单测全过（XML 核对），Debug 全 ABI 构建通过。真机未测。
  - [x] P2C-2：DownloadTabHost（6 子 Tab + 7 种临时页）迁入域内嵌套 NavHost（DownloadTabGraph / DownloadLeaf 独立根叶子 / DownloadTempRoute），复用 DomainNavDispatcher 与 RoutePayloadRegistry 分组释放；DownloadShellController.syncSelection 同步根页高亮；DownloadNavigator 4 个 @JvmStatic 签名保持不变。Phase 2（统一 Navigation Compose 与 LauncherNavigator、5 主 Tab 多 back stack、5 套手写 TabHost 栈清零、统一返回优先级）至此全部完成。验证：46 个 JVM 单测全过（XML 核对），Debug 全 ABI 构建通过。真机未测。
- [x] Phase 3：业务弹窗去窗口化（26 个窗口 Dialog + ComposeAlertDialog）
  - [x] P3A：公共 Dialog 基座 + 账户 8 + 版本 4 弹窗去窗口化。`:ui` 新增 `compose/dialog` 包：`H2ComposeDialog`（替代 Rikka `H2CO3LauncherDialog` 继承，`show()` 幂等、`dismiss()`/`dismissDialog()`/`setOnDismissListener` 单次回调、`window?.setLayout` 兼容）、`H2DialogCenter`（全局事件队列 + 按发起 Activity 匹配自动挂载不拦截触摸的 `ComposeView` 透明 overlay + Activity 销毁自动清理）、`H2DialogHost`（组合树内渲染 Compose 原生 `Dialog` + `Surface`）、`H2DialogHandle`（供后续 `ComposeAlertDialog` 返回句柄）；`H2DialogRequestQueue` 纯队列核心独立单测；`H2CO3LauncherApplication` 注册 Activity 追踪。账户 8 个（AccountDialog、AddAuthlibInjectorServerDialog、CharacterSelectorDialog、ClassicAccountLoginDialog、CreateAccountDialog、OAuthAccountLoginDialog、SkipLoginDialog、TipReLoginDialog）与版本 4 个（AddProfileDialog、DuplicateVersionDialog、RenameVersionDialog、VersionSelectionDialog）不再继承 MaterialDialog，不再创建独立 MaterialDialog 窗口，`setContentView(ComposePage.createDialogView(this){...})` 全部替换为 `setDialogContent { ... }`（每个 Screen 外层包 `Surface` 提供圆角背景）。验证：49 个 JVM 单测全过（XML 核对 tests=49, failures=0, errors=0），`:H2CO3:assembleDebug -Darch=all` 全 ABI 构建通过。真机未测。
  - [x] P3B：管理 5 + 下载 2 + Jar 执行 + Java 管理共 9 个弹窗类去窗口化。`ModInfoDialog`、`ModRollbackDialog`、`WorldExportDialog`、`WorldNameDialog`、`ManageInstallSupport.kt` 内部类 `ManageModpackUrlDialog`、`DownloadAddonDialog`、`ModpackUrlDialog`、`JarExecuteDialog`、`JavaManageDialog` 全部改为继承 `H2ComposeDialog`，移除 `ComposePage.createDialogView` 调用改 `setDialogContent { ... }`，外部 `.show()` / `createDialog()` / `dismiss()` / `OnSelectedListener` 调用签名保持不变。验证：49 个 JVM 单测全过（XML 核对 failures=0, errors=0），`:H2CO3:assembleDebug -Darch=all` 全 ABI 构建通过。真机未测。
  - [x] P3C：手柄 2 个（ControllerInfoDialog、ControllerUploadDialog）+ ControllerDialogsHandler 内通知弹窗 + UpdateDialog + ProgressDialog + TaskDialog + ComposeAlertDialog 本体去窗口化；`ComposeAlertDialog.show`/`showRunnable` 返回 `H2DialogHandle`（提供 `dismiss()`/`dismissDialog()`，Java 调用方 `LegacyDatapackListHost.java` 同步改类型，`LegacyManageHost.kt` 由 `val` 自动推断）；`ComposePage.createDialogView` 已从全仓删除，`createView` 保留供非弹窗页面使用。所有 28 处 `createDialogView` 调用清零，全部业务弹窗统一由组合树内 `androidx.compose.ui.window.Dialog` 渲染（`H2DialogCenter` 支持跨 Activity 自动 fallback 到当前前台 Activity 挂载 overlay，Activity 销毁自动 dismiss）。注：剩余继承旧 `H2CO3LauncherDialog` 的 `control/` XML 配置弹窗、`EditDialog`、`OfflineAccountSkinDialog`、`H2CO3LauncherColorPickerDialog` 属于 Phase 4/5 明确范围。验证：49 个 JVM 单测全过（XML 核对 tests=49, failures=0, errors=0），`:H2CO3:assembleDebug -Darch=all` 全 ABI 构建通过，`:H2CO3:assembleRelease -Darch=arm64` Release 构建通过（产出 `H2CO3Launcher-release-1.2.1-arm64-v8a.apk`）。真机未测。
  - 真机手测：全部账户登录/创建/角色弹窗、Mod/世界/整合包/版本对话框、任务进度弹窗打开与关闭正常；后台下载中进度弹窗不卡死；切换语言/屏幕方向相关配置后无 `ViewTreeLifecycleOwner` 崩溃。
- [x] Phase 4：文件浏览器、皮肤编辑、颜色选择、崩溃页与消息浮层 Compose 化
  - [x] P4A：文件浏览器 Compose 化（`compose/browser/FileBrowserDialog.kt` 全屏选择器 + `FileBrowser` 新回调 API 去 `onActivityResult` 桥），22 处调用全部迁移，删除 `FileBrowserActivity`/`FileBrowserAdapter`/`FileBrowserListener`/`ResultListener` 与 2 个旧 XML，Manifest 声明移除，`RequestCodes` 精简为权限常量。提交 `d51859a`。验证：49 个 JVM 单测全过，Debug 全 ABI 构建通过。真机未测。
  - [x] P4B：`H2CO3LauncherColorPickerDialog` 改纯 Compose 调色器（SV 方格手势面板 + Hue/Alpha 滑条 + Hex 输入与实时回调，公开构造与 `Listener` 签名不变，`control/` 10 处调用零改动），颜色解析与 HSV 换算抽纯 Kotlin `ColorHexCodec` 并补 5 个 JVM 单测；`H2CO3LauncherAlertDialog` 改继承 `H2ComposeDialog` + Compose 渲染（`Builder`/`AlertLevel`/`ButtonListener`/`setNegativeButton(ButtonListener?)` 签名完整保留，`control/` 5 处调用零改动）；删除旧 `ColorPickerView.java`、`AlphaPatternDrawable.java`、`dialog_alert.xml`、`dialog_color_picker.xml`；`OfflineAccountSkinDialog` 改 Compose 表单 + `AndroidView(SkinCanvas)`（保留 `SkinRenderer`、5 种皮肤类型切换、本地皮肤/披风 `FileBrowser` 选择、CSL URL 输入、自动刷新预览与保存刷新头像），删除旧 `.java` 与 `dialog_offline_account_skin.xml`。验证：54 个 JVM 单测全过（failures=0, errors=0），Debug 全 ABI 构建通过。真机未测。
  - [x] P4C：崩溃页、安装页与消息通知 Compose 化。`CrashReportActivity` 与 `JVMCrashActivity` 改为 Kotlin `BaseActivity` 子类 + 共享 `CrashScreenLayout`（保留 27%/73% 双栏结构、可长按选择日志 `SelectionContainer`、加载进度指示、错误提示红卡；独立 `CrashScreenTheme` 不读主进程单例，保留 `FLAG_SECURE`、`JVMCrashActivity` 在 Manifest 的 `android:process=":crash"` 不变，`startCrashActivity` 静态签名与 extras 键不变，崩溃规则分析/重启/关闭/复制/分享逻辑 1:1 保留）；删除 `activity_crash.xml` 与 `activity_jvm_crash.xml`；`InstallActivity` 去掉 `showMessageListView()` 改为纯无 UI 转发壳；`BaseActivity.showMessageListView()` 内部改为挂载 Compose 消息浮层（`H2ComposeMessageManager` + `H2MessageOverlayContent`，挂载到 `window.decorView` 防止后续 `setContentView` 移除，去重幂等，3.7s 自动消失，点击卡片弹出 Material3 `AlertDialog` 详情），7 个调用 Activity 零改动自动升级；删除 `H2CO3MessageManagerImpl.java`、`H2CO3MessageItemView.java`、`item_message.xml` 及 `ColorPickerView`/`H2CO3MessageItemView` 残留 styleable 定义。Phase 4 至此全部完成。验证：54 个 JVM 单测全过（failures=0, errors=0），Debug 全 ABI 构建通过，Release arm64 构建通过（`H2CO3Launcher-release-1.2.1-arm64-v8a.apk` 183.7 MB，lintVitalRelease 通过）。真机未测。  - 真机手测：Mod/整合包/世界文件与目录选择正常；离线皮肤 3D 预览旋转与参数保存正常；颜色选择保存准确；人为制造崩溃后 `:crash` 页复制/分享/重启正常；右下角消息通知出现与消失正常。
- [x] Phase 5：游戏内菜单与 `control` 配置对话框 Compose 化
  - [x] P5A：`JVMActivity` 与 `ControllerActivity` 改 Kotlin Compose 壳 + `AndroidView` 承载 `TextureView`/`menu.layout`，生命周期/按键/Surface 回调 1:1 保留；删除 `activity_jvm.xml`。提交 `1cd4ced`，54 单测与 Debug 全 ABI 通过。真机未测。
  - [x] P5B：`GameMenu` 左右抽屉面板 Compose 化（保留原生 `DrawerLayout` 骨架与 `baseLayout` 内原生触控/日志/FPS 层，`GameMenuRootFactory` 代码构建）；`JarExecutorMenu` 改四个局部 `WRAP_CONTENT` ComposeView 避免遮挡 `touchPad`；`ids_game_menu.xml` 保留原生 `R.id` 符号；删除 `menu_left.xml`/`menu_right.xml`/`view_game_menu.xml`/`view_jar_executor_menu.xml`。提交 `da013ee`，54 单测与 Debug 全 ABI 通过。真机未测。
  - [x] P5C-1：`AddInputTextDialog`、`QuickInputDialog`、`EditViewGroupDialog`、`ViewGroupDialog`、`SelectControllerDialog` 与 `EditDialog` 共 6 个弹窗转 Kotlin `H2ComposeDialog`（去 MaterialDialog/XML 列表适配器），删除 `InputTextAdapter`/`ViewGroupAdapter`/`SelectableControllerListAdapter` 及 9 个 XML。提交 `7eedde9`，54 单测与 Debug 全 ABI 通过。真机未测。
  - [x] P5C-2：`ButtonStyleDialog`、`DirectionStyleDialog`、`AddButtonStyleDialog`、`AddDirectionStyleDialog`、`GamepadButtonBindingDialog` 全部重写为 `H2ComposeDialog` + 纯 Compose 表单（新增共享 `StyleEditorComposeCommon.kt`：`rememberStyleTick`、样式预览、滑条与颜色行）；删除 `ButtonStyleAdapter`/`DirectionStyleAdapter` 及 10 个 XML。提交 `14df44c`，54 单测与 Debug 全 ABI 通过。真机未测。
  - [x] P5C-3：`SelectKeycodeDialog` 改继承 `H2ComposeDialog`（通过 `AndroidView` 承载原生 `KeycodeView` 键位矩阵 `dialog_select_keycode.xml`，作为原生键位录入内核保留项）；`EditViewDialog.java`（664 行 View/XML 混合）重写为 `EditViewDialog.kt` 纯 Compose 双页（Info/Event）编辑器（继承 `H2ComposeDialog`，`Button`/`Direction` 信息、样式、事件键码多选、绑定分组、跟随方式 1:1 保留）；移除 `EditDialog` 临时 `getEditText` 兼容桥；删除 `EditViewDialog.java` 与 6 个编辑 XML。提交 `9189a42`；Phase 5 收尾 Release arm64 构建通过（`H2CO3Launcher-release-1.2.1-arm64-v8a.apk (183.8 MB)`，`lintVitalRelease` 通过）。54 个 JVM 单测全过（failures=0, errors=0），Debug 全 ABI 与 Release arm64 构建通过。真机未测。
  - 真机手测：游戏正常进入并渲染；多点触控与摇杆跟手无回退；游戏菜单展开/收起、按键添加/编辑/样式/颜色/键码/手柄绑定全部保存生效；软键盘弹出时游戏画面偏移正常；返回键优先关菜单而非退出游戏。
- [x] Phase 6：遗留 View/XML/旧依赖清理、namespace/R 统一、Lint/静态门禁与文档
  - [x] P6A-1（提交 `cc9cddc`）：删除 17 个零外部引用旧 Java 类（`H2CO3LauncherDialog`、`H2CO3LauncherAdapter`、`H2CO3RecycleAdapter`、`HorizontalListView`、12 个旧自定义控件与无用接口）及 `FXUtils.java`、4 个零引用 `item_spinner*.xml`；14 个 `Legacy*Host` 业务宿主重命名为 `App*Host`（11 文件 git mv + 3 内部类改名），全仓 `Legacy*Host` 清零；误筛出的在用 `CrashScreen.kt` 已保留。验证：Debug 全 ABI 构建通过，54 个 JVM 单测全过。真机未测。
  - [x] P6A-2（提交 `94842e0`）：`attrs.xml` 精简至 6 个仍被原生保留 View 使用的 styleable，`styles.xml` 清理 7 个零引用样式；`BaseActivity` 从 Rikka `MaterialActivity` 改继承官方 `AppCompatActivity`；`themes.xml`（values 与 values-night）4 个主题父类改为官方 `Theme.Material3.*` / `Theme.Material3.DynamicColors.*` 并去 Rikka `preferenceTheme`/`switchPreferenceCompatStyle`，保留 Josefin Sans 字体；移除 `dev.rikka.rikkax.material:material`、`material-preference`、`constraintlayout` 直接依赖与全部 `appcompat` exclude 护栏，`ui` 显式声明 `appcompat:1.7.0`。`checkDebugDuplicateClasses` 通过。验证：Debug 全 ABI 构建通过，54 单测全过。真机未测。
  - [x] P6B（提交 `fecaca5`）：`:ui` namespace 改为 `org.koishi.launcher.h2co3.ui`，全仓 110 个源文件中 `org.koishi.launcher.h2co3library.R` 统一迁移为 `org.koishi.launcher.h2co3.ui.R`（non-transitive R 一致），旧 R 包引用清零。验证：Debug 全 ABI 构建通过，54 单测全过。真机未测。
  - [x] P6C-1（提交 `4bfd756`）：删除旧 `FakeFxCompose.kt`（旧 `observeAsState`），8 个 Screen 全部迁移到 `observeAsStateWithLifecycle`，主源码旧裸 `observeAsState(` 清零；`file_browser_*` / `crash_reporter_*` / `color_picker_*` 字符串按 `strings_<feature>.xml` 分片迁移至 `strings_browser.xml` / `strings_crash.xml` / `strings_color_picker.xml`（values、values-ru、values-zh），XDocument 校验 XML 节点与文本零变化。验证：Debug 全 ABI 构建通过，54 单测全过。真机未测。
  - [x] P6C-2（提交 `e63bf9f`）：抽取纯 Kotlin 逻辑 `ControlEditorLogic.kt`（`StyleNumericInputParser` 数值输入正则/百分比截断缩放、`KeycodeSelectionLogic` 单多选高亮与增删、`ControlDimensionLogic` 尺寸上限与 dp/% 文案），由生产代码 `StyleEditorComposeCommon.kt`、`SelectKeycodeDialog.kt`、`EditViewDialog.kt` 直接调用；新增 `ControlEditorLogicTest.kt` 11 个真实 JVM 单测覆盖边界。验证：单测 XML 统计 `total=65, failures=0, errors=0`，Debug 全 ABI 构建通过。真机未测。
  - [x] P6D（静态门禁脚本 + 文档同步 + Phase 6 收尾验证）：
    - 新增 `scripts/verify-compose-guardrails.ps1`（兼容 Windows PowerShell 5.1 / pwsh 7，无需设备），11 项硬护栏全部通过（`11 passed, 0 failed`，退出码 0）：单一 `:ui` 无 `feature-*`、`:ui` namespace、无旧 `h2co3library.R`、无 rikkax 依赖与 appcompat exclude、无 Rikka/`MaterialDialog`/`MaterialActivity`/`H2CO3LauncherDialog` 代码符号、无 `createDialogView`/裸 `observeAsState`/`FakeFxCompose.kt`、无 `Legacy*Host` 命名、layout XML 白名单（仅 `dialog_select_keycode.xml` 与 `view_keyboard.xml` 原生 `KeycodeView` 矩阵保留）、7 个动态 `img_*` drawable 合同存在、`strings_*` 命名与无重复/孤儿 key。
    - `README.md` 与 `Documents/README_cn.md` 已同步单一 `:ui` 模块职责、`H2ComposeDialog` 去窗口化弹窗、`Navigation Compose`/`LauncherNavigator`、`observeAsStateWithLifecycle`、保留原生边界与静态门禁命令。
    - 明确保留的依赖与原生项说明：`com.google.android.material:material:1.12.0` 保留（官方 `Theme.Material3.*` XML 主题/`TextAppearance.Material3.BodySmall` 与保留的原生 `H2CO3LauncherButton extends MaterialButton` 仍需要）；`glide` 保留（运行期游戏菜单原生 `MenuView` 仍用 Glide 加载背景/GIF；Compose 页面已全部使用 Coil `H2AsyncImage`）。
    - 最终验证：`scripts/verify-compose-guardrails.ps1` 11/11 通过；`:ui:testDebugUnitTest` 65 个 JVM 单测全过（failures=0, errors=0）；`:H2CO3:assembleDebug -Darch=all` 全 ABI 构建通过；`:H2CO3:assembleRelease -Darch=arm64` Release 构建通过（产出 `H2CO3Launcher-release-1.2.1-arm64-v8a.apk`，183.2 MB，`lintVitalRelease` 通过）。**全部真机项均未在真机验证（真机未测）**。
  - 真机手测（需用户真机自测）：冷启动 → 引导/权限 → 主壳 5 Tab 切换（字体 Josefin Sans、动态取色、深色模式视觉正常）；各业务弹窗（账户登录/创建/角色、Mod/整合包/世界/版本、文件选择、颜色选择、任务进度、崩溃页）居中显示、圆角背景、内外点击与返回键关闭顺序正常、无 `ViewTreeLifecycleOwner` 崩溃；游戏进入与多点触控/摇杆/手柄跟手；游戏菜单抽屉展开与按键添加/编辑/样式/颜色/键码矩阵高亮单多选/尺寸输入与滑条保存全部生效；离线皮肤 3D 预览与保存正常；语言切换（中/英/俄/波斯/巴西葡语）文案即时刷新且无遗漏 key。

## 7. Git 提交纪律

- 分支：`Compose`（worktree `misty-sailor`）。
- 每完成一个阶段或阶段内可独立编译验证的子批：本地 `git commit` 后立即 `git push origin Compose`。
- 禁止推送到 `H2CO3_main` 或任何其他分支。
