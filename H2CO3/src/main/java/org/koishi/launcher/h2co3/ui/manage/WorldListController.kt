package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.game.World
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.StringUtils
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.stream.Collectors

data class WorldRow(
    val world: World,
    val title: String,
    val subtitle: String
)

/**
 * Loads and filters the worlds of the selected version/profile for the
 * Compose world list page. Adding a world and opening info/datapacks/export
 * stay behind [ManageHost].
 */
class WorldListController(
    private val context: Context,
    private val host: ManageHost
) {
    var showAll by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var items by mutableStateOf<List<WorldRow>>(emptyList())
        private set

    private var profile: Profile? = null
    private var version: String? = null
    private var savesDir: Path? = null
    private var gameVersion: String? = null
    private var allWorlds: List<World> = emptyList()
    private var generation = 0
    private var disposed = false

    fun loadVersion(profile: Profile?, version: String?) {
        if (disposed) return
        this.profile = profile
        this.version = version
        if (profile == null || version == null) {
            savesDir = null
            allWorlds = emptyList()
            items = emptyList()
            loading = false
            return
        }
        savesDir = profile.getRepository().getRunDirectory(version).toPath().resolve("saves")
        refresh()
    }

    fun updateShowAll(value: Boolean) {
        if (showAll == value) return
        showAll = value
        rebuildItems()
    }

    fun refresh() {
        if (disposed) return
        val profile = profile
        val version = version
        val savesDir = savesDir
        if (profile == null || version == null || savesDir == null) return

        val generation = ++this.generation
        loading = true
        CompletableFuture.runAsync {
            var error: Throwable? = null
            var result: List<World>? = null
            var gameVersion: String? = null
            try {
                gameVersion = profile.getRepository().getGameVersion(version).orElse(null)
                val stream = World.getWorlds(savesDir)
                try {
                    result = stream.parallel().collect(Collectors.toList())
                } finally {
                    stream.close()
                }
            } catch (t: Throwable) {
                error = t
            }
            val computedGameVersion = gameVersion
            val computedResult = result
            Schedulers.androidUIThread().execute {
                if (disposed || generation != this.generation) return@execute
                if (error == null && computedResult != null) {
                    this.gameVersion = computedGameVersion
                    allWorlds = computedResult
                    rebuildItems()
                }
                loading = false
                System.gc()
            }
        }
    }

    fun add() {
        val savesDir = savesDir ?: return
        host.addWorld(savesDir) {
            if (!disposed) refresh()
        }
    }

    fun showInfo(row: WorldRow) = host.showWorldInfo(row.world)

    fun manageDatapacks(row: WorldRow) = host.manageDatapacks(row.world)

    fun exportWorld(row: WorldRow) = host.exportWorld(row.world)

    fun dispose() {
        disposed = true
        generation++
    }

    private fun rebuildItems() {
        val gameVersion = gameVersion
        items = allWorlds.asSequence()
            .filter { world ->
                showAll || world.getGameVersion() == null || world.getGameVersion() == gameVersion
            }
            .map { world -> toRow(world) }
            .toList()
    }

    private fun toRow(world: World): WorldRow {
        val title = StringUtils.parseColorEscapes(world.getWorldName())
        val version = world.getGameVersion() ?: AppEnv.getString("message_unknown")
        val subtitle = AppEnv.getString(
            "world_description",
            world.getFileName(),
            LocaleUtils.formatDateTime(context, Instant.ofEpochMilli(world.getLastPlayed())),
            version
        )
        return WorldRow(world, title, subtitle)
    }
}
