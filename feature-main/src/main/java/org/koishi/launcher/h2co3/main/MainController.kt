package org.koishi.launcher.h2co3.main

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.feature.main.R
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.setting.Profile
import org.koishi.launcher.h2co3.setting.Profiles
import org.koishi.launcher.h2co3.upgrade.Announcement
import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.download.LibraryAnalyzer
import org.koishi.launcher.h2co3core.event.Event
import org.koishi.launcher.h2co3core.fakefx.beans.value.ChangeListener
import org.koishi.launcher.h2co3core.mod.RemoteMod
import org.koishi.launcher.h2co3core.mod.RemoteModRepository
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.io.HttpRequest
import org.koishi.launcher.h2co3core.util.function.ExceptionalConsumer
import java.io.IOException
import java.util.concurrent.Callable
import java.util.function.Consumer
import java.util.logging.Level
import java.util.stream.Stream

/**
 * Controller for the Compose main screen: announcement, selected version and
 * avatar refresh state. Legacy account/version dialogs and game launch stay in
 * the app-side [MainHost].
 */
class MainController(
    private val context: Context,
    private val host: MainHost
) {
    companion object {
        const val ANNOUNCEMENT_URL =
            "https://raw.githubusercontent.com/Boat-H2CO3/H2CO3Launcher-Repo/refs/heads/main/res/announcement_v2.txt"
        const val ANNOUNCEMENT_URL_CN =
            "https://gitee.com/cainiaohanhanyai/H2CO3Launcher-Repo/raw/main/res/announcement_v2.txt"
    }

    var announcement by mutableStateOf<Announcement?>(null)
        private set
    var announcementTitle by mutableStateOf("")
        private set
    var announcementContent by mutableStateOf("")
        private set
    var announcementDate by mutableStateOf("")
        private set

    var versionName by mutableStateOf(context.getString(R.string.version_no_version))
        private set
    var versionHint by mutableStateOf("")
        private set
    var versionIcon by mutableStateOf<Drawable?>(null)
        private set
    var versionLoading by mutableStateOf(false)
        private set

    var avatarRevision by mutableIntStateOf(0)
        private set

    private var initialized = false
    private var disposed = false
    private var selectedVersionListener: ChangeListener<String>? = null
    private var currentProfile: Profile? = null
    private var iconListener: Consumer<Event>? = null
    private var versionGeneration = 0
    private var announcementRequested = false

    fun initialize() {
        if (initialized) return
        initialized = true
        setupRemoteMod()
        setupVersionDisplay()
        checkAnnouncement()
    }

    fun dispose() {
        disposed = true
        versionGeneration++
        selectedVersionListener?.let { Profiles.selectedVersionProperty().removeListener(it) }
        selectedVersionListener = null
        iconListener = null
    }

    fun showAccountDialog() = host.showAccountDialog()

    fun showVersionDialog() = host.showVersionDialog()

    fun launchGame() = host.launchGame()

    fun startJarExecutor() = host.startJarExecutor()

    fun showJarExecuteDialog() = host.showJarExecuteDialog()

    fun hideAnnouncement() {
        val current = announcement ?: return
        current.hide(context)
        announcement = null
        announcementTitle = ""
        announcementContent = ""
        announcementDate = ""
    }

    fun refreshAvatar(account: Account) {
        Schedulers.androidUIThread().execute {
            if (!disposed && Accounts.getSelectedAccount() === account) {
                avatarRevision++
            }
        }
    }

    private fun setupRemoteMod() {
        RemoteMod.registerEmptyRemoteMod(
            RemoteMod(
                "",
                "",
                context.getString(R.string.mods_broken_dependency_title),
                context.getString(R.string.mods_broken_dependency_desc),
                ArrayList<String>(),
                "",
                "",
                object : RemoteMod.IMod {
                    @Throws(IOException::class)
                    override fun loadDependencies(modRepository: RemoteModRepository): List<RemoteMod> {
                        throw IOException()
                    }

                    @Throws(IOException::class)
                    override fun loadVersions(modRepository: RemoteModRepository): Stream<RemoteMod.Version> {
                        throw IOException()
                    }

                    @Throws(IOException::class)
                    override fun loadScreenshots(modRepository: RemoteModRepository): List<RemoteMod.Screenshot> {
                        throw IOException()
                    }
                }
            )
        )
    }

    private fun setupVersionDisplay() {
        val listener = ChangeListener<String> { _, _, newValue -> loadVersion(newValue) }
        selectedVersionListener = listener
        Profiles.selectedVersionProperty().addListener(listener)
        loadVersion(Profiles.getSelectedVersion())
    }

    private fun loadVersion(version: String?) {
        Schedulers.androidUIThread().execute {
            if (disposed) return@execute
            loadVersionOnUi(version)
        }
    }

    private fun loadVersionOnUi(version: String?) {
        val generation = ++versionGeneration
        versionLoading = true

        val selectedProfile = Profiles.getSelectedProfile()
        if (selectedProfile !== currentProfile) {
            currentProfile = selectedProfile
            iconListener = null
            if (selectedProfile != null) {
                iconListener = selectedProfile.getRepository().onVersionIconChanged.registerWeak(
                    Consumer { _ ->
                        if (!disposed) loadVersion(Profiles.getSelectedVersion())
                    }
                )
            }
        }

        if (version != null && selectedProfile != null &&
            selectedProfile.getRepository().hasVersion(version)
        ) {
            val repository = selectedProfile.getRepository()
            Schedulers.defaultScheduler().execute {
                var game: String?
                try {
                    game = repository.getGameVersion(version)
                        .orElse(context.getString(R.string.feature_main_message_unknown))
                } catch (e: Exception) {
                    game = null
                }
                if (game == null) {
                    Schedulers.androidUIThread().execute {
                        if (!disposed && generation == versionGeneration) {
                            versionLoading = false
                        }
                    }
                    return@execute
                }

                val libraries = StringBuilder(game)
                val analyzer = LibraryAnalyzer.analyze(
                    repository.getResolvedPreservingPatchesVersion(version),
                    repository.getGameVersion(version).orElse(null)
                )
                for (mark in analyzer) {
                    val libraryId = mark.libraryId
                    val libraryVersion = mark.libraryVersion
                    if (libraryId == LibraryAnalyzer.LibraryType.MINECRAFT.patchId) continue
                    val key = "install_installer_" + libraryId.replace("-", "_")
                    if (AppEnv.hasString(key)) {
                        libraries.append(", ").append(AppEnv.getString(key))
                        if (libraryVersion != null) {
                            libraries.append(": ")
                                .append(libraryVersion.replace(Regex("(?i)$libraryId"), ""))
                        }
                    }
                }

                val drawable = repository.getVersionIconImage(version)
                Schedulers.androidUIThread().execute {
                    if (disposed || generation != versionGeneration) return@execute
                    versionLoading = false
                    versionName = version
                    versionHint = libraries.toString()
                    versionIcon = drawable
                }
            }
        } else {
            versionLoading = false
            versionName = context.getString(R.string.version_no_version)
            versionHint = context.getString(R.string.feature_main_version_manage)
            versionIcon = null
        }
    }

    private fun checkAnnouncement() {
        if (announcementRequested) return
        announcementRequested = true
        try {
            val url = if (LocaleUtils.isChinese(context)) ANNOUNCEMENT_URL_CN else ANNOUNCEMENT_URL
            Task.supplyAsync(Callable {
                HttpRequest.HttpGetRequest.GET(url).getJson(Announcement::class.java)
            }).thenAcceptAsync(
                Schedulers.androidUIThread(),
                ExceptionalConsumer<Announcement, Exception> { result ->
                    if (disposed) return@ExceptionalConsumer
                    if (!result.shouldDisplay(context)) return@ExceptionalConsumer
                    announcementTitle = context.getString(R.string.announcement, result.getDisplayTitle(context))
                    announcementContent = result.getDisplayContent(context)
                    announcementDate = context.getString(R.string.feature_main_update_date, result.getDate())
                    announcement = result
                }
            ).start()
        } catch (e: Exception) {
            Logging.LOG.log(Level.WARNING, "Failed to get announcement!", e)
        }
    }
}
