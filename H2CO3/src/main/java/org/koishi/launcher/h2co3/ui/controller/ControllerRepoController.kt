package org.koishi.launcher.h2co3.ui.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.util.AppEnv

object ControllerRepoUrls {
    const val GITHUB = "https://raw.githubusercontent.com/Boat-H2CO3/H2CO3Launcher-Controllers/main/"
    const val GIT_CN = "https://gitee.com/h2co3Launcher-team/H2CO3Launcher-Controllers/raw/main/"

    fun baseFor(source: Int): String = if (source == 0) GITHUB else GIT_CN
}

data class ControllerRepoCategory(
    val id: Int,
    val label: String
)

data class ControllerRepoItem(
    val id: String,
    val name: String,
    val introduction: String,
    val iconUrl: String,
    val categoryLabels: List<String>
)

data class ControllerRepoResult(
    val categories: List<ControllerRepoCategory>,
    val items: List<ControllerRepoItem>
)

interface ControllerRepoHost {
    fun initialSource(): Int

    fun search(
        query: String,
        langIndex: Int,
        sourceIndex: Int,
        categoryId: Int,
        deviceIndex: Int,
        onLoaded: (ControllerRepoResult) -> Unit,
        onFailed: () -> Unit
    )

    fun checkUpdates(
        sourceIndex: Int,
        toast: Boolean,
        onFinished: () -> Unit
    )

    fun openDetail(item: ControllerRepoItem, sourceIndex: Int)

    fun observeControllers(onChanged: () -> Unit)
}

/**
 * State and actions for the controller repository search/list page.
 */
class ControllerRepoController(
    private val host: ControllerRepoHost
) {
    val sourceLabels: List<String> = listOf(
        AppEnv.getString("control_download_source_github"),
        AppEnv.getString("control_download_source_cn")
    )
    val langLabels: List<String> = listOf(
        AppEnv.getString("curse_category_0"),
        AppEnv.getString("control_download_lang_current")
    )
    val deviceLabels: List<String> = listOf(
        AppEnv.getString("control_download_device_phone"),
        AppEnv.getString("control_download_device_pad"),
        AppEnv.getString("control_download_device_other")
    )

    private val initialSource = host.initialSource()

    var nameInput by mutableStateOf("")
    var sourceIndex by mutableIntStateOf(initialSource)
        private set
    var langIndex by mutableIntStateOf(0)
        private set
    var deviceIndex by mutableIntStateOf(0)
        private set
    var categories by mutableStateOf(
        listOf(ControllerRepoCategory(0, langLabels[0]))
    )
        private set
    var selectedCategoryId by mutableIntStateOf(0)
        private set
    var items by mutableStateOf<List<ControllerRepoItem>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var failed by mutableStateOf(false)
        private set
    var checkEnabled by mutableStateOf(true)
        private set

    private var refreshCategory = true
    private var observedControllers = false

    fun search() {
        loading = true
        failed = false
        host.search(
            query = nameInput,
            langIndex = langIndex,
            sourceIndex = sourceIndex,
            categoryId = selectedCategoryId,
            deviceIndex = deviceIndex,
            onLoaded = { result ->
                if (refreshCategory) {
                    categories = result.categories
                    selectedCategoryId = result.categories.firstOrNull()?.id ?: 0
                    refreshCategory = false
                }
                items = result.items
                loading = false
                failed = false
            },
            onFailed = {
                loading = false
                failed = true
                refreshCategory = true
            }
        )
    }

    fun setSource(index: Int) {
        if (index == sourceIndex || index !in sourceLabels.indices) return
        sourceIndex = index
        refreshCategory = true
    }

    fun setLang(index: Int) {
        if (index in langLabels.indices) {
            langIndex = index
        }
    }

    fun setDevice(index: Int) {
        if (index in deviceLabels.indices) {
            deviceIndex = index
        }
    }

    fun setCategory(id: Int) {
        if (categories.any { it.id == id }) {
            selectedCategoryId = id
        }
    }

    fun checkForUpdates() {
        if (!checkEnabled) return
        checkEnabled = false
        host.checkUpdates(sourceIndex, true) {
            checkEnabled = true
        }
    }

    fun observeControllers() {
        if (observedControllers) return
        observedControllers = true
        host.observeControllers {
            checkEnabled = false
            host.checkUpdates(initialSource, false) {
                checkEnabled = true
            }
        }
    }

    fun openDetail(item: ControllerRepoItem) {
        host.openDetail(item, sourceIndex)
    }
}
