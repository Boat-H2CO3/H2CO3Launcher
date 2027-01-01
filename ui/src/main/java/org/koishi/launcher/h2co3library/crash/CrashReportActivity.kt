package org.koishi.launcher.h2co3library.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.FileProvider
import org.koishi.launcher.h2co3library.R
import org.koishi.launcher.h2co3library.component.BaseActivity
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files

/**
 * Pure Compose crash report activity. Preserves FLAG_SECURE, config check,
 * and CrashReporter restart/close semantics.
 */
class CrashReportActivity : BaseActivity() {

    private var config: CrashReporterConfig? = null
    private var errorInformation: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        val cfg = CrashReporter.getConfigFromIntent(intent)
        if (cfg == null) {
            finish()
            return
        }
        config = cfg
        errorInformation = CrashReporter.getAllErrorDetailsFromIntent(this, intent)

        setContentView(
            createCrashComposeView(this) {
                CrashScreenLayout(
                    title = getString(R.string.crash_reporter_title),
                    errorText = errorInformation,
                    hintText = null,
                    loading = false,
                    onRestart = { cfg.let { c -> CrashReporter.restartApplication(this, c) } },
                    onClose = { cfg.let { c -> CrashReporter.closeApplication(this, c) } },
                    onCopy = { copyErrorToClipboard() },
                    onShare = { shareError() }
                )
            }
        )
    }

    private fun shareError() {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND)
            val file = File.createTempFile("crash_report", ".txt")
            Files.write(file.toPath(), errorInformation.toByteArray(StandardCharsets.UTF_8))
            val uri: Uri = FileProvider.getUriForFile(
                this,
                getString(R.string.file_browser_provider),
                file
            )
            sendIntent.type = "text/plain"
            sendIntent.putExtra(Intent.EXTRA_STREAM, uri)
            sendIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(sendIntent, getString(R.string.crash_reporter_share)))
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    private fun copyErrorToClipboard() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard != null) {
            val clip = ClipData.newPlainText(null, errorInformation)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, R.string.crash_reporter_toast, Toast.LENGTH_SHORT).show()
        }
    }
}
