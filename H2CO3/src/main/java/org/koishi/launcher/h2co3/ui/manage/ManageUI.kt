package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import org.koishi.launcher.h2co3.activity.H2CO3MainActivity
import org.koishi.launcher.h2co3.main.MainShellTab
import org.koishi.launcher.h2co3.manage.ManageShellController
import org.koishi.launcher.h2co3.manage.ManageShellScreen
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.util.WeakListenerHolder
import org.koishi.launcher.h2co3core.event.EventBus
import org.koishi.launcher.h2co3core.event.EventPriority
import org.koishi.launcher.h2co3core.event.RefreshedVersionsEvent
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonUI
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.util.function.Consumer

private class ManageUIHost(
    private val context: Context
) {
    val container = H2CO3LauncherUILayout(context)
    var pageManager: ManagePageManager? = null
        private set
    var onVersionsRefreshed: () -> Unit = {}

    val shellController = ManageShellController { index ->
        switchTab(index)
    }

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

    fun initPages() {
        pageManager = ManagePageManager(
            context,
            container,
            ManagePageManager.PAGE_ID_MANAGE_MANAGE,
            null
        )
    }

    private fun switchTab(index: Int) {
        val manager = pageManager ?: return
        when (index) {
            1 -> manager.switchPage(ManagePageManager.PAGE_ID_MANAGE_SETTING)
            2 -> manager.switchPage(ManagePageManager.PAGE_ID_MANAGE_INSTALL)
            3 -> manager.switchPage(ManagePageManager.PAGE_ID_MANAGE_MOD)
            4 -> manager.switchPage(ManagePageManager.PAGE_ID_MANAGE_WORLD)
            else -> manager.switchPage(ManagePageManager.PAGE_ID_MANAGE_MANAGE)
        }
    }

    fun onBackPressed(): Boolean {
        val manager = pageManager ?: return false
        if (manager.canReturn()) {
            manager.dismissCurrentTempPage()
            return true
        }
        return false
    }
}

/**
 * Compose shell for the manage tab: five top tabs and the legacy page manager
 * container hosting the Compose manage pages and temp pages.
 */
class ManageUI private constructor(
    context: Context,
    parent: H2CO3LauncherUILayout,
    private val host: ManageUIHost
) : H2CO3LauncherCommonUI(
    context,
    parent,
    ComposePage.createView(context) {
        ManageShellScreen(
            controller = host.shellController,
            containerView = host.container
        )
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
        host.initPages()
        host.onVersionsRefreshed = { checkSelectedVersion() }
    }

    override fun onStart() {
        super.onStart()
        val profile = getProfile() ?: return
        val version = getVersion() ?: return
        val repository = profile.repository
        // If we jumped to the game list page and deleted this version
        // and back to this page, we should return to main page.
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

    override fun onPause() {
        super.onPause()
        host.pageManager?.onPause()
    }

    override fun onResume() {
        super.onResume()
        host.pageManager?.onResume()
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
        // If we jumped to the game list page and deleted this version
        // and back to this page, we should return to main page.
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

        host.pageManager?.dismissAllTempPages()
        host.pageManager?.loadVersion(profile, version)
    }

    fun getProfile(): Profile? = currentVersion?.profile

    fun getVersion(): String? = currentVersion?.version

    interface VersionLoadable {
        fun loadVersion(profile: Profile?, version: String?)
    }
}
