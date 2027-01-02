package org.koishi.launcher.h2co3.ui.manage

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.steveice10.opennbt.tag.builtin.ByteTag
import com.github.steveice10.opennbt.tag.builtin.CompoundTag
import com.github.steveice10.opennbt.tag.builtin.DoubleTag
import com.github.steveice10.opennbt.tag.builtin.FloatTag
import com.github.steveice10.opennbt.tag.builtin.IntArrayTag
import com.github.steveice10.opennbt.tag.builtin.IntTag
import com.github.steveice10.opennbt.tag.builtin.ListTag
import com.github.steveice10.opennbt.tag.builtin.LongTag
import com.github.steveice10.opennbt.tag.builtin.StringTag
import com.github.steveice10.opennbt.tag.builtin.Tag
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.game.World
import org.koishi.launcher.h2co3core.util.Lang
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.StringUtils
import java.io.IOException
import java.text.DecimalFormat
import java.time.Instant
import java.util.Locale
import java.util.logging.Level

class WorldInfoController(
    private val context: Context,
    val world: World
) {
    private val levelDat: CompoundTag = world.readLevelDat()
    private val dataTag: CompoundTag = levelDat.get("Data")
    private val worldGenSettings: CompoundTag? = dataTag.get("WorldGenSettings")

    var name by mutableStateOf(world.worldName ?: "")
        private set
    var gameVersion by mutableStateOf(world.gameVersion ?: "")
        private set
    var seed by mutableStateOf("")
        private set
    var lastPlayed by mutableStateOf("")
        private set
    var time by mutableStateOf("")
        private set

    var allowCheat by mutableStateOf(false)
        private set
    var allowCheatEditable by mutableStateOf(false)
        private set
    var generateStructure by mutableStateOf(false)
        private set
    var generateStructureEditable by mutableStateOf(false)
        private set

    val difficultyOptions: List<String> = Difficulty.values().map {
        AppEnv.getString("world_info_difficulty_" + it.name.lowercase(Locale.ROOT))
    }
    var difficultyIndex by mutableStateOf(0)
        private set
    var difficultyEditable by mutableStateOf(false)
        private set

    var playerInfoVisible by mutableStateOf(false)
        private set
    var location by mutableStateOf("")
        private set
    var lastDeath by mutableStateOf("")
        private set
    var spawn by mutableStateOf("")
        private set

    val gameTypeOptions: List<String> = GameType.values().map {
        AppEnv.getString("world_info_player_game_type_" + it.name.lowercase(Locale.ROOT))
    }
    var gameTypeIndex by mutableStateOf(0)
        private set
    var gameTypeEditable by mutableStateOf(false)
        private set

    var health by mutableStateOf("")
        private set
    var healthEditable by mutableStateOf(false)
        private set
    var foodLevel by mutableStateOf("")
        private set
    var foodEditable by mutableStateOf(false)
        private set
    var xpLevel by mutableStateOf("")
        private set
    var xpEditable by mutableStateOf(false)
        private set

    private var allowCheatTag: ByteTag? = null
    private var generateStructureTag: ByteTag? = null
    private var difficultyTag: ByteTag? = null
    private var gameTypeTag: IntTag? = null
    private var healthTag: FloatTag? = null
    private var foodLevelTag: IntTag? = null
    private var xpLevelTag: IntTag? = null

    init {
        lastPlayed = LocaleUtils.formatDateTime(context, Instant.ofEpochMilli(world.lastPlayed))

        val seedTag: Tag? = if (worldGenSettings != null) worldGenSettings.get("seed") else dataTag.get("RandomSeed")
        if (seedTag is LongTag) {
            seed = seedTag.value.toString()
        }

        val timeTag: Tag? = dataTag.get("Time")
        if (timeTag is LongTag) {
            val days = timeTag.value / 24000
            time = AppEnv.getString("world_info_time_format", days)
        }

        val cheatTag: Tag? = dataTag.get("allowCommands")
        if (cheatTag is ByteTag) {
            val value = cheatTag.value
            if (value == 0.toByte() || value == 1.toByte()) {
                allowCheatTag = cheatTag
                allowCheatEditable = true
                allowCheat = value == 1.toByte()
            }
        }

        val genTag: Tag? = if (worldGenSettings != null) worldGenSettings.get("generate_features") else dataTag.get("MapFeatures")
        if (genTag is ByteTag) {
            val value = genTag.value
            if (value == 0.toByte() || value == 1.toByte()) {
                generateStructureTag = genTag
                generateStructureEditable = true
                generateStructure = value == 1.toByte()
            }
        }

        val difficultyTag: Tag? = dataTag.get("Difficulty")
        if (difficultyTag is ByteTag) {
            val difficulty = Difficulty.of(difficultyTag.value.toInt())
            if (difficulty != null) {
                this.difficultyTag = difficultyTag
                difficultyIndex = difficulty.position
                difficultyEditable = true
            }
        }

        val playerTag: Tag? = dataTag.get("Player")
        if (playerTag is CompoundTag) {
            playerInfoVisible = true

            val dim = Dimension.of(playerTag.get("Dimension"))
            if (dim != null) {
                val posString = dim.formatPosition(playerTag.get("Pos"))
                if (posString != null) location = posString
            }
            val lastDeathTag: Tag? = playerTag.get("LastDeathLocation")
            if (lastDeathTag is CompoundTag) {
                val lastDeathDim = Dimension.of(lastDeathTag.get("dimension"))
                if (lastDeathDim != null) {
                    val posString = lastDeathDim.formatPosition(lastDeathTag.get("pos"))
                    if (posString != null) lastDeath = posString
                }
            }
            val spawnDim = Dimension.of(playerTag.get("SpawnDimension"))
            if (spawnDim != null) {
                val x: Tag? = playerTag.get("SpawnX")
                val y: Tag? = playerTag.get("SpawnY")
                val z: Tag? = playerTag.get("SpawnZ")
                if (x is IntTag && y is IntTag && z is IntTag) {
                    spawn = spawnDim.formatPosition(x.value, y.value, z.value)
                }
            }

            val gameTypeTag: Tag? = playerTag.get("playerGameType")
            if (gameTypeTag is IntTag) {
                val gameType = GameType.of(gameTypeTag.value)
                if (gameType != null) {
                    this.gameTypeTag = gameTypeTag
                    gameTypeIndex = gameType.position
                    gameTypeEditable = true
                }
            }

            val healthTag: Tag? = playerTag.get("Health")
            if (healthTag is FloatTag) {
                this.healthTag = healthTag
                healthEditable = true
                health = DecimalFormat("#").format(healthTag.value)
            }
            val foodLevelTag: Tag? = playerTag.get("foodLevel")
            if (foodLevelTag is IntTag) {
                this.foodLevelTag = foodLevelTag
                foodEditable = true
                foodLevel = foodLevelTag.value.toString()
            }
            val xpLevelTag: Tag? = playerTag.get("XpLevel")
            if (xpLevelTag is IntTag) {
                this.xpLevelTag = xpLevelTag
                xpEditable = true
                xpLevel = xpLevelTag.value.toString()
            }
        }
    }

    fun onAllowCheatChanged(checked: Boolean) {
        val tag = allowCheatTag ?: return
        allowCheat = checked
        tag.value = if (checked) 1.toByte() else 0.toByte()
        saveLevelDat()
    }

    fun onGenerateStructureChanged(checked: Boolean) {
        val tag = generateStructureTag ?: return
        generateStructure = checked
        tag.value = if (checked) 1.toByte() else 0.toByte()
        saveLevelDat()
    }

    fun onDifficultySelected(index: Int) {
        if (!difficultyEditable || index == difficultyIndex) return
        val tag = difficultyTag ?: return
        val difficulty = Difficulty.of(index) ?: return
        difficultyIndex = difficulty.position
        tag.value = difficulty.position.toByte()
        saveLevelDat()
    }

    fun onGameTypeSelected(index: Int) {
        if (!gameTypeEditable || index == gameTypeIndex) return
        val tag = gameTypeTag ?: return
        val gameType = GameType.of(index) ?: return
        gameTypeIndex = gameType.position
        tag.value = gameType.position
        saveLevelDat()
    }

    fun onHealthChanged(value: String) {
        if (!healthEditable) return
        health = value
        if (StringUtils.isBlank(value) && Lang.toDoubleOrNull(value) == null) {
            AppEnv.showToast(AppEnv.getString("input_number"))
        } else {
            try {
                healthTag?.value = value.toFloat()
                saveLevelDat()
            } catch (_: Throwable) {
            }
        }
    }

    fun onFoodLevelChanged(value: String) {
        if (!foodEditable) return
        foodLevel = value
        if (StringUtils.isBlank(value) && Lang.toDoubleOrNull(value) == null) {
            AppEnv.showToast(AppEnv.getString("input_number"))
        } else {
            try {
                foodLevelTag?.value = Integer.parseInt(value)
                saveLevelDat()
            } catch (_: Throwable) {
            }
        }
    }

    fun onXpLevelChanged(value: String) {
        if (!xpEditable) return
        xpLevel = value
        if (StringUtils.isBlank(value) && Lang.toDoubleOrNull(value) == null) {
            AppEnv.showToast(AppEnv.getString("input_number"))
        } else {
            try {
                xpLevelTag?.value = Integer.parseInt(value)
                saveLevelDat()
            } catch (_: Throwable) {
            }
        }
    }

    private fun saveLevelDat() {
        Logging.LOG.info("Saving level.dat of world " + world.worldName)
        try {
            world.writeLevelDat(levelDat)
        } catch (e: IOException) {
            Logging.LOG.log(Level.WARNING, "Failed to save level.dat of world " + world.worldName, e)
        }
    }

    private enum class Difficulty(val position: Int) {
        PEACEFUL(0), EASY(1), NORMAL(2), HARD(3);

        companion object {
            fun of(value: Int): Difficulty? = values().firstOrNull { it.position == value }
        }
    }

    private enum class GameType(val position: Int) {
        SURVIVAL(0), CREATIVE(1), ADVENTURE(2), SPECTATOR(3);

        companion object {
            fun of(value: Int): GameType? = values().firstOrNull { it.position == value }
        }
    }

    private class Dimension(val name: String?) {
        @SuppressLint("DefaultLocale")
        fun formatPosition(tag: Tag?): String? {
            if (tag is ListTag) {
                if (tag.size() != 3) return null
                val x: Tag? = tag.get(0)
                val y: Tag? = tag.get(1)
                val z: Tag? = tag.get(2)
                if (x is DoubleTag && y is DoubleTag && z is DoubleTag) {
                    return if (this === OVERWORLD) {
                        String.format("(%.2f, %.2f, %.2f)", x.value, y.value, z.value)
                    } else {
                        String.format("%s (%.2f, %.2f, %.2f)", name, x.value, y.value, z.value)
                    }
                }
                return null
            }
            if (tag is IntArrayTag) {
                return try {
                    val x = tag.getValue(0)
                    val y = tag.getValue(1)
                    val z = tag.getValue(2)
                    if (this === OVERWORLD) {
                        String.format("(%d, %d, %d)", x, y, z)
                    } else {
                        String.format("%s (%d, %d, %d)", name, x, y, z)
                    }
                } catch (_: Throwable) {
                    null
                }
            }
            return null
        }

        @SuppressLint("DefaultLocale")
        fun formatPosition(x: Int, y: Int, z: Int): String {
            return if (this === OVERWORLD) {
                String.format("(%d, %d, %d)", x, y, z)
            } else {
                String.format("%s (%d, %d, %d)", name, x, y, z)
            }
        }

        companion object {
            val OVERWORLD = Dimension(null)
            val THE_NETHER = Dimension(AppEnv.getString("world_info_dimension_the_nether"))
            val THE_END = Dimension(AppEnv.getString("world_info_dimension_the_end"))

            fun of(tag: Tag?): Dimension? {
                if (tag is IntTag) {
                    return when (tag.value) {
                        0 -> OVERWORLD
                        1 -> THE_NETHER
                        2 -> THE_END
                        else -> null
                    }
                } else if (tag is StringTag) {
                    val id = tag.value
                    return when (id) {
                        "overworld", "minecraft:overworld" -> OVERWORLD
                        "the_nether", "minecraft:the_nether" -> THE_NETHER
                        "the_end", "minecraft:the_end" -> THE_END
                        else -> Dimension(id)
                    }
                }
                return null
            }
        }
    }
}
