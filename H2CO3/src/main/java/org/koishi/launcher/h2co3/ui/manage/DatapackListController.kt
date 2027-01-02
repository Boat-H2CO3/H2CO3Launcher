package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3core.mod.Datapack
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.StringUtils
import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.CompletableFuture

/**
 * Compose datapack list state and actions. Directory scanning and pack
 * activation/deletion keep using [Datapack] exactly like the legacy page;
 * file picking and dialogs stay behind [DatapackListHost].
 */
class DatapackListController(
    private val host: DatapackListHost,
    val worldDir: Path
) {
    private val datapack = Datapack(worldDir.resolve("datapacks"))

    var loading by mutableStateOf(true)
        private set
    var items by mutableStateOf<List<DatapackRow>>(emptyList())
        private set

    private var generation = 0
    private var disposed = false

    fun refresh() {
        if (disposed) return
        val generation = ++this.generation
        loading = true
        items = items.map { it.copy(selected = false) }
        CompletableFuture.runAsync {
            datapack.loadFromDir()
            Schedulers.androidUIThread().execute {
                if (disposed || generation != this.generation) return@execute
                items = datapack.getInfo().map { pack ->
                    DatapackRow(
                        pack = pack,
                        title = pack.getId(),
                        subtitle = StringUtils.parseColorEscapes(pack.getDescription().toString()),
                        active = pack.isActive(),
                        selected = false
                    )
                }
                loading = false
                System.gc()
            }
        }
    }

    fun toggleSelected(row: DatapackRow) {
        if (disposed) return
        items = items.map { current ->
            if (current.pack === row.pack) current.copy(selected = !current.selected) else current
        }
    }

    fun setActive(row: DatapackRow, active: Boolean) {
        if (disposed) return
        row.pack.setActive(active)
        items = items.map { current ->
            if (current.pack === row.pack) current.copy(active = row.pack.isActive()) else current
        }
    }

    fun requestRemove() {
        if (disposed) return
        host.confirmRemove(Runnable { removeSelected() })
    }

    private fun removeSelected() {
        if (disposed) return
        val selected = items.filter { it.selected }.map { it.pack }
        if (selected.isEmpty()) return
        val deleted = HashSet<Datapack.Pack>()
        for (pack in selected) {
            try {
                datapack.deletePack(pack)
                deleted.add(pack)
            } catch (e: IOException) {
                // Fail to remove mods if the game is running or the datapack is absent.
                Logging.LOG.warning("Failed to delete datapack $pack")
            }
        }
        items = items
            .filter { it.pack !in deleted }
            .map { it.copy(selected = false) }
    }

    fun enableSelected() {
        if (disposed) return
        setSelectedActive(true)
    }

    fun disableSelected() {
        if (disposed) return
        setSelectedActive(false)
    }

    private fun setSelectedActive(active: Boolean) {
        val selected = items.filter { it.selected }.map { it.pack }
        selected.forEach { it.setActive(active) }
        if (selected.isNotEmpty()) {
            items = items.map { current ->
                if (current.pack in selected) current.copy(active = current.pack.isActive()) else current
            }
        }
    }

    fun add() {
        if (disposed) return
        host.addDatapacks(worldDir, Runnable { if (!disposed) refresh() })
    }

    fun dispose() {
        disposed = true
        generation++
    }
}
