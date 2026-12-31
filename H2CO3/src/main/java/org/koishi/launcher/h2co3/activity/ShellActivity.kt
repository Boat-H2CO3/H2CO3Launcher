package org.koishi.launcher.h2co3.activity

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.shell.ShellScreen
import org.koishi.launcher.h2co3.util.ShellUtil
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import org.koishi.launcher.h2co3library.component.BaseActivity
import java.io.File

/**
 * Compose terminal page backed by [ShellUtil].
 */
class ShellActivity : BaseActivity() {

    private var logText by mutableStateOf("")
    private var shellUtil: ShellUtil? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logText = "Welcome to use H2CO3Launcher!\n" +
            "Here is the shell command line!\n"

        setContentView(
            ComposePage.createView(this) {
                ShellScreen(
                    log = logText,
                    onCommand = { command -> submitCommand(command) }
                )
            }
        )
        showMessageListView()

        shellUtil = ShellUtil(
            File(H2CO3LauncherTools.FILES_DIR).parent,
            ShellUtil.Callback { output ->
                runOnUiThread { appendLog("\t" + output + "\n") }
            }
        ).also { it.start() }
    }

    private fun submitCommand(command: String) {
        appendLog("->" + command + "\n")
        if (command.contains("clear")) {
            logText = ""
            return
        }
        shellUtil?.append(command)
    }

    private fun appendLog(text: String) {
        logText += text
    }

    override fun onDestroy() {
        super.onDestroy()
        shellUtil?.interrupt()
    }
}
