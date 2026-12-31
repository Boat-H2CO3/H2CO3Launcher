package org.koishi.launcher.h2co3.ui.controller

import android.content.Context
import android.widget.Toast
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.control.download.ControllerCategory
import org.koishi.launcher.h2co3.control.download.ControllerIndex
import org.koishi.launcher.h2co3.control.download.ControllerVersion
import org.koishi.launcher.h2co3.controller.ControllerRepoCategory
import org.koishi.launcher.h2co3.controller.ControllerRepoController
import org.koishi.launcher.h2co3.controller.ControllerRepoHost
import org.koishi.launcher.h2co3.controller.ControllerRepoItem
import org.koishi.launcher.h2co3.controller.ControllerRepoResult
import org.koishi.launcher.h2co3.controller.ControllerRepoScreen
import org.koishi.launcher.h2co3.controller.ControllerRepoUrls
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3.setting.DownloadProviders
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.task.TaskExecutor
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3core.util.function.ExceptionalConsumer
import org.koishi.launcher.h2co3core.util.function.ExceptionalSupplier
import org.koishi.launcher.h2co3core.util.gson.JsonUtils
import org.koishi.launcher.h2co3core.util.gson.fakefx.factories.JavaFxPropertyTypeAdapterFactory
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.function.Consumer
import java.util.logging.Level
import java.util.regex.Pattern

