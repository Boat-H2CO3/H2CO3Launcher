package org.koishi.launcher.h2co3.ui.download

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
import org.koishi.launcher.h2co3.download.DownloadKind
import org.koishi.launcher.h2co3.download.DownloadSearchController
import org.koishi.launcher.h2co3.download.DownloadSearchScreen
import org.koishi.launcher.h2co3.download.DownloadShellController
import org.koishi.launcher.h2co3.download.DownloadShellScreen
import org.koishi.launcher.h2co3.download.GameInstallerController
import org.koishi.launcher.h2co3.download.GameInstallerScreen
import org.koishi.launcher.h2co3.download.ModpackInstallController
import org.koishi.launcher.h2co3.download.ModpackInstallScreen
import org.koishi.launcher.h2co3.download.ModpackInstallSource
import org.koishi.launcher.h2co3.download.ModpackSelectionScreen
import org.koishi.launcher.h2co3.download.RemoteModDownloadController
import org.koishi.launcher.h2co3.download.RemoteModDownloadScreen
import org.koishi.launcher.h2co3.download.RemoteModInfoController
import org.koishi.launcher.h2co3.download.RemoteModInfoScreen
import org.koishi.launcher.h2co3.download.RemoteModVersionScreen
import org.koishi.launcher.h2co3.download.VersionListController
import org.koishi.launcher.h2co3.download.VersionListScreen
import org.koishi.launcher.h2co3.main.MainShellTab
import org.koishi.launcher.h2co3.navigation.DomainNavDispatcher
import org.koishi.launcher.h2co3.navigation.DownloadLeaf
import org.koishi.launcher.h2co3.navigation.DownloadRouteIndex
import org.koishi.launcher.h2co3.navigation.DownloadTabGraph
import org.koishi.launcher.h2co3.navigation.DownloadTempRoute
import org.koishi.launcher.h2co3.navigation.LauncherNavigator
import org.koishi.launcher.h2co3.navigation.RoutePayloadRegistry
import org.koishi.launcher.h2co3.navigation.rememberRoutePayload
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.version.Versions
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import java.io.File
import java.util.function.Consumer

/**
 * Compose download tab on Navigation Compose: 6 sub-tabs as nested graphs with
 * independent temporary-page back stacks (saveState/restoreState), controllers
 * kept in [payloadRegistry] and disposed with each NavBackStackEntry.
 */
