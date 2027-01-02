package org.koishi.launcher.h2co3.ui.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.game.H2CO3LauncherGameRepository
import org.koishi.launcher.h2co3.game.ManuallyCreatedModpackException
import org.koishi.launcher.h2co3.game.ModpackHelper
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.Modpack
import org.koishi.launcher.h2co3core.mod.server.ServerModpackManifest
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.function.ExceptionalFunction
import org.koishi.launcher.h2co3core.util.io.CompressingUtils
import org.koishi.launcher.h2co3core.util.io.FileUtils
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.concurrent.Callable

sealed interface ModpackInstallSource {
    data class Local(val file: File) : ModpackInstallSource
    data class Remote(val manifest: ServerModpackManifest) : ModpackInstallSource
}

/**
 * App-side actions for the modpack import form: dialogs/toasts, dismissing the
 * page and delegating the actual install task to the legacy installer.
 */
interface ModpackInstallHost {
    fun showToast(message: String)

    fun showAlert(title: String, message: String, onDismiss: (() -> Unit)?)

    fun confirmInstall(title: String, message: String, onConfirm: () -> Unit)

    fun showDescription(title: String, descriptionHtml: String)

    fun installManuallyCreated(
        profile: Profile,
        file: File,
        name: String,
        charset: Charset,
        update: Boolean
    )

    fun installLocal(
        profile: Profile,
        updateVersion: String?,
        file: File,
        modpack: Modpack,
        name: String,
        update: Boolean
    )

    fun installRemote(
        profile: Profile,
        updateVersion: String?,
        manifest: ServerModpackManifest,
        modpack: Modpack,
        name: String,
        update: Boolean
    )

    fun dismiss()
}

/**
 * Shared state and validation for importing a local or remote modpack: manifest
 * loading, manually-created modpack fallback, name validation and install task
 * dispatch.
 */
