package org.koishi.launcher.h2co3.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.download.fabric.FabricAPIInstallTask
import org.koishi.launcher.h2co3core.download.fabric.FabricInstallTask
import org.koishi.launcher.h2co3core.download.forge.ForgeNewInstallTask
import org.koishi.launcher.h2co3core.download.forge.ForgeOldInstallTask
import org.koishi.launcher.h2co3core.download.game.GameAssetDownloadTask
import org.koishi.launcher.h2co3core.download.game.GameInstallTask
import org.koishi.launcher.h2co3core.download.liteloader.LiteLoaderInstallTask
import org.koishi.launcher.h2co3core.download.neoforge.NeoForgeInstallTask
import org.koishi.launcher.h2co3core.download.neoforge.NeoForgeOldInstallTask
import org.koishi.launcher.h2co3core.download.optifine.OptiFineInstallTask
import org.koishi.launcher.h2co3core.mod.MinecraftInstanceTask
import org.koishi.launcher.h2co3core.mod.ModpackInstallTask
import org.koishi.launcher.h2co3core.mod.ModpackUpdateTask
import org.koishi.launcher.h2co3core.mod.curse.CurseCompletionTask
import org.koishi.launcher.h2co3core.mod.curse.CurseInstallTask
import org.koishi.launcher.h2co3core.mod.mcbbs.McbbsModpackCompletionTask
import org.koishi.launcher.h2co3core.mod.mcbbs.McbbsModpackExportTask
import org.koishi.launcher.h2co3core.mod.modrinth.ModrinthCompletionTask
import org.koishi.launcher.h2co3core.mod.modrinth.ModrinthInstallTask
import org.koishi.launcher.h2co3core.mod.multimc.MultiMCModpackExportTask
import org.koishi.launcher.h2co3core.mod.multimc.MultiMCModpackInstallTask
import org.koishi.launcher.h2co3core.mod.server.ServerModpackCompletionTask
import org.koishi.launcher.h2co3core.mod.server.ServerModpackExportTask
import org.koishi.launcher.h2co3core.mod.server.ServerModpackLocalInstallTask
import org.koishi.launcher.h2co3core.task.FetchTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3core.task.TaskListener
import org.koishi.launcher.h2co3core.util.Lang
import java.util.function.Consumer

/**
 * Host bridge for TaskDialog-level actions: task cancellation and closing the
 * dialog window itself.
 */
interface TaskMonitorHost {
    fun cancelTasks()
    fun dismissDialog()
}

enum class TaskStageStatus {
    PENDING,
    RUNNING,
    SUCCEEDED,
    FAILED
}

data class TaskStageItem(
    val stage: String,
    val message: String,
    val status: TaskStageStatus = TaskStageStatus.PENDING,
    val count: Int = 0,
    val total: Int = 0
) {
    val displayText: String
        get() = if (total > 0) "$message - $count/$total" else message
}

data class ActiveTaskItem(
    val id: Long,
    val task: Task<*>,
    val name: String?
)

/**
 * State and task-listener plumbing for the shared task progress dialog.
 * Stage progress and active task rows are exposed as Compose state; per-task
 * progress/message properties are observed directly by the screen.
 */
