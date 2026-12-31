package org.koishi.launcher.h2co3.ui

import android.content.Context
import android.view.WindowManager
import org.koishi.launcher.h2co3.download.TaskDialogScreen
import org.koishi.launcher.h2co3.download.TaskMonitorController
import org.koishi.launcher.h2co3.download.TaskMonitorHost
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Compose replacement for the shared task progress dialog.
 *
 * Stage list, active task progress list and speed indicator live in
 * :feature-download; task cancellation and dialog window lifetime stay here.
 */
class TaskDialog(
    context: Context,
    cancel: TaskCancellationAction
) : H2CO3LauncherDialog(context), TaskMonitorHost {

    private lateinit var controller: TaskMonitorController
    private var currentExecutor: TaskExecutor? = null
    private var cancelAction: TaskCancellationAction = cancel

    init {
        setCancelable(false)
        controller = TaskMonitorController(this)
        setContentView(
            ComposePage.createDialogView(this) {
                TaskDialogScreen(controller = controller)
            }
        )
        window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
    }

    override fun setTitle(title: CharSequence?) {
        super.setTitle(title)
        if (::controller.isInitialized) {
            controller.title = title?.toString().orEmpty()
        }
    }

    override fun setTitle(titleId: Int) {
        super.setTitle(titleId)
        if (::controller.isInitialized) {
            controller.title = context.getString(titleId)
        }
    }

    fun setExecutor(executor: TaskExecutor?) {
        setExecutor(executor, true)
    }

    fun setExecutor(executor: TaskExecutor?, autoClose: Boolean) {
        currentExecutor = executor
        if (executor != null) {
            controller.attachExecutor(executor, autoClose)
        }
    }

    fun setCancel(onCancel: TaskCancellationAction) {
        cancelAction = onCancel
    }

    fun createDialog() {
        show()
    }

    override fun dismissDialog() {
        dismiss()
    }

    override fun dismiss() {
        if (::controller.isInitialized) {
            controller.dispose()
        }
        super.dismiss()
    }

    override fun cancelTasks() {
        currentExecutor?.cancel()
        cancelAction.cancellationAction.accept(this)
        dismiss()
    }
}