class ModpackInstallController(
    private val host: ModpackInstallHost,
    private val profile: Profile,
    private val updateVersion: String?,
    private val source: ModpackInstallSource
) {
    var loading by mutableStateOf(true)
        private set
    var loaded by mutableStateOf(false)
        private set

    var nameInput by mutableStateOf("")
        private set
    val nameEnabled: Boolean = updateVersion == null

    var modpackName by mutableStateOf("")
        private set
    var modpackVersion by mutableStateOf("")
        private set
    var modpackAuthor by mutableStateOf("")
        private set
    var describeVisible by mutableStateOf(false)
        private set

    private var descriptionHtml: String? = null
    private var installAsVersion = true
    private var isManuallyCreated = false
    private var modpackFile: File? = null
    private var charset: Charset? = null
    private var manifest: Modpack? = null
    private var modpack: Modpack? = null
    private var loadedOnce = false
    private var disposed = false

    fun load() {
        if (disposed || loadedOnce) return
        loadedOnce = true
        when (val current = source) {
            is ModpackInstallSource.Local -> loadLocal(current.file)
            is ModpackInstallSource.Remote -> loadRemote(current.manifest)
        }
    }

    fun updateName(value: String) {
        if (nameEnabled) {
            nameInput = value
        }
    }

    fun onInstallClick() {
        if (disposed) return
        host.confirmInstall(
            AppEnv.getString("modpack_download_warn_title"),
            AppEnv.getString("modpack_download_warn_msg")
        ) {
            performInstall()
        }
    }

    fun onDescribe() {
        if (disposed) return
        val html = descriptionHtml ?: return
        host.showDescription(AppEnv.getString("modpack_description"), html)
    }

    fun dispose() {
        disposed = true
    }

    private fun loadLocal(file: File) {
        modpackFile = file
        loading = true
        loaded = false
        Task.supplyAsync(
            Callable {
                CompressingUtils.findSuitableEncoding(file.toPath())
            }
        ).thenApplyAsync(
            ExceptionalFunction<Charset, Modpack, Exception> { encoding ->
                charset = encoding
                ModpackHelper.readModpackManifest(file.toPath(), encoding)
            }
        ).whenComplete(
            Schedulers.androidUIThread(),
            Task.FinalizedCallbackWithResult<Modpack> { result, exception ->
                if (disposed) return@FinalizedCallbackWithResult
                when {
                    exception is ManuallyCreatedModpackException -> {
                        loading = false
                        loaded = true
                        modpackName = file.name
                        installAsVersion = false
                        if (updateVersion == null) {
                            nameInput = FileUtils.getNameWithoutExtension(file)
                        }
                        manifest = null
                        isManuallyCreated = true
                        describeVisible = false
                        host.showAlert(
                            AppEnv.getString("install_modpack"),
                            AppEnv.getString("modpack_type_manual_warning")
                        ) {
                            host.dismiss()
                        }
                    }

                    exception != null -> {
                        loading = false
                        loaded = false
                        host.showAlert(
                            AppEnv.getString("message_error"),
                            AppEnv.getString("modpack_task_install_error")
                        ) {
                            host.dismiss()
                        }
                    }

                    result != null -> {
                        loading = false
                        loaded = true
                        manifest = result
                        modpackName = result.name ?: ""
                        modpackVersion = result.version ?: ""
                        modpackAuthor = result.author ?: ""
                        if (updateVersion == null) {
                            nameInput = result.name?.trim() ?: ""
                        }
                        descriptionHtml = result.description ?: ""
                        describeVisible = true
                    }

                    else -> {
                        loading = false
                        loaded = false
                        host.showAlert(
                            AppEnv.getString("message_error"),
                            AppEnv.getString("modpack_task_install_error")
                        ) {
                            host.dismiss()
                        }
                    }
                }
            }
        ).start()
    }

    private fun loadRemote(manifest: ServerModpackManifest) {
        loading = true
        loaded = false
        try {
            modpack = manifest.toModpack(null)
        } catch (e: IOException) {
            loading = false
            loaded = false
            host.showAlert(
                AppEnv.getString("message_error"),
                AppEnv.getString("modpack_type_server_malformed")
            ) {
                host.dismiss()
            }
            return
        }
        loading = false
        loaded = true
        describeVisible = true
        modpackName = manifest.name ?: ""
        modpackVersion = manifest.version ?: ""
        modpackAuthor = manifest.author ?: ""
        nameInput = updateVersion ?: (manifest.name?.trim() ?: "")
        descriptionHtml = manifest.description ?: ""
    }

    private fun performInstall() {
        if (disposed) return
        val name: String
        if (updateVersion != null) {
            name = updateVersion
        } else {
            val str = nameInput
            if (installAsVersion) {
                if (str.isBlank()) {
                    host.showToast(AppEnv.getString("input_not_empty"))
                    return
                }
                if (profile.repository.versionIdConflicts(str)) {
                    host.showToast(AppEnv.getString("install_new_game_already_exists"))
                    return
                }
                if (!H2CO3LauncherGameRepository.isValidVersionId(str)) {
                    host.showToast(AppEnv.getString("install_new_game_malformed"))
                    return
                }
            } else {
                if (str.isBlank()) {
                    host.showToast(AppEnv.getString("input_not_empty"))
                    return
                }
                val conflicts = ModpackHelper.isExternalGameNameConflicts(str) ||
                    Profiles.getProfiles().any { it.name == str }
                if (conflicts) {
                    host.showToast(AppEnv.getString("install_new_game_already_exists"))
                    return
                }
                if (!H2CO3LauncherGameRepository.isValidVersionId(str)) {
                    host.showToast(AppEnv.getString("install_new_game_malformed"))
                    return
                }
            }
            name = str
        }

        if (isManuallyCreated) {
            val file = modpackFile ?: return
            val encoding = charset ?: return
            host.installManuallyCreated(profile, file, name, encoding, updateVersion != null)
            return
        }

        when (val current = source) {
            is ModpackInstallSource.Local -> {
                val file = modpackFile ?: return
                val localModpack = manifest ?: return
                host.installLocal(profile, updateVersion, file, localModpack, name, updateVersion != null)
            }

            is ModpackInstallSource.Remote -> {
                val remoteModpack = modpack ?: return
                host.installRemote(
                    profile,
                    updateVersion,
                    current.manifest,
                    remoteModpack,
                    name,
                    updateVersion != null
                )
            }
        }
    }
}