private class LegacyControllerRepoHost(
    private val context: Context,
    private val parent: H2CO3LauncherUILayout
) : ControllerRepoHost {

    private var currentIndexes: ArrayList<ControllerIndex>? = null
    private var currentCategories: ArrayList<ControllerCategory>? = null

    override fun initialSource(): Int = if (LocaleUtils.isChinese(context)) 1 else 0

    override fun search(
        query: String,
        langIndex: Int,
        sourceIndex: Int,
        categoryId: Int,
        deviceIndex: Int,
        onLoaded: (ControllerRepoResult) -> Unit,
        onFailed: () -> Unit
    ) {
        val head = ControllerRepoUrls.baseFor(sourceIndex)
        val indexUrl = head + "index.json"
        val categoryUrl = head + "category.json"
        Task.supplyAsync(Callable<Pair<ArrayList<ControllerIndex>, ArrayList<ControllerCategory>>> {
            val indexStr = NetworkUtils.doGet(NetworkUtils.toURL(indexUrl))
            val categoryStr = NetworkUtils.doGet(NetworkUtils.toURL(categoryUrl))
            val allIndexes = JsonUtils.GSON.fromJson<ArrayList<ControllerIndex>>(
                indexStr,
                object : TypeToken<ArrayList<ControllerIndex>>() {}.type
            )
            val categories = JsonUtils.GSON.fromJson<ArrayList<ControllerCategory>>(
                categoryStr,
                object : TypeToken<ArrayList<ControllerCategory>>() {}.type
            )
            categories.add(0, ControllerCategory(0, null))
            val indexes = ArrayList<ControllerIndex>()
            allIndexes.forEach { i ->
                if ((i.getLang() == "all" || langIndex == 0 ||
                        LocaleUtils.getLocale(LocaleUtils.getLanguage(context)).toString()
                            .contains(i.getLang())) &&
                    i.getDevice().contains(deviceIndex) &&
                    (categoryId == 0 || i.getCategories().contains(categoryId))
                ) {
                    indexes.add(i)
                }
            }
            Pair(searchControl(query, indexes), categories)
        }).thenAcceptAsync(
            Schedulers.androidUIThread(),
            ExceptionalConsumer<Pair<ArrayList<ControllerIndex>, ArrayList<ControllerCategory>>, Exception> { result ->
                val indexes = result.first
                val categories = result.second
                currentIndexes = indexes
                currentCategories = categories
                val repoUrl = ControllerRepoUrls.baseFor(sourceIndex) + "repo_json/"
                val categoryItems = categories.map {
                    ControllerRepoCategory(it.getId(), it.getText(context))
                }
                val items = indexes.map { index ->
                    ControllerRepoItem(
                        id = index.getId().orEmpty(),
                        name = index.getName().orEmpty(),
                        introduction = index.getIntroduction().orEmpty(),
                        iconUrl = repoUrl + index.getId() + "/icon.png",
                        categoryLabels = ControllerCategory.getLocaledCategories(
                            context,
                            categories,
                            index.getCategories()
                        )
                    )
                }
                onLoaded(ControllerRepoResult(categoryItems, items))
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallback { exception ->
                if (exception != null) {
                    currentIndexes = null
                    currentCategories = null
                    onFailed()
                }
            }
        ).start()
    }

    private fun searchControl(
        queryString: String,
        list: ArrayList<ControllerIndex>
    ): ArrayList<ControllerIndex> {
        val result = ArrayList<ControllerIndex>()
        if (StringUtils.isBlank(queryString)) {
            result.addAll(list)
        } else {
            val predicate: (String) -> Boolean
            if (queryString.startsWith("regex:")) {
                try {
                    val pattern = Pattern.compile(queryString.substring("regex:".length))
                    predicate = { s -> pattern.matcher(s).find() }
                } catch (e: Throwable) {
                    Logging.LOG.log(Level.WARNING, "Illegal regular expression", e)
                    return result
                }
            } else {
                val lowerQueryString = queryString.lowercase(Locale.ROOT)
                predicate = { s -> s.lowercase(Locale.ROOT).contains(lowerQueryString) }
            }
            for (index in list) {
                if (predicate(index.getName().orEmpty())) {
                    result.add(index)
                }
            }
        }
        return result
    }

    override fun checkUpdates(
        sourceIndex: Int,
        toast: Boolean,
        onFinished: () -> Unit
    ) {
        val head = ControllerRepoUrls.baseFor(sourceIndex)
        val indexUrl = head + "index.json"
        if (toast) {
            Toast.makeText(
                context,
                context.getString(R.string.update_checking),
                Toast.LENGTH_SHORT
            ).show()
        }
        Task.supplyAsync(Callable<ArrayList<Array<String>>> {
            val data = ArrayList<Array<String>>()
            val indexStr = NetworkUtils.doGet(NetworkUtils.toURL(indexUrl))
            val indexes = JsonUtils.GSON.fromJson<ArrayList<ControllerIndex>>(
                indexStr,
                object : TypeToken<ArrayList<ControllerIndex>>() {}.type
            )
            for (controller in Controllers.getControllers()) {
                val index = indexes.firstOrNull { it.getId() == controller.getId() } ?: continue
                val versionStr = NetworkUtils.doGet(
                    NetworkUtils.toURL(head + "repo_json/" + index.getId() + "/version.json")
                )
                val version = JsonUtils.GSON.fromJson(versionStr, ControllerVersion::class.java)
                if (version.getLatest().getVersionCode() > controller.getVersionCode()) {
                    data.add(
                        arrayOf(
                            controller.getId().orEmpty(),
                            controller.getName().orEmpty(),
                            controller.getVersion().orEmpty(),
                            version.getLatest().getVersionName().orEmpty(),
                            head + "repo_json/" + index.getId() + "/versions/" +
                                version.getLatest().getVersionCode() + ".json"
                        )
                    )
                }
            }
            data
        }).thenAcceptAsync(
            Schedulers.androidUIThread(),
            ExceptionalConsumer<ArrayList<Array<String>>, Exception> { data ->
                if (data.isEmpty()) {
                    if (toast) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.update_not_exist),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    for (item in data) {
                        val builder = H2CO3LauncherAlertDialog.Builder(context)
                        builder.setCancelable(false)
                        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO)
                        builder.setTitle(context.getString(R.string.update_exist))
                        builder.setMessage(item[1] + ": " + item[2] + " ===> " + item[3])
                        builder.setPositiveButton(context.getString(R.string.update)) {
                            downloadFile(item[0], item[4])
                        }
                        builder.setNegativeButton(null)
                        builder.create().show()
                    }
                }
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallback { exception ->
                onFinished()
                if (exception != null && toast) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_check_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        ).start()
    }

    override fun openDetail(item: ControllerRepoItem, sourceIndex: Int) {
        val index = currentIndexes?.firstOrNull { it.getId() == item.id } ?: return
        val categories = currentCategories ?: ArrayList()
        val page = ControllerDownloadPage(
            context,
            PageManager.PAGE_ID_TEMP,
            parent,
            0,
            sourceIndex,
            ControllerCategory.getLocaledCategories(context, categories, index.getCategories()),
            index
        )
        ControllerPageManager.instance?.showTempPage(page)
    }

    override fun observeControllers(onChanged: () -> Unit) {
        Controllers.addCallback {
            Schedulers.androidUIThread().execute { onChanged() }
        }
    }

    private fun managePage(): ControllerManagePage? =
        ControllerPageManager.instance
            ?.getPageById(ControllerPageManager.PAGE_ID_CONTROLLER_MANAGER) as? ControllerManagePage

    private fun downloadFile(id: String, url: String) {
        FileUtils.deleteDirectoryQuietly(File(H2CO3LauncherTools.CACHE_DIR + "/control"))
        val destPath = H2CO3LauncherTools.CONTROLLER_DIR + "/" + id + ".json"
        val cache = H2CO3LauncherTools.CACHE_DIR + "/control/" + id + ".json"
        val exist = File(destPath).exists()
        val old = if (exist) Controllers.findControllerById(id) else null
        val taskDialog = TaskDialog(
            context,
            TaskCancellationAction(Consumer<TaskDialog> { dialog -> dialog.dismissDialog() })
        )
        taskDialog.setTitle(context.getString(R.string.message_downloading))
        val executor: TaskExecutor = Task.composeAsync<Void>(
            ExceptionalSupplier<Task<Void>, Exception> {
                if (exist && old != null) {
                    FileUtils.copyFile(File(destPath), File(cache))
                    managePage()?.removeController(old)
                }
                val task = FileDownloadTask(NetworkUtils.toURL(url), File(destPath))
                task.setName(id)
                task
            }
        ).whenComplete(
            Schedulers.defaultScheduler(),
            Task.FinalizedCallback { exception ->
                if (exception != null) {
                    if (File(cache).exists()) {
                        FileUtils.copyFile(File(cache), File(destPath))
                        if (old != null) {
                            managePage()?.addController(old)
                        }
                    }
                    Schedulers.androidUIThread().execute {
                        if (exception is CancellationException) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.message_cancelled),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            val builder = H2CO3LauncherAlertDialog.Builder(context)
                            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT)
                            builder.setCancelable(false)
                            builder.setTitle(context.getString(R.string.install_failed_downloading))
                            builder.setMessage(DownloadProviders.localizeErrorMessage(context, exception))
                            builder.setNegativeButton(
                                context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                                null
                            )
                            builder.create().show()
                        }
                    }
                } else {
                    FileUtils.deleteDirectoryQuietly(File(H2CO3LauncherTools.CACHE_DIR + "/control"))
                    val controller = GsonBuilder()
                        .registerTypeAdapterFactory(JavaFxPropertyTypeAdapterFactory(true, true))
                        .setPrettyPrinting()
                        .create()
                        .fromJson(FileUtils.readText(File(destPath)), Controller::class.java)
                    managePage()?.addController(controller)
                    Schedulers.androidUIThread().execute {
                        Toast.makeText(
                            context,
                            context.getString(R.string.install_success),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        ).executor()
        taskDialog.setExecutor(executor)
        taskDialog.createDialog()
        executor.start()
    }
}

internal class ControllerRepoPageDeps(
    val controller: ControllerRepoController
)

private fun createControllerRepoPageDeps(
    context: Context,
    parent: H2CO3LauncherUILayout
): ControllerRepoPageDeps {
    val host = LegacyControllerRepoHost(context, parent)
    return ControllerRepoPageDeps(ControllerRepoController(host))
}

/**
 * Compose replacement for the legacy controller repository search page.
 */
class ControllerRepoPage internal constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: ControllerRepoPageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        ControllerRepoScreen(controller = deps.controller)
    }
) {

    constructor(
        context: Context,
        id: Int,
        parent: H2CO3LauncherUILayout
    ) : this(
        context,
        id,
        parent,
        createControllerRepoPageDeps(context, parent)
    )

    init {
        deps.controller.search()
        deps.controller.observeControllers()
    }

    override fun refresh(vararg param: Any?): Task<*>? = null
}
