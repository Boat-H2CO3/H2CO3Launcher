package org.koishi.launcher.h2co3.ui.manage

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.ModAdviser
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3core.util.io.FileUtils
import java.io.File
import java.util.Objects

class ModpackTreeNode(
    val name: String,
    val basePath: String,
    val isDirectory: Boolean,
    val comment: String?,
    val children: MutableList<ModpackTreeNode> = mutableListOf()
) {
    var selected: Boolean = false
    var indeterminate: Boolean = false

    val checked: Boolean
        get() = selected && !indeterminate
}

class ModpackFileSelectionController(
    private val host: ModpackFileSelectionHost,
    private val version: String,
    private val modpackType: String,
    private val adviser: ModAdviser,
    private val exportInfo: ModpackExportInfo,
    private val modpackFile: File
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val translation: Map<String, String> = buildMap {
        put("minecraft/h2co3Launcherversion.cfg", AppEnv.getString("modpack_files_h2co3Launcherversion_cfg"))
        put("minecraft/servers.dat", AppEnv.getString("modpack_files_servers_dat"))
        put("minecraft/saves", AppEnv.getString("modpack_files_saves"))
        put("minecraft/mods", AppEnv.getString("modpack_files_mods"))
        put("minecraft/config", AppEnv.getString("modpack_files_config"))
        put("minecraft/liteconfig", AppEnv.getString("modpack_files_liteconfig"))
        put("minecraft/resourcepacks", AppEnv.getString("modpack_files_resourcepacks"))
        put("minecraft/resources", AppEnv.getString("modpack_files_resourcepacks"))
        put("minecraft/options.txt", AppEnv.getString("modpack_files_options_txt"))
        put("minecraft/optionsshaders.txt", AppEnv.getString("modpack_files_optionsshaders_txt"))
        put("minecraft/mods/VoxelMods", AppEnv.getString("modpack_files_mods_voxelmods"))
        put("minecraft/dumps", AppEnv.getString("modpack_files_dumps"))
        put("minecraft/blueprints", AppEnv.getString("modpack_files_blueprints"))
        put("minecraft/scripts", AppEnv.getString("modpack_files_scripts"))
    }

    var loading by mutableStateOf(true)
        private set
    var root by mutableStateOf<ModpackTreeNode?>(null)
        private set
    var expandedPaths by mutableStateOf(setOf("minecraft"))
        private set
    var versionState by mutableStateOf(0)
        private set

    init {
        Thread {
            val tree = buildTree(host.runDirectory, "minecraft")
            mainHandler.post {
                root = tree
                loading = false
            }
        }.start()
    }

    fun toggleExpanded(node: ModpackTreeNode) {
        if (node.children.isEmpty()) return
        val path = node.basePath
        expandedPaths = if (path in expandedPaths) expandedPaths - path else expandedPaths + path
    }

    fun toggleChecked(node: ModpackTreeNode) {
        val newChecked = !node.checked
        setSubtree(node, newChecked)
        root?.let(::recompute)
        versionState++
    }

    fun submit() {
        val list = ArrayList<String>()
        getFilesNeeded(root, "minecraft", list)
        exportInfo.setWhitelist(list)
        host.startExport(modpackType, exportInfo, modpackFile)
    }

    fun flatten(): List<Pair<ModpackTreeNode, Int>> {
        val result = ArrayList<Pair<ModpackTreeNode, Int>>()
        root?.let { flattenInto(it, 0, result) }
        return result
    }

    private fun flattenInto(node: ModpackTreeNode, depth: Int, out: MutableList<Pair<ModpackTreeNode, Int>>) {
        out.add(node to depth)
        if (node.basePath in expandedPaths) {
            node.children.forEach { flattenInto(it, depth + 1, out) }
        }
    }

    private fun setSubtree(node: ModpackTreeNode, checked: Boolean) {
        node.selected = checked
        node.indeterminate = false
        node.children.forEach { setSubtree(it, checked) }
    }

    private fun recompute(node: ModpackTreeNode) {
        if (node.children.isEmpty()) return
        node.children.forEach(::recompute)
        val all = node.children.all { it.selected && !it.indeterminate }
        val none = node.children.none { it.selected || it.indeterminate }
        node.selected = all
        node.indeterminate = !all && !none
    }

    private fun buildTree(file: File, basePath: String): ModpackTreeNode? {
        if (!file.exists()) return null
        val isDirectory = file.isDirectory
        var state = ModAdviser.ModSuggestion.SUGGESTED
        if (basePath.length > "minecraft/".length) {
            state = adviser.advise(
                StringUtils.substringAfter(basePath, "minecraft/") + if (isDirectory) "/" else "",
                isDirectory
            )
            if (file.isFile && Objects.equals(FileUtils.getNameWithoutExtension(file), version)) {
                state = ModAdviser.ModSuggestion.HIDDEN
            }
            if (isDirectory && Objects.equals(file.name, "$version-natives")) {
                state = ModAdviser.ModSuggestion.HIDDEN
            }
            if (state == ModAdviser.ModSuggestion.HIDDEN) return null
        }
        val name = if (basePath == "minecraft") "minecraft" else StringUtils.substringAfterLast(basePath, "/")
        val node = ModpackTreeNode(
            name = name,
            basePath = basePath,
            isDirectory = isDirectory,
            comment = translation[basePath]
        )
        node.selected = state == ModAdviser.ModSuggestion.SUGGESTED
        if (isDirectory) {
            file.listFiles()?.forEach { child ->
                buildTree(child, "$basePath/${child.name}")?.let { node.children.add(it) }
            }
            // Empty folders need not be displayed.
            if (node.children.isEmpty()) return null
            recompute(node)
        }
        return node
    }

    private fun getFilesNeeded(node: ModpackTreeNode?, basePath: String, list: MutableList<String>) {
        if (node == null) return
        if (node.selected || node.indeterminate) {
            if (basePath.length > "minecraft/".length) {
                list.add(StringUtils.substringAfter(basePath, "minecraft/"))
            }
            node.children.forEach { child ->
                getFilesNeeded(child, "$basePath/${child.name}", list)
            }
        }
    }
}
