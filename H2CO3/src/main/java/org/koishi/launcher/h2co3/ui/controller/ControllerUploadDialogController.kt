package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.util.AppEnv

/**
 * Form state and actions for the controller upload/share dialog.
 */
class ControllerUploadDialogController(
    initial: Controller,
    private val onPickIcon: () -> Unit,
    private val onPickScreenshots: () -> Unit,
    private val onShare: (
        name: String,
        author: String,
        intro: String,
        description: String,
        lang: String,
        devices: ArrayList<Int>,
        screenshots: ArrayList<String>,
        iconPath: String
    ) -> Unit
) {
    data class LanguageOption(val code: String, val label: String)

    var name by mutableStateOf(initial.getName().orEmpty())
    var author by mutableStateOf(initial.getAuthor().orEmpty())
    var intro by mutableStateOf(initial.getDescription().orEmpty())
    var description by mutableStateOf(initial.getDescription().orEmpty())
    var phone by mutableStateOf(true)
    var pad by mutableStateOf(false)
    var other by mutableStateOf(false)
    var iconPath by mutableStateOf("")
    var selectedLanguageIndex by mutableIntStateOf(0)

    val screenshots = mutableStateListOf<String>()

    val languages: List<LanguageOption> = listOf(
        LanguageOption("all", AppEnv.getString("curse_category_0")),
        LanguageOption("en", AppEnv.getString("settings_launcher_language_english")),
        LanguageOption("zh_CN", AppEnv.getString("settings_launcher_language_simplified_chinese")),
        LanguageOption("ru", AppEnv.getString("settings_launcher_language_russian")),
        LanguageOption("pt", AppEnv.getString("settings_launcher_language_brazilian_portuguese")),
        LanguageOption("fa", AppEnv.getString("settings_launcher_language_persian"))
    )

    val language: String
        get() = languages[selectedLanguageIndex].code

    val devices: List<Int>
        get() = buildList {
            if (phone) add(0)
            if (pad) add(1)
            if (other) add(2)
        }

    fun pickIcon() {
        onPickIcon()
    }

    fun pickScreenshots() {
        if (screenshots.size < 16) {
            onPickScreenshots()
        } else {
            AppEnv.showToast(AppEnv.getString("control_info_screenshot_max"))
        }
    }

    fun updateIcon(path: String?) {
        if (!path.isNullOrBlank()) {
            iconPath = path
        }
    }

    fun addScreenshots(paths: List<String>) {
        paths.forEach { path ->
            if (screenshots.size < 16 && !screenshots.contains(path)) {
                screenshots.add(path)
            }
        }
    }

    fun removeScreenshot(path: String) {
        screenshots.remove(path)
    }

    fun submit() {
        if (name.isBlank() || author.isBlank() || intro.isBlank() || description.isBlank() ||
            devices.isEmpty() || screenshots.isEmpty() || iconPath.isBlank()
        ) {
            AppEnv.showToast(AppEnv.getString("input_not_empty"))
            return
        }
        onShare(
            name,
            author,
            intro,
            description,
            language,
            ArrayList(devices),
            ArrayList(screenshots),
            iconPath
        )
    }
}
