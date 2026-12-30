package org.koishi.launcher.h2co3.ui.main

import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ListView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.feature.main.R as FeatureMainR
import org.koishi.launcher.h2co3.game.JarExecutorHelper
import org.koishi.launcher.h2co3.main.MainHost
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.ui.account.AccountListAdapter
import org.koishi.launcher.h2co3.ui.account.AccountListItem
import org.koishi.launcher.h2co3.ui.account.AddAuthlibInjectorServerDialog
import org.koishi.launcher.h2co3.ui.account.CreateAccountDialog
import org.koishi.launcher.h2co3.ui.account.ServerListAdapter
import org.koishi.launcher.h2co3.ui.version.AddProfileDialog
import org.koishi.launcher.h2co3.ui.version.ProfileListAdapter
import org.koishi.launcher.h2co3.ui.version.VersionList
import org.koishi.launcher.h2co3.ui.version.Versions
import org.koishi.launcher.h2co3core.fakefx.collections.ObservableListBase
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge
import org.koishi.launcher.h2co3launcher.plugins.DriverPlugin
import org.koishi.launcher.h2co3launcher.plugins.RendererPlugin
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherButton
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherEditText
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherProgressBar
import org.koishi.launcher.h2co3library.component.view.H2CO3RecyclerView

/**
 * App-side [MainHost]: keeps the legacy account/version selection dialogs,
 * game launch, and Jar runner working while the main screen itself is Compose.
 */
class LegacyMainHost(private val activity: BaseActivity) : MainHost {

    private var initialized = false
    private var accountDialogView: View? = null
    private var versionDialogView: View? = null
    private var accountDialogBuilder: MaterialAlertDialogBuilder? = null
    private var versionDialogBuilder: MaterialAlertDialogBuilder? = null
    private var accountListView: ListView? = null
    private var accountListAdapter: AccountListAdapter? = null
    private var profileListView: H2CO3RecyclerView? = null
    private var versionList: VersionList? = null

    fun initialize() {
        runOnMain { ensureInitializedOnMain() }
    }

    private fun ensureInitializedOnMain() {
        if (initialized) return
        initialized = true

        val inflater = LayoutInflater.from(activity)
        val accountView = inflater.inflate(R.layout.main_dialog_account, null)
        val versionView = inflater.inflate(R.layout.page_version_list, null)
        accountDialogView = accountView
        versionDialogView = versionView

        val offline = accountView.findViewById<View>(R.id.offline)
        val microsoft = accountView.findViewById<View>(R.id.microsoft)
        val addLoginServer = accountView.findViewById<View>(R.id.add_login_server)
        offline.setOnClickListener {
            CreateAccountDialog(activity, Accounts.FACTORY_OFFLINE).createDialog()
        }
        microsoft.setOnClickListener {
            CreateAccountDialog(activity, Accounts.FACTORY_MICROSOFT).createDialog()
        }
        addLoginServer.setOnClickListener {
            AddAuthlibInjectorServerDialog(activity).dialog.show()
        }
        val serverListView = accountView.findViewById<ListView>(R.id.server_list)
        serverListView.setAdapter(ServerListAdapter(activity))
        accountListView = accountView.findViewById(R.id.list)
        accountDialogBuilder = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.account)
            .setView(accountView)

        val refresh = versionView.findViewById<H2CO3LauncherButton>(R.id.refresh)
        val newProfile = versionView.findViewById<H2CO3LauncherButton>(R.id.new_profile)
        profileListView = versionView.findViewById(R.id.profile_list)
        val progressBar = versionView.findViewById<H2CO3LauncherProgressBar>(R.id.progress)
        val versionListView = versionView.findViewById<H2CO3RecyclerView>(R.id.version_list)
        refreshProfileOnMain()
        val list = VersionList(activity, versionListView, refresh, progressBar)
        versionList = list
        refresh.setOnClickListener { list.refreshList() }
        newProfile.setOnClickListener { AddProfileDialog(activity).createDialog() }
        versionDialogBuilder = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.version)
            .setView(versionView)
    }

    fun refreshAccountList() {
        runOnMain {
            ensureInitializedOnMain()
            val listView = accountListView ?: return@runOnMain
            val adapter = accountListAdapter
            if (adapter == null) {
                val list = object : ObservableListBase<AccountListItem>() {
                    override fun get(index: Int): AccountListItem {
                        return AccountListItem(activity, Accounts.getAccounts().get(index))
                    }

                    override val size: Int
                        get() = Accounts.getAccounts().size
                }
                val newAdapter = AccountListAdapter(activity, list)
                accountListAdapter = newAdapter
                listView.setAdapter(newAdapter)
            } else {
                adapter.notifyDataSetChanged()
            }
        }
    }

    fun refreshProfile() {
        runOnMain {
            ensureInitializedOnMain()
            refreshProfileOnMain()
        }
    }

    private fun refreshProfileOnMain() {
        val adapter = ProfileListAdapter(activity, Profiles.getProfiles())
        profileListView?.layoutManager = LinearLayoutManager(activity)
        profileListView?.adapter = adapter
    }

    override fun showAccountDialog() {
        runOnMain {
            ensureInitializedOnMain()
            val builder = accountDialogBuilder ?: return@runOnMain
            val view = accountDialogView ?: return@runOnMain
            showDialog(builder.create(), view)
        }
    }

    override fun showVersionDialog() {
        runOnMain {
            ensureInitializedOnMain()
            val builder = versionDialogBuilder ?: return@runOnMain
            val view = versionDialogView ?: return@runOnMain
            showDialog(builder.create(), view)
        }
    }

    override fun launchGame() {
        if (!Controllers.isInitialized()) return
        val profile = Profiles.getSelectedProfile() ?: return
        val setting = profile.getVersionSetting(profile.getSelectedVersion())
        RendererPlugin.rendererList.forEach { renderer ->
            if (renderer.des == setting.customRenderer) {
                RendererPlugin.selected = renderer
            }
        }
        DriverPlugin.driverList.forEach { driver ->
            if (driver.driver == setting.driver) {
                DriverPlugin.selected = driver
            }
        }
        H2CO3LauncherBridge.BACKEND_IS_H2CO3 = true
        Versions.launch(activity, profile)
    }

    override fun startJarExecutor() {
        JarExecutorHelper.start(activity, activity)
    }

    override fun showJarExecuteDialog() {
        runOnMain {
            val dialogView = LayoutInflater.from(activity).inflate(R.layout.edit_text, null)
            val edit = dialogView.findViewById<H2CO3LauncherEditText>(android.R.id.text1)
            edit.hint = "-jar xxx"
            edit.setLines(1)
            edit.setMaxLines(1)
            MaterialAlertDialogBuilder(activity)
                .setTitle(FeatureMainR.string.jar_execute_custom_args)
                .setView(dialogView)
                .setPositiveButton(UiKitR.string.dialog_positive) { _, _ ->
                    JarExecutorHelper.exec(
                        activity,
                        null,
                        JarExecutorHelper.getJava(null),
                        edit.text.toString()
                    )
                }
                .setNegativeButton(UiKitR.string.dialog_negative, null)
                .create()
                .show()
        }
    }

    private fun showDialog(dialog: AlertDialog, view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        val window = dialog.window ?: return
        val layoutParams = window.attributes
        layoutParams.width = WindowManager.LayoutParams.WRAP_CONTENT
        layoutParams.height = WindowManager.LayoutParams.MATCH_PARENT
        window.attributes = layoutParams
        dialog.show()
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            activity.runOnUiThread { block() }
        }
    }
}