class DownloadTabHost(
    private val context: Context
) {
    private val downloadControllers = mutableMapOf<DownloadKind, DownloadSearchController>()
    private var installVersionController: VersionListController? = null
    private var profile: Profile? = null
    private var selectedVersionListener: InvalidationListener? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val navGate = DomainNavDispatcher()
    private val payloadRegistry = RoutePayloadRegistry()
    private var navController: NavController? = null

    val shellController = DownloadShellController { index ->
        navigateToSubTab(index)
    }

    init {
        DownloadNavigator.host = this
        Profiles.registerVersionsListener(Consumer { updated -> loadVersions(updated) })
        loadVersions(Profiles.getSelectedProfile())
    }

    private fun loadVersions(updated: Profile?) {
        if (updated != null && updated == Profiles.getSelectedProfile()) {
            profile = updated
            if (selectedVersionListener == null) {
                val listener = InvalidationListener {
                    downloadControllers.values.forEach { controller ->
                        val current = profile
                        if (current != null) {
                            controller.profileVersion = Profile.ProfileVersion(current, null)
                        }
                    }
                }
                selectedVersionListener = listener
                updated.selectedVersionProperty().addListener(listener)
            }
            downloadControllers.values.forEach { controller ->
                controller.profileVersion = Profile.ProfileVersion(updated, null)
            }
        }
    }

    private fun downloadKindForTab(tab: Int): DownloadKind = DownloadRouteIndex.downloadKindForTab(tab)

    private fun downloadController(kind: DownloadKind): DownloadSearchController {
        return downloadControllers.getOrPut(kind) {
            createDownloadSearchController(
                context = context,
                kind = kind,
                openAddon = { mod -> openAddon(kind, mod) },
                installModpack = { Versions.importModpack(context) }
            ).also { controller ->
                profile?.let { controller.profileVersion = Profile.ProfileVersion(it, null) }
            }
        }
    }

    private fun installVersionController(): VersionListController {
        return installVersionController ?: createInstallVersionController(
            context = context,
            openInstaller = { gameVersion -> openInstallers(gameVersion) }
        ).also { installVersionController = it }
    }

    private fun openInstallers(gameVersion: String) {
        val controller = createInstallersController(
            context = context,
            gameVersion = gameVersion,
            openVersionChooser = { gv, libraryId, onSelected ->
                val versionController = createInstallerVersionController(
                    context = context,
                    gameVersion = gv,
                    libraryId = libraryId,
                    isActive = { true },
                    callback = { remoteVersion ->
                        onSelected(remoteVersion)
                        popCurrentTemp()
                    }
                )
                pushInstallerVersion(versionController)
            }
        )
        pushTemp(
            { key -> DownloadTempRoute.Installers(key) },
            controller,
            null
        )
    }

    private fun pushInstallerVersion(versionController: VersionListController) {
        pushTemp(
            { key -> DownloadTempRoute.InstallerVersion(key) },
            versionController
        ) { versionController.dispose() }
    }

    private fun pushModVersions(
        kind: DownloadKind,
        searchController: DownloadSearchController,
        versions: List<RemoteMod.Version>
    ) {
        val callback = downloadCallbackFor(context, kind)
        val session = RemoteModVersionSession(
            context = context,
            profileVersion = searchController.profileVersion,
            callback = callback,
            versions = versions,
            showDetails = kind == DownloadKind.MOD,
            openDetails = { versionSession, modVersion ->
                val controller = createRemoteModDownloadController(
                    context = context,
                    repository = searchController.currentRepository,
                    modVersion = modVersion,
                    openAddon = { mod -> openAddon(kind, mod) },
                    download = { file -> versionSession.download(file) },
                    saveAs = { file -> versionSession.saveAs(file) },
                    back = { popCurrentTemp() }
                )
                pushRemoteModDownload(controller)
            }
        )
        pushTemp(
            { key -> DownloadTempRoute.ModVersion(key) },
            session,
            null
        )
    }

    private fun pushRemoteModDownload(controller: RemoteModDownloadController) {
        pushTemp(
            { key -> DownloadTempRoute.ModDownload(key) },
            controller
        ) { controller.dispose() }
    }

    private fun openAddon(kind: DownloadKind, mod: RemoteMod) {
        val searchController = downloadController(kind)
        val controller = createRemoteModInfoController(
            context = context,
            repository = searchController.currentRepository,
            addon = mod,
            localizeCategory = { categoryId -> searchController.localizeCategory(categoryId) },
            openVersions = { versions ->
                pushModVersions(kind, searchController, versions)
            }
        )
        pushTemp(
            { key -> DownloadTempRoute.ModInfo(key) },
            controller
        ) { controller.dispose() }
    }

    fun pushModpackSelection(profile: Profile) {
        val handler = ModpackSelectionHandler(
            context = context,
            activity = context as Activity,
            profile = profile,
            onLocal = { file -> replaceTopWithModpackInstall(profile, null, ModpackInstallSource.Local(file)) },
            onRemote = { manifest -> replaceTopWithModpackInstall(profile, null, ModpackInstallSource.Remote(manifest)) }
        )
        pushTemp(
            { key -> DownloadTempRoute.ModpackSelection(key) },
            handler,
            null
        )
    }

    fun pushLocalModpack(profile: Profile, updateVersion: String?, file: File) {
        pushModpackInstall(profile, updateVersion, ModpackInstallSource.Local(file))
    }

    fun pushRemoteModpack(profile: Profile, updateVersion: String?, manifest: ServerModpackManifest) {
        pushModpackInstall(profile, updateVersion, ModpackInstallSource.Remote(manifest))
    }

    private fun pushModpackInstall(
        profile: Profile,
        updateVersion: String?,
        source: ModpackInstallSource
    ) {
        val deps = createModpackInstallDeps(
            context = context,
            profile = profile,
            updateVersion = updateVersion,
            source = source,
            onDismiss = { popCurrentTemp() }
        )
        val controller = deps.controller
        pushTemp(
            { key -> DownloadTempRoute.ModpackInstall(key) },
            controller
        ) { controller.dispose() }
    }

    private fun replaceTopWithModpackInstall(
        profile: Profile,
        updateVersion: String?,
        source: ModpackInstallSource
    ) {
        runNav { nav ->
            if (DownloadRouteIndex.isTempRoute(nav.currentBackStackEntry?.destination?.route)) {
                nav.popBackStack()
            }
            val deps = createModpackInstallDeps(
                context = context,
                profile = profile,
                updateVersion = updateVersion,
                source = source,
                onDismiss = { popCurrentTemp() }
            )
            val controller = deps.controller
            val key = payloadRegistry.put(
                controller,
                onDispose = { controller.dispose() },
                group = DownloadRouteIndex.groupForSubTab(shellController.selectedIndex)
            )
            nav.navigate(DownloadTempRoute.ModpackInstall(key))
        }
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
        if (index !in 0 until DownloadRouteIndex.TAB_COUNT) return
        runNav { nav ->
            nav.navigate(DownloadRouteIndex.graphForIndex(index)) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    private fun pushTemp(
        destFactory: (String) -> Any,
        value: Any?,
        onDispose: (() -> Unit)?
    ) {
        runNav { nav ->
            val key = payloadRegistry.put(
                value,
                onDispose = onDispose,
                group = DownloadRouteIndex.groupForSubTab(shellController.selectedIndex)
            )
            nav.navigate(destFactory(key))
        }
    }

    fun popCurrentTemp(): Boolean {
        var result = false
        runOnMain {
            val nav = navController
            if (nav != null && DownloadRouteIndex.isTempRoute(nav.currentBackStackEntry?.destination?.route)) {
                result = nav.popBackStack()
            }
        }
        return result
    }

    private fun releaseAllTempPages() {
        for (group in DownloadRouteIndex.allGroups()) {
            payloadRegistry.releaseGroup(group)
        }
    }

    fun onBackPressed(): Boolean = popCurrentTemp()

    @Composable
    fun Content() {
        val nav = rememberNavController()
        val backStackEntry by nav.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route

        LaunchedEffect(currentRoute) {
            val rootIndex = DownloadRouteIndex.subTabIndexForRootRoute(currentRoute)
            if (rootIndex != null) {
                shellController.syncSelection(rootIndex)
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            DownloadShellScreen(controller = shellController) {
                NavHost(navController = nav, startDestination = DownloadTabGraph.Install) {
                    navigation<DownloadTabGraph.Install>(startDestination = DownloadLeaf.InstallRoot) {
                        composable<DownloadLeaf.InstallRoot> {
                            VersionListScreen(controller = installVersionController())
                        }
                    }
                    navigation<DownloadTabGraph.Modpack>(startDestination = DownloadLeaf.ModpackRoot) {
                        composable<DownloadLeaf.ModpackRoot> {
                            DownloadSearchScreen(controller = downloadController(downloadKindForTab(1)))
                        }
                    }
                    navigation<DownloadTabGraph.Mod>(startDestination = DownloadLeaf.ModRoot) {
                        composable<DownloadLeaf.ModRoot> {
                            DownloadSearchScreen(controller = downloadController(downloadKindForTab(2)))
                        }
                    }
                    navigation<DownloadTabGraph.ResourcePack>(startDestination = DownloadLeaf.ResourcePackRoot) {
                        composable<DownloadLeaf.ResourcePackRoot> {
                            DownloadSearchScreen(controller = downloadController(downloadKindForTab(3)))
                        }
                    }
                    navigation<DownloadTabGraph.World>(startDestination = DownloadLeaf.WorldRoot) {
                        composable<DownloadLeaf.WorldRoot> {
                            DownloadSearchScreen(controller = downloadController(downloadKindForTab(4)))
                        }
                    }
                    navigation<DownloadTabGraph.ShaderPack>(startDestination = DownloadLeaf.ShaderPackRoot) {
                        composable<DownloadLeaf.ShaderPackRoot> {
                            DownloadSearchScreen(controller = downloadController(downloadKindForTab(5)))
                        }
                    }

                    composable<DownloadTempRoute.Installers> { entry ->
                        val r = entry.toRoute<DownloadTempRoute.Installers>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, GameInstallerController::class.java)
                        if (c != null) {
                            GameInstallerScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<DownloadTempRoute.InstallerVersion> { entry ->
                        val r = entry.toRoute<DownloadTempRoute.InstallerVersion>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, VersionListController::class.java)
                        if (c != null) {
                            VersionListScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<DownloadTempRoute.ModInfo> { entry ->
                        val r = entry.toRoute<DownloadTempRoute.ModInfo>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, RemoteModInfoController::class.java)
                        if (c != null) {
                            RemoteModInfoScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<DownloadTempRoute.ModVersion> { entry ->
                        val r = entry.toRoute<DownloadTempRoute.ModVersion>()
                        val s = rememberRoutePayload(payloadRegistry, r.key, RemoteModVersionSession::class.java)
                        if (s != null) {
                            RemoteModVersionScreen(controller = s.controller)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<DownloadTempRoute.ModDownload> { entry ->
                        val r = entry.toRoute<DownloadTempRoute.ModDownload>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, RemoteModDownloadController::class.java)
                        if (c != null) {
                            RemoteModDownloadScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<DownloadTempRoute.ModpackSelection> { entry ->
                        val r = entry.toRoute<DownloadTempRoute.ModpackSelection>()
                        val h = rememberRoutePayload(payloadRegistry, r.key, ModpackSelectionHandler::class.java)
                        if (h != null) {
                            ModpackSelectionScreen(
                                onChooseLocal = { h.chooseLocal() },
                                onChooseRemote = { h.chooseRemote() }
                            )
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                    composable<DownloadTempRoute.ModpackInstall> { entry ->
                        val r = entry.toRoute<DownloadTempRoute.ModpackInstall>()
                        val c = rememberRoutePayload(payloadRegistry, r.key, ModpackInstallController::class.java)
                        if (c != null) {
                            ModpackInstallScreen(controller = c)
                        } else {
                            PopMissingPayload(nav, r.key)
                        }
                    }
                }
            }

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
        if (DownloadNavigator.host === this) {
            DownloadNavigator.host = null
        }
        releaseAllTempPages()
        payloadRegistry.clear()
        navGate.clearPending()
        installVersionController?.dispose()
        installVersionController = null
        downloadControllers.values.forEach { it.dispose() }
        downloadControllers.clear()
    }
}

object DownloadNavigator {
    @JvmStatic
    internal var host: DownloadTabHost? = null

    @JvmStatic
    fun dismissCurrentTempPage() {
        host?.popCurrentTemp()
    }

    @JvmStatic
    fun showModpackSelection(context: Context, profile: Profile) {
        host?.pushModpackSelection(profile)
    }

    @JvmStatic
    fun showLocalModpack(
        context: Context,
        profile: Profile,
        updateVersion: String?,
        file: File
    ) {
        host?.pushLocalModpack(profile, updateVersion, file)
    }

    @JvmStatic
    fun showRemoteModpack(
        context: Context,
        profile: Profile,
        updateVersion: String?,
        manifest: ServerModpackManifest
    ) {
        host?.pushRemoteModpack(profile, updateVersion, manifest)
    }
}
