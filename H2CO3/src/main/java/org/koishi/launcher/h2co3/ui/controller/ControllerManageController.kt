package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.Logging
import java.io.IOException
import java.util.logging.Level

/**
 * App-side actions and dialogs for the controller manage page. File import,
 * info dialogs, legacy temp pages, sharing and the edit activity stay in the
 * application shell.
 */
interface ControllerManageHost {
    fun importController(onLoaded: (Controller) -> Unit)

    fun createController(onCreated: (Controller) -> Unit)

    fun openRepository()

    fun uploadController(controller: Controller)

    fun shareController(controller: Controller)

    fun editControllerInfo(controller: Controller, onUpdated: (Controller) -> Unit)

    fun editController(controller: Controller)

    fun confirmRemove(controller: Controller, onConfirm: () -> Unit)
}

/**
 * State and actions for the controller list/manage home page.
 */
class ControllerManageController(
    private val host: ControllerManageHost
) {
    var controllers by mutableStateOf<List<Controller>>(emptyList())
        private set

    var selected by mutableStateOf<Controller?>(null)
        private set

    private var initialized = false
    private val listListener = InvalidationListener { refreshControllers() }

    fun loadIfNeeded() {
        if (initialized) return
        initialized = true
        Controllers.addCallback {
            val list = Controllers.getControllers()
            list.addListener(listListener)
            selected = if (!Controllers.controllersProperty().isEmpty) {
                Controllers.controllersProperty()[0]
            } else {
                Controllers.DEFAULT_CONTROLLER
            }
            refreshControllers()
        }
    }

    private fun refreshControllers() {
        val list = Controllers.getControllers()
        controllers = list.toList()
        val current = selected
        selected = when {
            list.isEmpty() -> null
            current != null && list.contains(current) -> current
            else -> list[0]
        }
    }

    fun selectController(controller: Controller) {
        selected = controller
    }

    fun addController(controller: Controller) {
        Schedulers.androidUIThread().execute {
            Controllers.addController(controller)
            refreshControllers()
            selected = controller
        }
    }

    fun removeController(controller: Controller) {
        Schedulers.androidUIThread().execute {
            Controllers.removeControllers(controller)
            refreshControllers()
            if (controller === selected) {
                selected = null
            }
        }
    }

    fun changeControllerInfo(old: Controller, newValue: Controller) {
        old.setName(newValue.getName())
        old.setVersion(newValue.getVersion())
        old.setVersionCode(newValue.getVersionCode())
        old.setAuthor(newValue.getAuthor())
        old.setDescription(newValue.getDescription())

        if (old.getId() != newValue.getId()) {
            try {
                old.changeId(newValue.getId())
            } catch (e: IOException) {
                Logging.LOG.log(Level.SEVERE, "Failed to change controller id!", e.message)
            }
        }

        old.saveToDisk()
        refreshControllers()
    }

    fun importController() {
        host.importController { controller -> addController(controller) }
    }

    fun createController() {
        host.createController { controller -> addController(controller) }
    }

    fun openRepository() {
        host.openRepository()
    }

    fun uploadSelected() {
        selected?.let(host::uploadController)
    }

    fun shareSelected() {
        selected?.let(host::shareController)
    }

    fun editSelectedInfo() {
        val selectedItem = selected ?: return
        host.editControllerInfo(selectedItem) { updated ->
            changeControllerInfo(selectedItem, updated)
        }
    }

    fun editSelectedController() {
        selected?.let(host::editController)
    }

    fun confirmRemove(controller: Controller) {
        host.confirmRemove(controller) {
            removeController(controller)
        }
    }

    fun getSelectedController(): Controller? = selected

    fun setSelectedController(controller: Controller?) {
        selected = controller
    }
}
