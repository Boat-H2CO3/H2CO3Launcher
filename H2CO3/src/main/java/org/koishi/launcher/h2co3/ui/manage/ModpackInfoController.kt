package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo
import org.koishi.launcher.h2co3core.mod.mcbbs.McbbsModpackManifest
import org.koishi.launcher.h2co3core.util.Lang
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3core.util.platform.OperatingSystem
import java.io.File
import java.io.IOException
import java.net.URISyntaxException
import java.net.URL

class ModpackInfoController(
    private val host: ModpackInfoHost,
    val options: ModpackInfoOptions
) {
    val versionName: String = host.versionName
    val authlibServerNames: List<String> = host.authlibServerNames
    val authorMode: Boolean = true

    var name by mutableStateOf(host.defaultName)
    var author by mutableStateOf(host.defaultAuthor)
    var version by mutableStateOf(host.defaultVersion)
    var description by mutableStateOf("")
    var url by mutableStateOf("")
    var forceUpdate by mutableStateOf(false)
    var fileApi by mutableStateOf("")
    var minMemory by mutableStateOf(host.initialMinMemory)
    var authlibInjectorServerName by mutableStateOf("")
    var launchArguments by mutableStateOf(host.initialLaunchArguments)
    var javaArguments by mutableStateOf(host.initialJavaArguments)
    var mcbbsThreadId by mutableStateOf("")
    var path by mutableStateOf("")
    var fileName by mutableStateOf("")

    val fileApiHint: String
        get() = if (options.requireFileApi && options.validateFileApi) {
            AppEnv.getString("input_hint_not_empty")
        } else {
            ""
        }

    fun choosePath() {
        host.chooseFolder { selected -> path = selected }
    }

    fun submit() {
        val urlValid = isUrlValid(fileApi)
        if (StringUtils.isBlank(name) || StringUtils.isBlank(author) || StringUtils.isBlank(version) || StringUtils.isBlank(fileName) ||
            (options.requireFileApi && options.validateFileApi && StringUtils.isBlank(fileApi))
        ) {
            AppEnv.showToast(AppEnv.getString("input_not_empty"))
            return
        }
        if (options.requireFileApi && StringUtils.isNotBlank(fileApi) && !urlValid) {
            AppEnv.showToast(AppEnv.getString("input_url"))
            return
        }
        if (options.requireOrigins && StringUtils.isNotBlank(mcbbsThreadId) && Lang.toIntOrNull(mcbbsThreadId) == null) {
            AppEnv.showToast(AppEnv.getString("input_number"))
            return
        }
        if (!OperatingSystem.isNameValid(fileName)) {
            AppEnv.showToast(AppEnv.getString("install_new_game_malformed"))
            return
        }
        if (StringUtils.isBlank(path)) {
            choosePath()
            return
        }
        val file = File(path, "$fileName.zip")
        if (file.exists()) {
            AppEnv.showToast(AppEnv.getString("message_file_exist"))
            return
        }
        host.openFileSelection(buildExportInfo(), file)
    }

    private fun isUrlValid(value: String): Boolean {
        if (StringUtils.isBlank(value)) return false
        return try {
            URL(value).toURI()
            true
        } catch (ignored: IOException) {
            false
        } catch (ignored: URISyntaxException) {
            false
        }
    }

    internal fun buildExportInfo(): ModpackExportInfo {
        val exportInfo = ModpackExportInfo()
        exportInfo.setName(name)
        exportInfo.setFileApi(fileApi)
        exportInfo.setVersion(version)
        exportInfo.setAuthor(author)
        exportInfo.setDescription(description)
        exportInfo.setPackWithLauncher(false)
        exportInfo.setUrl(url)
        exportInfo.setForceUpdate(forceUpdate)
        exportInfo.setMinMemory(minMemory)
        exportInfo.setLaunchArguments(launchArguments)
        exportInfo.setJavaArguments(javaArguments)
        exportInfo.setAuthlibInjectorServer(host.authlibServerUrl(authlibInjectorServerName))
        if (StringUtils.isNotBlank(mcbbsThreadId)) {
            exportInfo.setOrigins(
                listOf(McbbsModpackManifest.Origin("mcbbs", mcbbsThreadId.toInt()))
            )
        }
        return exportInfo
    }
}
