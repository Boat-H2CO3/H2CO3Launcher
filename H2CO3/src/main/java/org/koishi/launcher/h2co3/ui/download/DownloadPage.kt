package org.koishi.launcher.h2co3.ui.download

import android.content.Context
import android.widget.Toast
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.download.DownloadKind
import org.koishi.launcher.h2co3.download.DownloadSearchController
import org.koishi.launcher.h2co3.download.DownloadSearchHost
import org.koishi.launcher.h2co3.download.DownloadSearchScreen
import org.koishi.launcher.h2co3.setting.DownloadProviders
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.PageManager
import org.koishi.launcher.h2co3.ui.TaskDialog
import org.koishi.launcher.h2co3.ui.manage.ManageUI
import org.koishi.launcher.h2co3.ui.version.Versions
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3.util.TaskCancellationAction
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.RemoteModRepository
import org.koishi.launcher.h2co3core.task.FileDownloadTask
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.io.NetworkUtils
import org.koishi.launcher.h2co3library.component.dialog.H2CO3MaterialDialog
import org.koishi.launcher.h2co3library.component.ui.H2CO3LauncherCommonPage
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout
import java.nio.file.Path
import java.util.concurrent.CancellationException
import java.util.function.Consumer

private class DownloadPageDeps(
    val controller: DownloadSearchController,
    val host: DownloadPageHost
)

private class DownloadPageHost(
    private val context: Context,
    private val parent: H2CO3LauncherUILayout,
    kind: DownloadKind
) : DownloadSearchHost {
    var page: DownloadPage? = null

    val callback: RemoteModVersionPage.DownloadCallback? = when (kind) {
        DownloadKind.MODPACK -> RemoteModVersionPage.DownloadCallback { profile, version, file ->
            Versions.downloadModpackImpl(context, parent, profile, file)
        }
        DownloadKind.MOD -> RemoteModVersionPage.DownloadCallback { profile, version, file ->
            DownloadPage.downloadAddon(context, profile, version, file, "mods")
        }
        DownloadKind.RESOURCE_PACK -> RemoteModVersionPage.DownloadCallback { profile, version, file ->
            DownloadPage.downloadAddon(context, profile, version, file, "resourcepacks")
        }
        DownloadKind.SHADER_PACK -> RemoteModVersionPage.DownloadCallback { profile, version, file ->
            DownloadPage.downloadAddon(context, profile, version, file, "shaderpacks")
        }
        DownloadKind.WORLD -> null
    }

    override val isChinese: Boolean
        get() = LocaleUtils.isChinese(context)

    override fun localizeCategory(categoryId: String, modrinth: Boolean): String {
        return if (modrinth) {
            AndroidUtils.getLocalizedText(context, "modrinth_category_" + categoryId.replace("-", "_"))
        } else {
            AndroidUtils.getLocalizedText(context, "curse_category_" + categoryId)
        }
    }

    override fun openAddon(mod: RemoteMod) {
        val currentPage = page ?: return
        val infoPage = RemoteModInfoPage(
            context,
            PageManager.PAGE_ID_TEMP,
            parent,
            R.layout.page_download_addon_info,
            currentPage,
            mod,
            currentPage.getProfileVersion(),
            callback
        )
        DownloadPageManager.instance?.showTempPage(infoPage)
    }

    override fun installModpack() {
        Versions.importModpack(context, parent)
    }
}

/**
 * Compose replacement for the legacy download search page and its mod,
 * modpack, resource-pack, shader-pack and world subclasses.
 */
class DownloadPage private constructor(
    context: Context,
    id: Int,
    parent: H2CO3LauncherUILayout,
    private val deps: DownloadPageDeps
) : H2CO3LauncherCommonPage(
    context,
    id,
    parent,
    ComposePage.createView(context) {
        DownloadSearchScreen(controller = deps.controller)
    }
), ManageUI.VersionLoadable {

    init {
        deps.host.page = this
    }

    fun getRepository(): RemoteModRepository = deps.controller.currentRepository

    fun getLocalizedCategory(category: String): String {
        return deps.controller.localizeCategory(category)
    }

    fun getProfileVersion(): Profile.ProfileVersion? = deps.controller.profileVersion

    override fun loadVersion(profile: Profile?, version: String?) {
        deps.controller.profileVersion = Profile.ProfileVersion(profile, version)
    }

    override fun refresh(vararg param: Any?): Task<*>? = null

    override fun onDestroy() {
        deps.controller.dispose()
        super.onDestroy()
    }

    companion object {
        fun createModpack(context: Context, id: Int, parent: H2CO3LauncherUILayout): DownloadPage {
            return create(context, id, parent, DownloadKind.MODPACK)
        }

        fun createMod(context: Context, id: Int, parent: H2CO3LauncherUILayout): DownloadPage {
            return create(context, id, parent, DownloadKind.MOD)
        }

        fun createResourcePack(context: Context, id: Int, parent: H2CO3LauncherUILayout): DownloadPage {
            return create(context, id, parent, DownloadKind.RESOURCE_PACK)
        }

        fun createShaderPack(context: Context, id: Int, parent: H2CO3LauncherUILayout): DownloadPage {
            return create(context, id, parent, DownloadKind.SHADER_PACK)
        }

        fun createWorld(context: Context, id: Int, parent: H2CO3LauncherUILayout): DownloadPage {
            return create(context, id, parent, DownloadKind.WORLD)
        }

        private fun create(
            context: Context,
            id: Int,
            parent: H2CO3LauncherUILayout,
            kind: DownloadKind
        ): DownloadPage {
            val host = DownloadPageHost(context, parent, kind)
            val controller = DownloadSearchController(host, kind)
            return DownloadPage(context, id, parent, DownloadPageDeps(controller, host))
        }

        fun downloadAddon(
            context: Context,
            profile: Profile,
            version: String?,
            file: RemoteMod.Version,
            subdirectoryName: String
        ) {
            val resolvedVersion = version ?: profile.selectedVersion
            val runDirectory: Path = if (profile.repository.hasVersion(resolvedVersion)) {
                profile.repository.getRunDirectory(resolvedVersion).toPath()
            } else {
                profile.repository.baseDirectory.toPath()
            }

            val dialog = DownloadAddonDialog(context, file.file.filename) { name ->
                val dest = runDirectory.resolve(subdirectoryName).resolve(name)
                val managerContext = DownloadPageManager.instance?.context ?: context
                val taskListPane = TaskDialog(
                    managerContext,
                    TaskCancellationAction(Consumer<TaskDialog> { dialog -> dialog.dismissDialog() })
                )
                Schedulers.androidUIThread().execute {
                    val executor = Task.composeAsync {
                        val task = FileDownloadTask(
                            NetworkUtils.toURL(file.file.url),
                            dest.toFile()
                        )
                        task.setName(file.name)
                        task
                    }.whenComplete(Schedulers.androidUIThread()) { exception ->
                        if (exception != null) {
                            if (exception is CancellationException) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.message_cancelled),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                val builder = H2CO3MaterialDialog(context)
                                builder.setCancelable(false)
                                builder.setTitle(context.getString(R.string.install_failed_downloading))
                                builder.setMessage(
                                    DownloadProviders.localizeErrorMessage(context, exception)
                                )
                                builder.setNegativeButton(
                                    context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                                    null
                                )
                                builder.create().show()
                            }
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.install_success),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }.executor()
                    taskListPane.setExecutor(executor)
                    taskListPane.createDialog()
                    executor.start()
                }
            }
            dialog.show()
        }
    }
}
