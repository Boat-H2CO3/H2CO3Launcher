package org.koishi.launcher.h2co3.activity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.game.CrashReportAnalyzer
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.Lang
import org.koishi.launcher.h2co3core.util.Logging.LOG
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3core.util.platform.Architecture
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.crash.CrashScreenLayout
import org.koishi.launcher.h2co3library.crash.createCrashComposeView
import java.io.File
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.logging.Level
import java.util.regex.Pattern

/**
 * Pure Compose JVM / game crash page.
 * Keeps process=":crash" (in Manifest), FLAG_SECURE and does not touch
 * launcher in-memory singletons.
 */
class JVMCrashActivity : BaseActivity() {

    companion object {
        private val FABRIC_MOD_ID: Pattern = Pattern.compile("\\{(?<modid>.*?) @ (?<version>.*?)\\}")

        @JvmStatic
        fun startCrashActivity(game: Boolean, context: Context, exitCode: Int, logPath: String?, renderer: String?, java: String?) {
            val intent = Intent(context, JVMCrashActivity::class.java)
            val bundle = Bundle()
            bundle.putBoolean("isGame", game)
            bundle.putInt("exitCode", exitCode)
            bundle.putString("logPath", logPath)
            bundle.putString("renderer", renderer)
            bundle.putString("java", java)
            intent.putExtras(bundle)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private var game: Boolean = false
    private var exitCode: Int = 0
    private var logPath: String = ""
    private var renderer: String = ""
    private var javaVersion: String = ""

    private var titleText by mutableStateOf("")
    private var errorText by mutableStateOf("")
    private var hintText by mutableStateOf("")
    private var loading by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        val extras = intent.extras
        if (extras != null) {
            game = extras.getBoolean("isGame")
            exitCode = extras.getInt("exitCode")
            logPath = extras.getString("logPath").orEmpty()
            renderer = extras.getString("renderer").orEmpty()
            javaVersion = extras.getString("java").orEmpty()
        }

        titleText = if (game) getString(R.string.game_crash_title) + getString(R.string.game_crash_title_add)
        else getString(R.string.jar_executor_crash_title)
        hintText = getString(UiKitR.string.crash_reporter_hint)

        setContentView(
            createCrashComposeView(this) {
                CrashScreenLayout(
                    title = titleText,
                    errorText = errorText,
                    hintText = if (hintText.isBlank()) getString(UiKitR.string.crash_reporter_hint) else hintText,
                    loading = loading,
                    onRestart = { restartApplication() },
                    onClose = { closeApplication() },
                    onCopy = { copyToClipboard() },
                    onShare = { shareLog() }
                )
            }
        )

        loading = true
        CompletableFuture.supplyAsync<String> {
            FileUtils.readText(File(logPath))
        }.whenCompleteAsync({ rawLog, throwable ->
            if (throwable != null || rawLog == null) {
                loading = false
                val cause = throwable?.cause ?: throwable
                LOG.log(Level.WARNING, "Failed to read log file", cause)
                errorText = cause?.message.orEmpty()
                hintText = "Failed to read log file."
                return@whenCompleteAsync
            }
            try {
                buildInitialReport(rawLog)
            } catch (e: Exception) {
                handleInitError(e)
            }
        }, Schedulers.androidUIThread())
    }

    private fun handleInitError(e: Throwable) {
        loading = false
        LOG.log(Level.WARNING, "Failed to read log file", e)
        errorText = e.message.orEmpty()
        hintText = "Failed to read log file."
    }

    private fun buildInitialReport(rawLog: String) {
        var summarize = "Exit Normally, exit code = $exitCode"
        val rawLines = rawLog.split("\n")
        val errorLines = ArrayList<String>(rawLines.size + 10)
        errorLines.add("==================== Basic Information ====================")
        errorLines.add("H2CO3Launcher Version: ${getString(R.string.app_version)}")
        errorLines.add("Architecture: ${Architecture.archAsString(Architecture.getDeviceArchitecture())}")
        errorLines.add("Android SDK: ${Build.VERSION.SDK_INT}")
        errorLines.add("Java Version: $javaVersion")
        errorLines.add("Renderer: $renderer")
        summarize = when {
            exitCode != 0 && StringUtils.containsOne(
                rawLines,
                "Could not create the Java Virtual Machine.",
                "Error occurred during initialization of VM",
                "A fatal exception has occurred. Program will exit."
            ) -> "JVM launch failed, exit code = $exitCode"
            exitCode != 0 || StringUtils.containsOne(rawLines, "Unable to launch") ->
                "Application error, unable to launch, exit code = $exitCode"
            else -> summarize
        }
        errorLines.add("Summarize: $summarize")
        errorLines.add("==================== Basic Information ====================")
        errorLines.add("")
        errorLines.add("")
        errorLines.addAll(rawLines)
        errorText = errorLines.joinToString("\n", postfix = "\n")

        if (game) {
            analyzeCrashReport(rawLog)
        } else {
            loading = false
            hintText = getString(R.string.jar_executor_crash_reason)
        }
    }

    private fun analyzeCrashReport(rawLog: String) {
        loading = true
        CompletableFuture.supplyAsync {
            var keywords: Set<String> = emptySet()
            val crashReport = CrashReportAnalyzer.extractCrashReport(rawLog)
            if (crashReport != null) {
                keywords = CrashReportAnalyzer.findKeywordsFromCrashReport(crashReport)
            }
            Pair(CrashReportAnalyzer.anaylze(rawLog), keywords)
        }.whenCompleteAsync({ pair, exception ->
            loading = false
            if (exception != null) {
                LOG.log(Level.WARNING, "Failed to analyze crash report", exception)
                hintText = getString(R.string.game_crash_reason_unknown)
            } else if (pair != null) {
                val results = pair.first
                val keywords = pair.second
                val stringBuilder = StringBuilder()

                val hasMultipleRules = results.map { it.rule }.distinct().size > 1
                if (hasMultipleRules) {
                    stringBuilder.append(getString(R.string.game_crash_reason_multiple))
                    LOG.log(Level.INFO, "Multiple reasons detected")
                }

                for (result in results) {
                    when (result.rule.name) {
                        "MOD_RESOLUTION_CONFLICT", "MOD_RESOLUTION_MISSING", "MOD_RESOLUTION_COLLECTION" -> {
                            val sourcemod = result.matcher.group("sourcemod")
                            val destmod = result.matcher.group("destmod")
                            stringBuilder.append(
                                AndroidUtils.getLocalizedText(
                                    this,
                                    "game_crash_reason_" + result.rule.name.lowercase(Locale.ROOT),
                                    translateFabricModId(sourcemod),
                                    parseFabricModId(destmod),
                                    parseFabricModId(destmod)
                                )
                            )
                        }
                        "MOD_RESOLUTION_MISSING_MINECRAFT" -> {
                            stringBuilder.append(
                                AndroidUtils.getLocalizedText(
                                    this,
                                    "game_crash_reason_" + result.rule.name.lowercase(Locale.ROOT),
                                    translateFabricModId(result.matcher.group("mod")),
                                    result.matcher.group("version")
                                )
                            )
                        }
                        "TWILIGHT_FOREST_OPTIFINE", "PERFORMANT_FOREST_OPTIFINE", "JADE_FOREST_OPTIFINE" -> {
                            stringBuilder.append(
                                AndroidUtils.getLocalizedText(
                                    this,
                                    "game_crash_reason_mod",
                                    "OptiFine"
                                )
                            )
                        }
                        else -> {
                            val groupValues = result.rule.groupNames.map { groupName ->
                                result.matcher.group(groupName) as Any?
                            }.toTypedArray()
                            stringBuilder.append(
                                AndroidUtils.getLocalizedText(
                                    this,
                                    "game_crash_reason_" + result.rule.name.lowercase(Locale.ROOT).replace(".", "_"),
                                    *groupValues
                                )
                            )
                        }
                    }
                    stringBuilder.append("\n\n")
                    LOG.log(Level.INFO, "Crash cause: ${result.rule}")
                }

                if (results.isEmpty()) {
                    if (keywords.isNotEmpty()) {
                        hintText = AndroidUtils.getLocalizedText(
                            this,
                            "game_crash_reason_stacktrace",
                            keywords.joinToString(", ")
                        )
                    } else {
                        hintText = getString(R.string.game_crash_reason_unknown)
                        LOG.log(Level.INFO, "Crash reason unknown")
                    }
                } else {
                    hintText = stringBuilder.toString()
                }
            }
        }, Schedulers.androidUIThread())
    }

    private fun translateFabricModId(modName: String): String = when (modName) {
        "fabricloader" -> "Fabric"
        "fabric" -> "Fabric API"
        "minecraft" -> "Minecraft"
        else -> modName
    }

    private fun parseFabricModId(modName: String): String {
        val matcher = FABRIC_MOD_ID.matcher(modName)
        return if (matcher.find()) {
            val modid = matcher.group("modid")
            val version = matcher.group("version")
            if ("[*]" == version) {
                AndroidUtils.getLocalizedText(
                    this,
                    "game_crash_reason_mod_resolution_mod_version_any",
                    translateFabricModId(modid)
                )
            } else {
                AndroidUtils.getLocalizedText(
                    this,
                    "game_crash_reason_mod_resolution_mod_version",
                    translateFabricModId(modid),
                    version
                )
            }
        } else {
            translateFabricModId(modName)
        }
    }

    private fun restartApplication() {
        val intent = Intent(this, SplashActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (intent.component != null) {
            intent.action = Intent.ACTION_MAIN
            intent.addCategory(Intent.CATEGORY_LAUNCHER)
        }
        finish()
        startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
        System.exit(10)
    }

    private fun closeApplication() {
        finish()
        android.os.Process.killProcess(android.os.Process.myPid())
        System.exit(10)
    }

    private fun copyToClipboard() {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(null, errorText))
            Toast.makeText(this, UiKitR.string.crash_reporter_toast, Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareLog() {
        try {
            val intent = Intent(Intent.ACTION_SEND)
            val file = File.createTempFile("h2co3Launcher-latest", ".log")
            FileUtils.writeText(file, errorText)
            val uri: Uri = FileProvider.getUriForFile(
                this,
                getString(UiKitR.string.file_browser_provider),
                file
            )
            intent.type = "text/plain"
            intent.putExtra(Intent.EXTRA_STREAM, uri)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(intent, getString(UiKitR.string.crash_reporter_share)))
        } catch (e: Exception) {
            LOG.log(Level.INFO, "Share error: $e")
            Toast.makeText(this, "Error sharing log file.", Toast.LENGTH_SHORT).show()
        }
    }
}
