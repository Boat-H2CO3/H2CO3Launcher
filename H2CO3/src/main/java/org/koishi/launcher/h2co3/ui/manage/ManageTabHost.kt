package org.koishi.launcher.h2co3.ui.manage

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.koishi.launcher.h2co3.download.ModpackInstallController
import org.koishi.launcher.h2co3.download.ModpackInstallScreen
import org.koishi.launcher.h2co3.download.ModpackInstallSource
import org.koishi.launcher.h2co3.download.ModpackSelectionScreen
import org.koishi.launcher.h2co3.download.VersionListController
import org.koishi.launcher.h2co3.download.VersionListScreen
import org.koishi.launcher.h2co3.main.MainShellTab
import org.koishi.launcher.h2co3.manage.DatapackListController
import org.koishi.launcher.h2co3.manage.DatapackListScreen
import org.koishi.launcher.h2co3.manage.InstallerListController
import org.koishi.launcher.h2co3.manage.InstallerListScreen
import org.koishi.launcher.h2co3.manage.ManagePageController
import org.koishi.launcher.h2co3.manage.ManagePageScreen
import org.koishi.launcher.h2co3.manage.ManageShellController
import org.koishi.launcher.h2co3.manage.ManageShellScreen
import org.koishi.launcher.h2co3.manage.ModListController
import org.koishi.launcher.h2co3.manage.ModListScreen
import org.koishi.launcher.h2co3.manage.ModUpdatesController
import org.koishi.launcher.h2co3.manage.ModUpdatesScreen
import org.koishi.launcher.h2co3.manage.ModpackFileSelectionController
import org.koishi.launcher.h2co3.manage.ModpackFileSelectionScreen
import org.koishi.launcher.h2co3.manage.ModpackInfoController
import org.koishi.launcher.h2co3.manage.ModpackInfoScreen
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionController
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionScreen
import org.koishi.launcher.h2co3.manage.WorldInfoController
import org.koishi.launcher.h2co3.manage.WorldInfoScreen
import org.koishi.launcher.h2co3.manage.WorldListController
import org.koishi.launcher.h2co3.manage.WorldListScreen
import org.koishi.launcher.h2co3.navigation.DomainNavDispatcher
import org.koishi.launcher.h2co3.navigation.LauncherNavigator
import org.koishi.launcher.h2co3.navigation.ManageLeaf
import org.koishi.launcher.h2co3.navigation.ManageRouteIndex
import org.koishi.launcher.h2co3.navigation.ManageTabGraph
import org.koishi.launcher.h2co3.navigation.ManageTempRoute
import org.koishi.launcher.h2co3.navigation.RoutePayloadRegistry
import org.koishi.launcher.h2co3.navigation.rememberRoutePayload
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.settings.VersionSettingsController
import org.koishi.launcher.h2co3.settings.VersionSettingsScreen
import org.koishi.launcher.h2co3.util.WeakListenerHolder
import org.koishi.launcher.h2co3core.download.RemoteVersion
import org.koishi.launcher.h2co3core.event.EventBus
import org.koishi.launcher.h2co3core.event.EventPriority
import org.koishi.launcher.h2co3core.event.RefreshedVersionsEvent
import org.koishi.launcher.h2co3core.game.World
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.ModAdviser
import org.koishi.launcher.h2co3core.mod.ModManager
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3library.component.BaseActivity
import java.io.File
import java.nio.file.Path
import java.util.function.Consumer

/**
 * Compose manage tab on Navigation Compose: 5 sub-tabs as nested graphs, each
 * with an independent temporary-page back stack (saveState/restoreState).
 * Non-serializable page controllers are stored in [payloadRegistry] scoped to
 * each NavBackStackEntry ViewModelStore.
 */
