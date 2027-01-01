package org.koishi.launcher.h2co3.ui.download

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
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
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.version.Versions
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.util.function.Consumer

private sealed interface DownloadRoute {
    @Composable
    fun Content()

    fun dispose() {}
}

private class InstallersRoute(
    private val controller: GameInstallerController
) : DownloadRoute {
    @Composable
    override fun Content() {
        GameInstallerScreen(controller = controller)
    }
}

private class InstallerVersionRoute(
    private val controller: VersionListController
) : DownloadRoute {
    @Composable
    override fun Content() {
        VersionListScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

private class ModInfoRoute(
    private val controller: RemoteModInfoController
) : DownloadRoute {
    @Composable
    override fun Content() {
        RemoteModInfoScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

private class ModVersionRoute(
    private val session: RemoteModVersionSession
) : DownloadRoute {
    @Composable
    override fun Content() {
        RemoteModVersionScreen(controller = session.controller)
    }
}

private class ModDownloadRoute(
    private val controller: RemoteModDownloadController
) : DownloadRoute {
    @Composable
    override fun Content() {
        RemoteModDownloadScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

private class ModpackSelectionRoute(
    private val handler: ModpackSelectionHandler
) : DownloadRoute {
    @Composable
    override fun Content() {
        ModpackSelectionScreen(
            onChooseLocal = { handler.chooseLocal() },
            onChooseRemote = { handler.chooseRemote() }
        )
    }
}

private class ModpackInstallRoute(
    private val controller: ModpackInstallController
) : DownloadRoute {
    @Composable
    override fun Content() {
        ModpackInstallScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

internal class DownloadUIHost(
    private val context: Context
) {
    private val stacks = Array(DownloadShellController.TAB_COUNT) { mutableStateListOf<DownloadRoute>() }
    private val downloadControllers = mutableMapOf<DownloadKind, DownloadSearchController>()
    private var installVersionController: VersionListController? = null
    private var profile: Profile? = null
    private var selectedVersionListener: InvalidationListener? = null

    val shellController = DownloadShellController { _ -> }

    init {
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

    private fun downloadKindForTab(tab: Int): DownloadKind = when (tab) {
        1 -> DownloadKind.MODPACK
        2 -> DownloadKind.MOD
        3 -> DownloadKind.RESOURCE_PACK
        4 -> DownloadKind.WORLD
        else -> DownloadKind.SHADER_PACK
    }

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
                push(InstallerVersionRoute(versionController))
            }
        )
        push(InstallersRoute(controller))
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
                push(ModDownloadRoute(controller))
            }
        )
        push(ModVersionRoute(session))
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
        push(ModInfoRoute(controller))
    }

    fun pushModpackSelection(profile: Profile) {
        val handler = ModpackSelectionHandler(
            context = context,
            activity = context as Activity,
            profile = profile,
            onLocal = { file -> replaceTopWithModpackInstall(profile, null, ModpackInstallSource.Local(file)) },
            onRemote = { manifest -> replaceTopWithModpackInstall(profile, null, ModpackInstallSource.Remote(manifest)) }
        )
        push(ModpackSelectionRoute(handler))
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
        push(ModpackInstallRoute(deps.controller))
    }

    private fun replaceTopWithModpackInstall(
        profile: Profile,
        updateVersion: String?,
        source: ModpackInstallSource
    ) {
        popCurrentTemp()
        pushModpackInstall(profile, updateVersion, source)
    }

    private fun push(route: DownloadRoute) {
        stacks[shellController.selectedIndex].add(route)
    }

    fun popCurrentTemp(): Boolean {
        val stack = stacks[shellController.selectedIndex]
        if (stack.isEmpty()) return false
        val route = stack.removeAt(stack.lastIndex)
        route.dispose()
        return true
    }

    fun onBackPressed(): Boolean = popCurrentTemp()

    @Composable
    fun Content() {
        val tab = shellController.selectedIndex
        val stack = stacks[tab]
        val route = stack.lastOrNull()
        DownloadShellScreen(controller = shellController) {
            if (route != null) {
                route.Content()
            } else if (tab == 0) {
                VersionListScreen(controller = installVersionController())
            } else {
                DownloadSearchScreen(controller = downloadController(downloadKindForTab(tab)))
            }
        }
    }

    fun onDestroy() {
        installVersionController?.dispose()
        installVersionController = null
        downloadControllers.values.forEach { it.dispose() }
        downloadControllers.clear()
        stacks.forEach { stack ->
            stack.forEach { it.dispose() }
            stack.clear()
        }
    }
}

object DownloadNavigator {
    @JvmStatic
    internal var host: DownloadUIHost? = null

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

/**
 * Compose download tab: six top tabs, Compose search/version-list root pages
 * and a Compose route stack for installers, add-on details and modpack flows.
 */
class DownloadUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: DownloadUIHost
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        host.Content()
    }
) {

    constructor(context: Context, parent: H2CO3LauncherUILayout) : this(
        context,
        parent,
        DownloadUIHost(context)
    )

    init {
        DownloadNavigator.host = host
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onBackPressed() {
        if (!host.onBackPressed()) {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (DownloadNavigator.host === host) {
            DownloadNavigator.host = null
        }
        host.onDestroy()
        super.onDestroy()
    }
}
