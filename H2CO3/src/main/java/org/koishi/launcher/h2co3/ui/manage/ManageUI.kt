package org.koishi.launcher.h2co3.ui.manage

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import org.koishi.launcher.h2co3.activity.H2CO3MainActivity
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
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.settings.VersionSettingsController
import org.koishi.launcher.h2co3.settings.VersionSettingsScreen
import org.koishi.launcher.h2co3.ui.ComposePage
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
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.nio.file.Path
import java.util.function.Consumer

private sealed interface ManageRoute {
    @Composable
    fun Content()

    fun dispose() {}
}

private class WorldInfoRoute(
    private val controller: WorldInfoController
) : ManageRoute {
    @Composable
    override fun Content() {
        WorldInfoScreen(controller = controller)
    }
}

private class DatapackListRoute(
    private val controller: DatapackListController
) : ManageRoute {
    @Composable
    override fun Content() {
        DatapackListScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

private class ModpackTypeSelectionRoute(
    private val controller: ModpackTypeSelectionController
) : ManageRoute {
    @Composable
    override fun Content() {
        ModpackTypeSelectionScreen(controller = controller)
    }
}

private class ModpackInfoRoute(
    private val controller: ModpackInfoController
) : ManageRoute {
    @Composable
    override fun Content() {
        ModpackInfoScreen(controller = controller)
    }
}

private class ModpackFileSelectionRoute(
    private val controller: ModpackFileSelectionController
) : ManageRoute {
    @Composable
    override fun Content() {
        ModpackFileSelectionScreen(controller = controller)
    }
}

private class ModUpdatesRoute(
    private val controller: ModUpdatesController
) : ManageRoute {
    @Composable
    override fun Content() {
        ModUpdatesScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

private class InstallerVersionRoute(
    private val controller: VersionListController
) : ManageRoute {
    @Composable
    override fun Content() {
        VersionListScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

private class ModpackSelectionRoute(
    private val handler: ManageModpackSelectionHandler
) : ManageRoute {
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
) : ManageRoute {
    @Composable
    override fun Content() {
        ModpackInstallScreen(controller = controller)
    }

    override fun dispose() {
        controller.dispose()
    }
}

internal class ManageUIHost(
    private val context: Context
) {
    private val stacks = Array(ManageShellController.TAB_COUNT) { mutableStateListOf<ManageRoute>() }
    private var managePageController: ManagePageController? = null
    private var versionSettingsController: VersionSettingsController? = null
    private var installerListController: InstallerListController? = null
    private var modListController: ModListController? = null
    private var worldListController: WorldListController? = null
    private var currentProfile: Profile? = null
    private var currentVersion: String? = null

    var onVersionsRefreshed: () -> Unit = {}

    val shellController = ManageShellController { _ -> }

    private val listenerHolder = WeakListenerHolder()
    private val versionsListener = Consumer<RefreshedVersionsEvent> {
        onVersionsRefreshed()
    }

    init {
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

    fun onResume() {
        versionSettingsController?.onResume()
    }

    fun onRunDirectoryChange(profile: Profile, versionId: String?) {
        modListController().loadVersion(profile, versionId)
        worldListController().loadVersion(profile, versionId)
    }

    fun showWorldInfo(world: World) {
        try {
            push(WorldInfoRoute(createWorldInfoController(context, world)))
        } catch (e: Exception) {
            // Preserve the legacy behavior of ignoring info-page construction failures.
        }
    }

    fun showDatapacks(worldDir: Path) {
        push(DatapackListRoute(createDatapackListController(context, worldDir)))
    }

    fun showModpackTypeSelection(profile: Profile, version: String) {
        push(
            ModpackTypeSelectionRoute(
                ModpackTypeSelectionPage.createController(context as BaseActivity, profile, version)
            )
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
        push(ModpackSelectionRoute(handler))
    }

    fun showModpackInfo(
        profile: Profile,
        version: String,
        type: String,
        options: ModpackExportInfo.Options
    ) {
        push(
            ModpackInfoRoute(
                createModpackInfoController(context as BaseActivity, profile, version, type, options)
            )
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
        push(
            ModpackFileSelectionRoute(
                createModpackFileSelectionController(
                    context as BaseActivity,
                    profile,
                    version,
                    type,
                    adviser,
                    exportInfo,
                    file
                )
            )
        )
    }

    fun showModUpdates(
        onRefresh: Runnable,
        modManager: ModManager,
        list: List<LocalModFile.ModUpdate>
    ) {
        push(ModUpdatesRoute(createModUpdatesController(context, onRefresh, modManager, list)))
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
        push(InstallerVersionRoute(controller))
    }

    private fun replaceTopWithModpackInstall(
        profile: Profile,
        updateVersion: String?,
        source: ModpackInstallSource
    ) {
        popCurrentTemp()
        val controller = createManageModpackInstallDeps(
            context = context,
            profile = profile,
            updateVersion = updateVersion,
            source = source,
            onDismiss = { popCurrentTemp() }
        )
        push(ModpackInstallRoute(controller))
    }

    private fun push(route: ManageRoute) {
        stacks[shellController.selectedIndex].add(route)
    }

    fun popCurrentTemp(): Boolean {
        val stack = stacks[shellController.selectedIndex]
        if (stack.isEmpty()) return false
        val route = stack.removeAt(stack.lastIndex)
        route.dispose()
        return true
    }

    fun dismissAllTempPages() {
        stacks.forEach { stack ->
            stack.forEach { it.dispose() }
            stack.clear()
        }
    }

    fun dismissAllTempPagesCreatedByPage(pageId: Int) {
        val index = when (pageId) {
            ManageNavigator.PAGE_ID_MANAGE_MANAGE -> 0
            ManageNavigator.PAGE_ID_MANAGE_SETTING -> 1
            ManageNavigator.PAGE_ID_MANAGE_INSTALL -> 2
            ManageNavigator.PAGE_ID_MANAGE_MOD -> 3
            ManageNavigator.PAGE_ID_MANAGE_WORLD -> 4
            else -> return
        }
        val stack = stacks[index]
        stack.forEach { it.dispose() }
        stack.clear()
    }

    fun onBackPressed(): Boolean = popCurrentTemp()

    @Composable
    fun Content() {
        val tab = shellController.selectedIndex
        val stack = stacks[tab]
        val route = stack.lastOrNull()
        ManageShellScreen(controller = shellController) {
            if (route != null) {
                route.Content()
            } else {
                when (tab) {
                    0 -> ManagePageScreen(controller = managePageController())
                    1 -> VersionSettingsScreen(controller = versionSettingsController())
                    2 -> InstallerListScreen(controller = installerListController())
                    3 -> ModListScreen(controller = modListController())
                    else -> WorldListScreen(controller = worldListController())
                }
            }
        }
    }

    fun onDestroy() {
        dismissAllTempPages()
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
    internal var host: ManageUIHost? = null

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

/**
 * Compose manage tab: five top tabs, Compose root pages and a Compose route
 * stack for world info, datapacks, exports, updates, installers and modpack
 * update flows.
 */
class ManageUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: ManageUIHost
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
        ManageUIHost(context)
    )

    private var currentVersion: Profile.ProfileVersion? = null

    @JvmField
    var preferredVersionName: String? = null

    init {
        ManageNavigator.host = host
        host.onVersionsRefreshed = { checkSelectedVersion() }
    }

    override fun onStart() {
        super.onStart()
        val profile = getProfile() ?: return
        val version = getVersion() ?: return
        val repository = profile.repository
        if (!repository.isLoaded || !repository.hasVersion(version)) {
            Schedulers.androidUIThread().execute {
                if (isShowing()) {
                    H2CO3MainActivity.getInstance().cleanItemChecked()
                    H2CO3MainActivity.getInstance().setNavigationItemChecked(MainShellTab.HOME)
                    H2CO3MainActivity.getInstance().uiManager.switchUI(
                        H2CO3MainActivity.getInstance().uiManager.mainUI
                    )
                }
            }
            return
        }
        loadVersion(version, profile)
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onBackPressed() {
        if (!host.onBackPressed()) {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        host.onResume()
    }

    override fun onDestroy() {
        if (ManageNavigator.host === host) {
            ManageNavigator.host = null
        }
        host.onDestroy()
        super.onDestroy()
    }

    private fun checkSelectedVersion() {
        Schedulers.androidUIThread().execute {
            val selected = currentVersion ?: return@execute
            val profile = selected.profile
            val repository = profile.repository
            if (!repository.hasVersion(selected.version)) {
                val preferred = preferredVersionName
                if (preferred != null) {
                    loadVersion(preferred, profile)
                } else if (isShowing()) {
                    H2CO3MainActivity.getInstance().cleanItemChecked()
                    H2CO3MainActivity.getInstance().setNavigationItemChecked(MainShellTab.HOME)
                }
            }
        }
    }

    fun setVersion(version: String?, profile: Profile?) {
        currentVersion = Profile.ProfileVersion(profile, version)
    }

    fun loadVersion(version: String?, profile: Profile?) {
        val previousProfile = getProfile()
        if (currentVersion != null && previousProfile != null &&
            (!previousProfile.repository.isLoaded || !previousProfile.repository.hasVersion(version))
        ) {
            Schedulers.androidUIThread().execute {
                if (isShowing()) {
                    H2CO3MainActivity.getInstance().cleanItemChecked()
                    H2CO3MainActivity.getInstance().setNavigationItemChecked(MainShellTab.HOME)
                }
            }
            return
        }

        setVersion(version, profile)
        preferredVersionName = version

        host.dismissAllTempPages()
        host.loadVersion(profile, version)
    }

    fun getProfile(): Profile? = currentVersion?.profile

    fun getVersion(): String? = currentVersion?.version
}