class ManageTabHost(
    private val context: Context
) {
    private var managePageController: ManagePageController? = null
    private var versionSettingsController: VersionSettingsController? = null
    private var installerListController: InstallerListController? = null
    private var modListController: ModListController? = null
    private var worldListController: WorldListController? = null
    private var currentProfile: Profile? = null
    private var currentVersion: String? = null
    private var selectedVersion: Profile.ProfileVersion? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val navGate = DomainNavDispatcher()
    private val payloadRegistry = RoutePayloadRegistry()
    private var navController: NavController? = null

    var preferredVersionName: String? = null

    var onVersionsRefreshed: () -> Unit = {}

    val shellController = ManageShellController { index ->
        navigateToSubTab(index)
    }

    private val listenerHolder = WeakListenerHolder()
    private val versionsListener = Consumer<RefreshedVersionsEvent> {
        onVersionsRefreshed()
    }

    init {
        ManageNavigator.host = this
        onVersionsRefreshed = { checkSelectedVersion() }
        listenerHolder.add(
            EventBus.EVENT_BUS
                .channel(RefreshedVersionsEvent::class.java)
                .registerWeak(versionsListener, EventPriority.HIGHEST)
        )
    }

    private fun managePageController(): ManagePageController {
        return managePageController ?: createManagePageController(context).also {
            managePageController = it
            currentProfile?.let { profile -> it.loadVersion(profile, currentVersion) }
        }
    }

    private fun versionSettingsController(): VersionSettingsController {
        return versionSettingsController ?: createVersionSettingsController(
            context,
            ManageNavigator.PAGE_ID_MANAGE_SETTING,
            globalSetting = false
        ).also {
            versionSettingsController = it
            currentProfile?.let { profile -> it.loadVersion(profile, currentVersion) }
        }
    }

    private fun installerListController(): InstallerListController {
        return installerListController ?: createInstallerListController(context).also {
            installerListController = it
            it.loadVersion(currentProfile, currentVersion)
        }
    }

    private fun modListController(): ModListController {
        return modListController ?: createModListController(context).also {
            modListController = it
            it.loadVersion(currentProfile, currentVersion)
        }
    }

    private fun worldListController(): WorldListController {
        return worldListController ?: createWorldListController(context).also {
            worldListController = it
            it.loadVersion(currentProfile, currentVersion)
        }
    }

    fun loadVersion(profile: Profile?, version: String?) {
        currentProfile = profile
        currentVersion = version
        managePageController?.loadVersion(profile, version)
        if (profile != null) {
            versionSettingsController?.loadVersion(profile, version)
        }
        installerListController?.loadVersion(profile, version)
        modListController?.loadVersion(profile, version)
        worldListController?.loadVersion(profile, version)
    }

    fun onStart() {
        val profile = getProfile() ?: return
        val version = getVersion() ?: return
        val repository = profile.repository
        if (!repository.isLoaded || !repository.hasVersion(version)) {
            Schedulers.androidUIThread().execute {
                LauncherNavigator.Default.navigateToTab(MainShellTab.HOME)
            }
            return
        }
        loadSelectedVersion(version, profile)
    }

    private fun checkSelectedVersion() {
        Schedulers.androidUIThread().execute {
            val selected = selectedVersion ?: return@execute
            val profile = selected.profile
            val repository = profile.repository
            if (!repository.hasVersion(selected.version)) {
                val preferred = preferredVersionName
                if (preferred != null) {
                    loadSelectedVersion(preferred, profile)
                } else {
                    LauncherNavigator.Default.navigateToTab(MainShellTab.HOME)
                }
            }
        }
    }

    fun setVersion(version: String?, profile: Profile?) {
        selectedVersion = Profile.ProfileVersion(profile, version)
    }

    fun updatePreferredVersionName(name: String?) {
        preferredVersionName = name
    }

    fun loadSelectedVersion(version: String?, profile: Profile?) {
        val previousProfile = getProfile()
        if (selectedVersion != null && previousProfile != null &&
            (!previousProfile.repository.isLoaded || !previousProfile.repository.hasVersion(version))
        ) {
            Schedulers.androidUIThread().execute {
                LauncherNavigator.Default.navigateToTab(MainShellTab.HOME)
            }
            return
        }

        setVersion(version, profile)
        preferredVersionName = version

        dismissAllTempPages()
        loadVersion(profile, version)
    }

    fun getProfile(): Profile? = selectedVersion?.profile

    fun getVersion(): String? = selectedVersion?.version

    fun onResume() {
        versionSettingsController?.onResume()
    }

    fun onRunDirectoryChange(profile: Profile, versionId: String?) {
        modListController().loadVersion(profile, versionId)
        worldListController().loadVersion(profile, versionId)
    }

    // ---- Navigation plumbing ----

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post { action() }
        }
    }

    private fun runNav(action: (NavController) -> Unit) {
        runOnMain {
            navGate.dispatch {
                val nav = navController
                if (nav != null) action(nav)
            }
        }
    }

    private fun navigateToSubTab(index: Int) {
        if (index !in 0 until ManageRouteIndex.TAB_COUNT) return
        runNav { nav ->
            nav.navigate(ManageRouteIndex.graphForIndex(index)) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    private fun pushTemp(
        groupIndex: Int,
        destFactory: (String) -> Any,
        value: Any?,
        onDispose: (() -> Unit)?
    ) {
        runNav { nav ->
            val key = payloadRegistry.put(
                value,
                onDispose = onDispose,
                group = ManageRouteIndex.groupForSubTab(groupIndex)
            )
            nav.navigate(destFactory(key))
        }
    }

    // ---- Public host operations (signatures kept for Java callers) ----

    fun showWorldInfo(world: World) {
        try {
            val controller = createWorldInfoController(context, world)
            pushTemp(
                shellController.selectedIndex,
                { key -> ManageTempRoute.WorldInfo(key) },
                controller,
                null
            )
        } catch (e: Exception) {
            // Preserve the legacy behavior of ignoring info-page construction failures.
        }
    }

    fun showDatapacks(worldDir: Path) {
        val controller = createDatapackListController(context, worldDir)
        pushTemp(
            shellController.selectedIndex,
            { key -> ManageTempRoute.Datapacks(key) },
            controller
        ) { controller.dispose() }
    }

    fun showModpackTypeSelection(profile: Profile, version: String) {
        val controller = ModpackTypeSelectionPage.createController(context as BaseActivity, profile, version)
        pushTemp(
            shellController.selectedIndex,
            { key -> ManageTempRoute.ModpackTypeSelection(key) },
            controller,
            null
        )
    }

    fun showModpackSelection(profile: Profile, updateVersion: String) {
        val handler = ManageModpackSelectionHandler(
            context = context,
            activity = context as Activity,
            profile = profile,
            onLocal = { file ->
                replaceTopWithModpackInstall(profile, updateVersion, ModpackInstallSource.Local(file))
            },
            onRemote = { manifest ->
                replaceTopWithModpackInstall(profile, updateVersion, ModpackInstallSource.Remote(manifest))
            }
        )
        pushTemp(
            shellController.selectedIndex,
            { key -> ManageTempRoute.ModpackSelection(key) },
            handler,
            null
        )
    }

    fun showModpackInfo(
        profile: Profile,
        version: String,
        type: String,
        options: ModpackExportInfo.Options
    ) {
        val controller = createModpackInfoController(context as BaseActivity, profile, version, type, options)
        pushTemp(
            shellController.selectedIndex,
            { key -> ManageTempRoute.ModpackInfo(key) },
            controller,
            null
        )
    }

    fun showModpackFileSelection(
        profile: Profile,
        version: String,
        type: String,
        adviser: ModAdviser,
        exportInfo: ModpackExportInfo,
        file: File
    ) {
        val controller = createModpackFileSelectionController(
            context as BaseActivity,
            profile,
            version,
            type,
            adviser,
            exportInfo,
            file
        )
        pushTemp(
            shellController.selectedIndex,
            { key -> ManageTempRoute.ModpackFileSelection(key) },
            controller,
            null
        )
    }

    fun showModUpdates(
        onRefresh: Runnable,
        modManager: ModManager,
        list: List<LocalModFile.ModUpdate>
    ) {
        val controller = createModUpdatesController(context, onRefresh, modManager, list)
        pushTemp(
            shellController.selectedIndex,
            { key -> ManageTempRoute.ModUpdates(key) },
            controller
        ) { controller.dispose() }
    }

    fun showInstallerVersionChooser(
        gameVersion: String,
        libraryId: String,
        callback: Consumer<RemoteVersion>
    ) {
        val controller = createManageInstallerVersionController(
            context = context,
            gameVersion = gameVersion,
            libraryId = libraryId,
            callback = { remoteVersion -> callback.accept(remoteVersion) }
        )
        pushTemp(
            shellController.selectedIndex,
            { key -> ManageTempRoute.InstallerVersion(key) },
            controller
        ) { controller.dispose() }
    }

    private fun replaceTopWithModpackInstall(
        profile: Profile,
        updateVersion: String?,
        source: ModpackInstallSource
    ) {
        // Legacy behavior: pop current selection page then push install page, so
        // back from install returns to the sub-tab root rather than selection.
        runNav { nav ->
            if (ManageRouteIndex.isTempRoute(nav.currentBackStackEntry?.destination?.route)) {
                nav.popBackStack()
            }
            val controller = createManageModpackInstallDeps(
                context = context,
                profile = profile,
                updateVersion = updateVersion,
                source = source,
                onDismiss = { popCurrentTemp() }
            )
            val key = payloadRegistry.put(
                controller,
                onDispose = { controller.dispose() },
                group = ManageRouteIndex.groupForSubTab(shellController.selectedIndex)
            )
            nav.navigate(ManageTempRoute.ModpackInstall(key))
        }
    }

    fun popCurrentTemp(): Boolean {
        var result = false
        runOnMain {
            val nav = navController
            if (nav != null && ManageRouteIndex.isTempRoute(nav.currentBackStackEntry?.destination?.route)) {
                result = nav.popBackStack()
            }
        }
        return result
    }

    fun dismissAllTempPages() {
        runNav {
            for (group in ManageRouteIndex.allGroups()) {
                payloadRegistry.releaseGroup(group)
            }
            // Pop active branch temp pages immediately; saved (inactive) branches
            // also drop stale temp destinations via rememberRoutePayload == null.
            val nav = navController
            if (nav != null && ManageRouteIndex.isTempRoute(nav.currentBackStackEntry?.destination?.route)) {
                nav.popBackStack()
            }
        }
    }

    fun dismissAllTempPagesCreatedByPage(pageId: Int) {
        val index = ManageRouteIndex.indexForLegacyPageId(pageId) ?: return
        runNav { nav ->
            payloadRegistry.releaseGroup(ManageRouteIndex.groupForSubTab(index))
            if (shellController.selectedIndex == index &&
                ManageRouteIndex.isTempRoute(nav.currentBackStackEntry?.destination?.route)
            ) {
                val root: Any = when (index) {
                    0 -> ManageLeaf.OverviewRoot
                    1 -> ManageLeaf.SettingRoot
                    2 -> ManageLeaf.InstallRoot
                    3 -> ManageLeaf.ModRoot
                    else -> ManageLeaf.WorldRoot
                }
                nav.popBackStack(root, inclusive = false)
            }
        }
    }

    fun onBackPressed(): Boolean = popCurrentTemp()

    @Composable
    fun Content() {
        val nav = rememberNavController()
        val backStackEntry by nav.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route

        LaunchedEffect(currentRoute) {
            val rootIndex = ManageRouteIndex.subTabIndexForRootRoute(currentRoute)
            if (rootIndex != null) {
                shellController.syncSelection(rootIndex)
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            ManageShellScreen(controller = shellController) {
                NavHost(navController = nav, startDestination = ManageTabGraph.Overview) {
                    navigation<ManageTabGraph.Overview>(startDestination = ManageLeaf.OverviewRoot) {
                        composable<ManageLeaf.OverviewRoot> {
                            ManagePageScreen(controller = managePageController())
                        }
                    }
                    navigation<ManageTabGraph.Setting>(startDestination = ManageLeaf.SettingRoot) {
                        composable<ManageLeaf.SettingRoot> {
                            VersionSettingsScreen(controller = versionSettingsController())
                        }
                    }
                    navigation<ManageTabGraph.Install>(startDestination = ManageLeaf.InstallRoot) {
                        composable<ManageLeaf.InstallRoot> {
                            InstallerListScreen(controller = installerListController())
                        }
                    }
                    navigation<ManageTabGraph.Mod>(startDestination = ManageLeaf.ModRoot) {
                        composable<ManageLeaf.ModRoot> {
                            ModListScreen(controller = modListController())
                        }
                    }
                    navigation<ManageTabGraph.World>(startDestination = ManageLeaf.WorldRoot) {
                        composable<ManageLeaf.WorldRoot> {
                            WorldListScreen(controller = worldListController())
                        }
                    }

                    composable<ManageTempRoute.WorldInfo> { entry ->
                        val r = entry.toRoute<ManageTempRoute.WorldInfo>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, WorldInfoController::class.java)
                        if (c != null) {
                            WorldInfoScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.Datapacks> { entry ->
                        val r = entry.toRoute<ManageTempRoute.Datapacks>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, DatapackListController::class.java)
                        if (c != null) {
                            DatapackListScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.ModpackTypeSelection> { entry ->
                        val r = entry.toRoute<ManageTempRoute.ModpackTypeSelection>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, ModpackTypeSelectionController::class.java)
                        if (c != null) {
                            ModpackTypeSelectionScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.ModpackInfo> { entry ->
                        val r = entry.toRoute<ManageTempRoute.ModpackInfo>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, ModpackInfoController::class.java)
                        if (c != null) {
                            ModpackInfoScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.ModpackFileSelection> { entry ->
                        val r = entry.toRoute<ManageTempRoute.ModpackFileSelection>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, ModpackFileSelectionController::class.java)
                        if (c != null) {
                            ModpackFileSelectionScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.ModUpdates> { entry ->
                        val r = entry.toRoute<ManageTempRoute.ModUpdates>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, ModUpdatesController::class.java)
                        if (c != null) {
                            ModUpdatesScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.InstallerVersion> { entry ->
                        val r = entry.toRoute<ManageTempRoute.InstallerVersion>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, VersionListController::class.java)
                        if (c != null) {
                            VersionListScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.ModpackSelection> { entry ->
                        val r = entry.toRoute<ManageTempRoute.ModpackSelection>()
                        val h = rememberRoutePayload(payloadRegistry, r.key, ManageModpackSelectionHandler::class.java)
                        if (h != null) {
                            ModpackSelectionScreen(
                                onChooseLocal = { h.chooseLocal() },
                                onChooseRemote = { h.chooseRemote() }
                            )
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<ManageTempRoute.ModpackInstall> { entry ->
                        val r = entry.toRoute<ManageTempRoute.ModpackInstall>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, ModpackInstallController::class.java)
                        if (c != null) {
                            ModpackInstallScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                }
            }

            // Domain BackHandler is composed after NavHost and registered on the
            // same OnBackPressedDispatcher (LIFO), so it overrides NavHost's
            // default BackHandler (avoiding nested-graph [Graph, Leaf] ambiguity).
            BackHandler(enabled = true) {
                if (!popCurrentTemp()) {
                    exitDomainToHome()
                }
            }
        }

        DisposableEffect(nav) {
            navController = nav
            onDispose {
                if (navController === nav) {
                    navController = null
                }
                navGate.markNotReady()
            }
        }

        LaunchedEffect(nav) {
            // NavHost sets its graph during composition; safe to run queued nav.
            navGate.markReady()
        }
    }

    private fun exitDomainToHome() {
        if (!LauncherNavigator.Default.popToHome()) {
            if (!LauncherNavigator.Default.popBackStack()) {
                LauncherNavigator.Default.navigateToTab(MainShellTab.HOME)
            }
        }
    }

    @Composable
    private fun PopMissingPayload(nav: NavController, payloadKey: String) {
        LaunchedEffect(payloadKey) {
            nav.popBackStack()
        }
        Box(modifier = Modifier.fillMaxSize())
    }

    fun onDestroy() {
        if (ManageNavigator.host === this) {
            ManageNavigator.host = null
        }
        dismissAllTempPages()
        payloadRegistry.clear()
        navGate.clearPending()
        versionSettingsController?.dispose()
        versionSettingsController = null
        modListController?.dispose()
        modListController = null
        worldListController?.dispose()
        worldListController = null
        managePageController = null
        installerListController = null
    }
}

object ManageNavigator {
    const val PAGE_ID_MANAGE_MANAGE = 15000
    const val PAGE_ID_MANAGE_SETTING = 15001
    const val PAGE_ID_MANAGE_INSTALL = 15002
    const val PAGE_ID_MANAGE_MOD = 15003
    const val PAGE_ID_MANAGE_WORLD = 15004

    @JvmStatic
    internal var host: ManageTabHost? = null

    @JvmStatic
    fun onPreferredVersionNameChanged(name: String?) {
        host?.updatePreferredVersionName(name)
    }

    @JvmStatic
    fun dismissCurrentTempPage() {
        host?.popCurrentTemp()
    }

    @JvmStatic
    fun dismissAllTempPagesCreatedByPage(pageId: Int) {
        host?.dismissAllTempPagesCreatedByPage(pageId)
    }

    @JvmStatic
    fun showWorldInfo(world: World) {
        host?.showWorldInfo(world)
    }

    @JvmStatic
    fun showDatapacks(worldDir: Path) {
        host?.showDatapacks(worldDir)
    }

    @JvmStatic
    fun showModpackTypeSelection(profile: Profile, version: String) {
        host?.showModpackTypeSelection(profile, version)
    }

    @JvmStatic
    fun showModpackSelection(profile: Profile, updateVersion: String) {
        host?.showModpackSelection(profile, updateVersion)
    }

    @JvmStatic
    fun showModpackInfo(
        profile: Profile,
        version: String,
        type: String,
        options: ModpackExportInfo.Options
    ) {
        host?.showModpackInfo(profile, version, type, options)
    }

    @JvmStatic
    fun showModpackFileSelection(
        profile: Profile,
        version: String,
        type: String,
        adviser: ModAdviser,
        exportInfo: ModpackExportInfo,
        file: File
    ) {
        host?.showModpackFileSelection(profile, version, type, adviser, exportInfo, file)
    }

    @JvmStatic
    fun showModUpdates(
        onRefresh: Runnable,
        modManager: ModManager,
        list: List<LocalModFile.ModUpdate>
    ) {
        host?.showModUpdates(onRefresh, modManager, list)
    }

    @JvmStatic
    fun showInstallerVersionChooser(
        context: Context,
        gameVersion: String,
        libraryId: String,
        callback: Consumer<RemoteVersion>
    ) {
        host?.showInstallerVersionChooser(gameVersion, libraryId, callback)
    }

    @JvmStatic
    fun onRunDirectoryChange(profile: Profile, versionId: String?) {
        host?.onRunDirectoryChange(profile, versionId)
    }
}