class TaskMonitorController(
    private val host: TaskMonitorHost
) {
    var title by mutableStateOf("")
    var speedText by mutableStateOf(AppEnv.getString("app_name"))
        private set
    var stages by mutableStateOf<List<TaskStageItem>>(emptyList())
        private set
    var activeTasks by mutableStateOf<List<ActiveTaskItem>>(emptyList())
        private set

    private var disposed = false
    private var nextActiveTaskId = 0L

    private val speedEventHandler = Consumer<FetchTask.SpeedEvent> { speedEvent ->
        var speed = speedEvent.speed.toDouble()
        var unit = "B/s"
        if (speed > 1024) {
            speed /= 1024
            unit = "KB/s"
        }
        if (speed > 1024) {
            speed /= 1024
            unit = "MB/s"
        }
        val finalSpeed = speed
        val finalUnit = unit
        Schedulers.androidUIThread().execute {
            if (!disposed) {
                speedText = String.format("%.1f %s", finalSpeed, finalUnit)
            }
        }
    }

    init {
        FetchTask.speedEvent
            .channel(FetchTask.SpeedEvent::class.java)
            .registerWeak(speedEventHandler)
    }

    fun attachExecutor(executor: TaskExecutor, autoClose: Boolean) {
        if (disposed) return
        if (autoClose) {
            executor.addTaskListener(object : TaskListener() {
                override fun onStop(success: Boolean, executor: TaskExecutor) {
                    Schedulers.androidUIThread().execute {
                        if (!disposed) {
                            host.dismissDialog()
                        }
                    }
                }
            })
        }
        setupTaskList(executor)
    }

    fun cancel() {
        host.cancelTasks()
    }

    fun dispose() {
        disposed = true
        stages = emptyList()
        activeTasks = emptyList()
    }

    private fun setupTaskList(executor: TaskExecutor) {
        setupTaskListPane(executor)
        setupStagePane(executor)
    }

    private fun setupTaskListPane(executor: TaskExecutor) {
        executor.addTaskListener(object : TaskListener() {
            override fun onRunning(task: Task<*>) {
                if (!task.significance.shouldShow() || task.name == null) return
                Schedulers.androidUIThread().execute {
                    if (!disposed) {
                        addTask(task)
                    }
                }
            }

            override fun onFinished(task: Task<*>) {
                Schedulers.androidUIThread().execute {
                    if (!disposed) {
                        removeTask(task)
                    }
                }
            }

            override fun onFailed(task: Task<*>, throwable: Throwable) {
                Schedulers.androidUIThread().execute {
                    if (!disposed) {
                        removeTask(task)
                    }
                }
            }
        })
    }

    private fun setupStagePane(executor: TaskExecutor) {
        val initialStages = Lang.removingDuplicates(executor.stages)
        executor.addTaskListener(object : TaskListener() {
            override fun onStart() {
                Schedulers.androidUIThread().execute {
                    if (disposed) return@execute
                    stages = initialStages.map { stage ->
                        TaskStageItem(stage = stage, message = getStageMessage(stage))
                    }
                }
            }

            override fun onReady(task: Task<*>) {
                val stage = task.stage ?: return
                updateStage(stage) { item ->
                    if (item.status == TaskStageStatus.PENDING) {
                        item.copy(status = TaskStageStatus.RUNNING)
                    } else {
                        item
                    }
                }
            }

            override fun onRunning(task: Task<*>) {
                if (!task.significance.shouldShow() || task.name == null) return
                val name = getTaskName(task)
                if (name != null) {
                    task.setName(name)
                    Schedulers.androidUIThread().execute {
                        if (disposed) return@execute
                        activeTasks = activeTasks.map {
                            if (it.task === task) it.copy(name = task.name) else it
                        }
                    }
                }
            }

            override fun onFinished(task: Task<*>) {
                val stage = task.stage ?: return
                updateStage(stage) { it.copy(status = TaskStageStatus.SUCCEEDED) }
            }

            override fun onFailed(task: Task<*>, throwable: Throwable) {
                val stage = task.stage ?: return
                updateStage(stage) { it.copy(status = TaskStageStatus.FAILED) }
            }

            override fun onPropertiesUpdate(task: Task<*>) {
                if (task is Task.CountTask) {
                    val countStage = task.countStage
                    Schedulers.androidUIThread().execute {
                        if (disposed) return@execute
                        updateStageOnUi(countStage) { it.copy(count = it.count + 1) }
                    }
                    return
                }
                val stage = task.stage ?: return
                val total = (task.properties["total"] as? Number)?.toInt() ?: 0
                updateStage(stage) { it.copy(total = total) }
            }
        })
    }

    private fun addTask(task: Task<*>) {
        if (activeTasks.any { it.task === task }) return
        activeTasks = activeTasks + ActiveTaskItem(id = nextActiveTaskId++, task = task, name = task.name)
    }

    private fun removeTask(task: Task<*>) {
        activeTasks = activeTasks.filterNot { it.task === task }
    }

    private fun updateStage(stage: String, transform: (TaskStageItem) -> TaskStageItem) {
        Schedulers.androidUIThread().execute {
            if (!disposed) {
                updateStageOnUi(stage, transform)
            }
        }
    }

    private fun updateStageOnUi(stage: String, transform: (TaskStageItem) -> TaskStageItem) {
        val index = stages.indexOfFirst { it.stage == stage }
        if (index == -1) return
        val updated = stages.toMutableList()
        updated[index] = transform(updated[index])
        stages = updated
    }

    private fun getStageMessage(stage: String): String {
        val stageKey = stage.substringBefore(':', stage)
        val stageValue = stage.substringAfter(':', "")
        return when (stageKey) {
            "h2co3.modpack" -> AppEnv.getString("install_modpack")
            "h2co3.modpack.download" -> AppEnv.getString("launch_state_modpack")
            "h2co3.install.assets" -> AppEnv.getString("assets_download")
            "h2co3.install.game" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_game") + " " + stageValue
            )
            "h2co3.install.forge" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_forge") + " " + stageValue
            )
            "h2co3.install.neoforge" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_neoforge") + " " + stageValue
            )
            "h2co3.install.liteloader" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_liteloader") + " " + stageValue
            )
            "h2co3.install.optifine" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_optifine") + " " + stageValue
            )
            "h2co3.install.fabric" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_fabric") + " " + stageValue
            )
            "h2co3.install.fabric-api" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_fabric-api") + " " + stageValue
            )
            "h2co3.install.quilt" -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_quilt") + " " + stageValue
            )
            else -> AppEnv.getString(stageKey.replace(".", "_").replace("-", "_"))
        }
    }

    private fun getTaskName(task: Task<*>): String? {
        return when (task) {
            is GameAssetDownloadTask -> AppEnv.getString("assets_download_all")
            is GameInstallTask -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_game")
            )
            is ForgeNewInstallTask, is ForgeOldInstallTask -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_forge")
            )
            is NeoForgeInstallTask, is NeoForgeOldInstallTask -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_neoforge")
            )
            is LiteLoaderInstallTask -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_liteloader")
            )
            is OptiFineInstallTask -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_optifine")
            )
            is FabricInstallTask -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_fabric")
            )
            is FabricAPIInstallTask -> AppEnv.getString(
                "install_installer_install",
                AppEnv.getString("install_installer_fabric_api")
            )
            is CurseCompletionTask,
            is ModrinthCompletionTask,
            is ServerModpackCompletionTask,
            is McbbsModpackCompletionTask -> AppEnv.getString("modpack_completion")
            is ModpackInstallTask<*> -> AppEnv.getString("modpack_installing")
            is ModpackUpdateTask -> AppEnv.getString("modpack_update")
            is CurseInstallTask -> AppEnv.getString(
                "modpack_install",
                AppEnv.getString("modpack_type_curse")
            )
            is MultiMCModpackInstallTask -> AppEnv.getString(
                "modpack_install",
                AppEnv.getString("modpack_type_multimc")
            )
            is ModrinthInstallTask -> AppEnv.getString(
                "modpack_install",
                AppEnv.getString("modpack_type_modrinth")
            )
            is ServerModpackLocalInstallTask -> AppEnv.getString(
                "modpack_install",
                AppEnv.getString("modpack_type_server")
            )
            is McbbsModpackExportTask,
            is MultiMCModpackExportTask,
            is ServerModpackExportTask -> AppEnv.getString("modpack_export")
            is MinecraftInstanceTask<*> -> AppEnv.getString("modpack_scan")
            else -> null
        }
    }
}
