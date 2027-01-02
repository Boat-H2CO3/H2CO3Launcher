package org.koishi.launcher.h2co3.ui.setting

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Callable

const val DOC_INDEX_URL = "https://raw.githubusercontent.com/Boat-H2CO3/H2CO3Launcher-Docs/main/index.json"

data class DocDisplayName(
    val lang: String? = null,
    val name: String? = null
)

data class DocIndex(
    val category: String? = null,
    val visible: Boolean = false,
    val displayName: List<DocDisplayName>? = null,
    val item: List<DocItem>? = null
) {
    fun displayName(context: Context): String {
        val locale = LocaleUtils.getLocale(LocaleUtils.getLanguage(context)).toString()
        return displayName.orEmpty().firstOrNull { locale.contains(it.lang.orEmpty()) }?.name
            ?: category.orEmpty()
    }

    fun visibleItems(context: Context): List<DocItem> {
        return item.orEmpty().filter { it.isVisible(context) }
    }
}

data class DocItem(
    val lang: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    val author: String? = null,
    val path: String? = null
) {
    fun isVisible(context: Context): Boolean {
        val locale = LocaleUtils.getLocale(LocaleUtils.getLanguage(context)).toString()
        return locale.contains(lang.orEmpty())
    }
}

/**
 * App-side action for opening help article and website links.
 */
interface HelpHost {
    fun openLink(url: String)
}

/**
 * Loads the remote documentation index and exposes the currently selected
 * category's articles.
 */
class HelpController(
    private val context: Context,
    private val host: HelpHost
) {
    var loading by mutableStateOf(false)
        private set

    var failed by mutableStateOf(false)
        private set

    var categories by mutableStateOf<List<DocIndex>>(emptyList())
        private set

    var selectedCategory by mutableStateOf<DocIndex?>(null)
        private set

    val articles: List<DocItem>
        get() = selectedCategory?.visibleItems(context).orEmpty()

    private var initialized = false
    private var requestGeneration = 0

    fun loadIfNeeded() {
        if (!initialized) {
            initialized = true
            refresh()
        }
    }

    fun refresh() {
        val generation = ++requestGeneration
        loading = true
        failed = false
        Task.supplyAsync(
            Callable<List<DocIndex>> {
                val response = NetworkUtils.doGet(NetworkUtils.toURL(DOC_INDEX_URL))
                parseDocIndexes(response)
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<List<DocIndex>> { result, exception ->
                if (generation != requestGeneration) return@FinalizedCallbackWithResult
                loading = false
                if (exception != null || result == null) {
                    failed = true
                    categories = emptyList()
                    selectedCategory = null
                } else {
                    failed = false
                    val visible = result.filter { it.visible }
                    categories = visible
                    selectedCategory = visible.firstOrNull()
                }
            }
        ).start()
    }

    fun selectCategory(category: DocIndex) {
        selectedCategory = category
    }

    fun openArticle(item: DocItem) {
        host.openLink("https://h2co3Launcher-team.github.io/pages/documentation.html?path=" + item.path.orEmpty())
    }

    fun openWebsite() {
        host.openLink("https://h2co3Launcher-team.github.io/pages/documentation.html")
    }

    private fun parseDocIndexes(response: String): List<DocIndex> {
        val array = JSONArray(response)
        val result = ArrayList<DocIndex>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                DocIndex(
                    category = obj.optNullableString("category"),
                    visible = obj.optBoolean("visible", false),
                    displayName = parseDisplayNames(obj.optJSONArray("displayName")),
                    item = parseItems(obj.optJSONArray("item"))
                )
            )
        }
        return result
    }

    private fun parseDisplayNames(array: JSONArray?): List<DocDisplayName> {
        if (array == null) return emptyList()
        val result = ArrayList<DocDisplayName>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                DocDisplayName(
                    lang = obj.optNullableString("lang"),
                    name = obj.optNullableString("name")
                )
            )
        }
        return result
    }

    private fun parseItems(array: JSONArray?): List<DocItem> {
        if (array == null) return emptyList()
        val result = ArrayList<DocItem>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                DocItem(
                    lang = obj.optNullableString("lang"),
                    title = obj.optNullableString("title"),
                    subtitle = obj.optNullableString("subtitle"),
                    author = obj.optNullableString("author"),
                    path = obj.optNullableString("path")
                )
            )
        }
        return result
    }

    private fun JSONObject.optNullableString(name: String): String? {
        return if (has(name) && !isNull(name)) optString(name) else null
    }
}
