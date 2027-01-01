package org.koishi.launcher.h2co3.ui

import android.app.Activity
import org.koishi.launcher.h2co3.H2CO3LauncherApplication
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.controller.ControllerNoticeDialogScreen
import org.koishi.launcher.h2co3.setting.ControllerDialogs
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose implementation of [ControllerDialogs.Handler], preserving the
 * upgrade / incompatibility alert behavior.
 */
class ControllerDialogsHandler : ControllerDialogs.Handler {

    override fun showUpgradeDialog(name: String, controllerId: String) {
        Schedulers.androidUIThread().execute {
            val activity = H2CO3LauncherApplication.getCurrentActivity() ?: return@execute
            showNotice(activity) { context ->
                Notice(
                    title = context.getString(UiKitR.string.dialog_info),
                    message = String.format(context.getString(R.string.control_upgrade), name),
                    positiveText = context.getString(UiKitR.string.dialog_positive),
                    negativeText = context.getString(UiKitR.string.dialog_negative),
                    onPositive = {
                        Controllers.findControllerById(controllerId).upgrade()
                    }
                )
            }
        }
    }

    override fun showIncompatibleDialog(name: String) {
        Schedulers.androidUIThread().execute {
            val activity = H2CO3LauncherApplication.getCurrentActivity() ?: return@execute
            showNotice(activity) { context ->
                Notice(
                    title = context.getString(UiKitR.string.dialog_alert),
                    message = String.format(context.getString(R.string.control_incompatible), name),
                    positiveText = null,
                    negativeText = context.getString(UiKitR.string.dialog_negative),
                    onPositive = {}
                )
            }
        }
    }

    private data class Notice(
        val title: String,
        val message: String,
        val positiveText: String?,
        val negativeText: String?,
        val onPositive: () -> Unit
    )

    private fun showNotice(activity: Activity, build: (Activity) -> Notice) {
        val notice = build(activity)
        val dialog = H2CO3LauncherDialog(activity)
        dialog.setCancelable(false)
        dialog.setContentView(
            ComposePage.createDialogView(dialog) {
                ControllerNoticeDialogScreen(
                    title = notice.title,
                    message = notice.message,
                    positiveText = notice.positiveText,
                    negativeText = notice.negativeText,
                    onPositive = {
                        dialog.dismiss()
                        notice.onPositive()
                    },
                    onCancel = { dialog.dismiss() }
                )
            }
        )
        dialog.show()
    }
}
