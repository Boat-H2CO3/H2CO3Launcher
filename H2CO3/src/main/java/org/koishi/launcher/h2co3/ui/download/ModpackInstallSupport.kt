package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import android.text.Html
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.ModpackInstallController
import org.koishi.launcher.h2co3.download.ModpackInstallHost
import org.koishi.launcher.h2co3.download.ModpackInstallSource
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.manage.ManagePageManager
import org.koishi.launcher.h2co3core.mod.Modpack
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.nio.charset.Charset

internal class ModpackInstallDeps(
    val controller: ModpackInstallController
)

private class ModpackInstallPageHost(
    private val context: Context,
    private val updateVersion: String?
) : ModpackInstallHost {

    override fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    override fun showAlert(title: String, message: String, onDismiss: (() -> Unit)?) {
        val builder = H2CO3LauncherAlertDialog.Builder(context)
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
        builder.setCancelable(false)
        builder.setTitle(title)
        builder.setMessage(message)
        builder.setNegativeButton(context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive)) {
            onDismiss?.invoke()
        }
        builder.create().show()
    }

    override fun confirmInstall(title: String, message: String, onConfirm: () -> Unit) {
        val dialog = H2CO3LauncherAlertDialog(context)
        dialog.setTitle(title)
        dialog.setMessage(message)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setPositiveButton(
            context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive)
        ) {
            onConfirm()
        }
        dialog.setNegativeButton(
            context.getString(org.koishi.launcher.h2co3library.R.string.dialog_negative)
        ) {
        }
        dialog.show()
    }

    override fun showDescription(title: String, descriptionHtml: String) {
        val builder = H2CO3LauncherAlertDialog.Builder(context)
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
        builder.setCancelable(false)
        builder.setTitle(title)
        builder.setMessage(Html.fromHtml(descriptionHtml, 0))
        builder.setNegativeButton(context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive)) {
        }
        builder.create().show()
    }

    override fun installManuallyCreated(
        profile: Profile,
        file: File,
        name: String,
        charset: Charset,
        update: Boolean
    ) {
        val task = ModpackInstaller.getModpackInstallTask(profile, file, name, charset)
        if (task != null) {
            ModpackInstaller.installModpack(context, task, update)
        }
    }

    override fun installLocal(
        profile: Profile,
        updateVersion: String?,
        file: File,
        modpack: Modpack,
        name: String,
        update: Boolean
    ) {
        val task = if (updateVersion == null) {
            ModpackInstaller.getModpackInstallTask(context, profile, file, modpack, name)
        } else {
            ModpackInstaller.getModpackInstallTask(context, profile, updateVersion, file, modpack, name)
        }
        if (task != null) {
            ModpackInstaller.installModpack(context, task, update)
        }
    }

    override fun installRemote(
        profile: Profile,
        updateVersion: String?,
        manifest: ServerModpackManifest,
        modpack: Modpack,
        name: String,
        update: Boolean
    ) {
        val task = if (updateVersion == null) {
            ModpackInstaller.getModpackInstallTask(context, profile, manifest, modpack, name)
        } else {
            ModpackInstaller.getModpackInstallTask(
                context,
                profile,
                updateVersion,
                null,
                manifest,
                modpack,
                name
            )
        }
        if (task != null) {
            ModpackInstaller.installModpack(context, task, update)
        }
    }

    override fun dismiss() {
        if (updateVersion == null) {
            DownloadPageManager.instance?.dismissCurrentTempPage()
        } else {
            ManagePageManager.instance?.dismissCurrentTempPage()
        }
    }
}

internal fun createModpackInstallDeps(
    context: Context,
    parent: H2CO3LauncherUILayout,
    profile: Profile,
    updateVersion: String?,
    source: ModpackInstallSource
): ModpackInstallDeps {
    val host = ModpackInstallPageHost(context, updateVersion)
    val controller = ModpackInstallController(host, profile, updateVersion, source)
    return ModpackInstallDeps(controller)
}
