package org.koishi.launcher.h2co3.ui.manage

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.LocalModFile
import org.koishi.launcher.h2co3core.mod.ModLoaderType
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3core.util.io.CompressingUtils
import org.koishi.launcher.h2co3core.util.io.FileUtils
import java.nio.file.Files

interface ModInfoHost {
    fun openLink(url: String)
}

class ModInfoController(
    val localModFile: LocalModFile,
    private val host: ModInfoHost
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    var icon by mutableStateOf<ImageBitmap?>(null)
        private set

    val name: String = localModFile.name ?: ""
    val versionTag: String = buildVersionTag(localModFile)
    val fileName: String = FileUtils.getName(localModFile.file)
    val description: String = localModFile.description?.toString() ?: ""
    val url: String = localModFile.url ?: ""
    val hasWebsite: Boolean = StringUtils.isNotBlank(url)

    init {
        loadIcon()
    }

    fun openWebsite() {
        if (hasWebsite) {
            host.openLink(url)
        }
    }

    private fun loadIcon() {
        val logoPath = localModFile.logoPath
        if (StringUtils.isBlank(logoPath)) return
        Thread {
            val bitmap = try {
                CompressingUtils.createReadOnlyZipFileSystem(localModFile.file).use { fs ->
                    val iconPath = fs.getPath(logoPath)
                    if (Files.exists(iconPath)) {
                        val bytes = Files.readAllBytes(iconPath)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    } else {
                        null
                    }
                }
            } catch (ignored: Exception) {
                null
            }
            if (bitmap != null) {
                mainHandler.post { icon = bitmap }
            }
        }.start()
    }

    private fun buildVersionTag(mod: LocalModFile): String {
        val loader = modLoaderName(mod.modLoaderType)
        val split = if (loader.isEmpty()) "" else "   "
        return loader + split + (mod.version ?: "")
    }

    private fun modLoaderName(type: ModLoaderType): String = when (type) {
        ModLoaderType.FORGE -> AppEnv.getString("install_installer_forge")
        ModLoaderType.NEO_FORGED -> AppEnv.getString("install_installer_neoforge")
        ModLoaderType.FABRIC -> AppEnv.getString("install_installer_fabric")
        ModLoaderType.LITE_LOADER -> AppEnv.getString("install_installer_liteloader")
        ModLoaderType.QUILT -> AppEnv.getString("install_installer_quilt")
        else -> ""
    }
}
