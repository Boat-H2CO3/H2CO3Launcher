package org.koishi.launcher.h2co3.welcome

import android.content.Context
import androidx.annotation.StringRes
import org.koishi.launcher.h2co3.ui.R
import org.koishi.launcher.h2co3.util.RuntimeUtils
import org.koishi.launcher.h2co3core.message.H2CO3MessageManager
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.util.platform.Architecture
import org.koishi.launcher.h2co3core.util.LocaleUtils
import org.koishi.launcher.h2co3core.util.io.FileUtils
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Steps of the first-launch welcome flow. Replaces the former
 * navigation-graph based Welcome/Eula/Permission/Install fragments.
 */
sealed interface WelcomeStep {
    data object Welcome : WelcomeStep
    data object Eula : WelcomeStep
    data object Permission : WelcomeStep
    data object Install : WelcomeStep
}

/**
 * Runtime components that must be installed/updated before entering the main
 * launcher. Order matches the legacy install screen.
 */
enum class RuntimeItem(@StringRes val titleRes: Int) {
    CACIO(R.string.splash_runtime_cacio),
    CACIO_11(R.string.splash_runtime_cacio11),
    CACIO_17(R.string.splash_runtime_cacio17),
    JNA(R.string.splash_runtime_jna),
    LWJGL(R.string.splash_runtime_lwjgl),
    JAVA_8(R.string.splash_runtime_java8),
    JAVA_11(R.string.splash_runtime_java11),
    JAVA_17(R.string.splash_runtime_java17),
    JAVA_21(R.string.splash_runtime_java21),
    JAVA_25(R.string.splash_runtime_java25);

    /** FCL does not publish a 32-bit x86 build of the Java 25 runtime. */
    fun isSupported(): Boolean =
        this != JAVA_25 || Architecture.getDeviceArchitecture() != Architecture.ARCH_X86

    fun isLatest(): Boolean = try {
        when (this) {
            CACIO -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.CACIOCAVALLO_8_DIR,
                "/assets/runtime/caciocavallo"
            )
            CACIO_11 -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.CACIOCAVALLO_11_DIR,
                "/assets/runtime/caciocavallo11"
            )
            CACIO_17 -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.CACIOCAVALLO_17_DIR,
                "/assets/runtime/caciocavallo17"
            )
            JNA -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.JNA_PATH,
                "/assets/runtime/jna"
            )
            LWJGL -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.LWJGL_DIR + "-h2co3",
                "/assets/runtime/lwjgl-h2co3"
            )
            JAVA_8 -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.JAVA_8_PATH,
                "/assets/runtime/java/jre8"
            )
            JAVA_11 -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.JAVA_11_PATH,
                "/assets/runtime/java/jre11"
            )
            JAVA_17 -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.JAVA_17_PATH,
                "/assets/runtime/java/jre17"
            )
            JAVA_21 -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.JAVA_21_PATH,
                "/assets/runtime/java/jre21"
            )
            JAVA_25 -> RuntimeUtils.isLatest(
                H2CO3LauncherTools.JAVA_25_PATH,
                "/assets/runtime/java/jre25"
            )
        }
    } catch (e: IOException) {
        showRuntimeError(e)
        false
    }

    /**
     * Installs/updates this runtime item on a worker thread. Returns true on
     * success; failures leave the existing installation state untouched so a
     * retry is possible.
     */
    fun install(context: Context): Boolean = try {
        when (this) {
            CACIO -> RuntimeUtils.install(
                context,
                H2CO3LauncherTools.CACIOCAVALLO_8_DIR,
                "runtime/caciocavallo"
            )
            CACIO_11 -> RuntimeUtils.install(
                context,
                H2CO3LauncherTools.CACIOCAVALLO_11_DIR,
                "runtime/caciocavallo11"
            )
            CACIO_17 -> RuntimeUtils.install(
                context,
                H2CO3LauncherTools.CACIOCAVALLO_17_DIR,
                "runtime/caciocavallo17"
            )
            JNA -> RuntimeUtils.installJna(
                context,
                H2CO3LauncherTools.JNA_PATH,
                "runtime/jna"
            )
            LWJGL -> RuntimeUtils.install(
                context,
                H2CO3LauncherTools.LWJGL_DIR + "-h2co3",
                "runtime/lwjgl-h2co3"
            )
            JAVA_8 -> RuntimeUtils.installJava(
                context,
                H2CO3LauncherTools.JAVA_8_PATH,
                "runtime/java/jre8"
            )
            JAVA_11 -> RuntimeUtils.installJava(
                context,
                H2CO3LauncherTools.JAVA_11_PATH,
                "runtime/java/jre11"
            )
            JAVA_17 -> RuntimeUtils.installJava(
                context,
                H2CO3LauncherTools.JAVA_17_PATH,
                "runtime/java/jre17"
            )
            JAVA_21 -> RuntimeUtils.installJava(
                context,
                H2CO3LauncherTools.JAVA_21_PATH,
                "runtime/java/jre21"
            )
            JAVA_25 -> RuntimeUtils.installJava(
                context,
                H2CO3LauncherTools.JAVA_25_PATH,
                "runtime/java/jre25"
            )
        }
        true
    } catch (e: IOException) {
        e.printStackTrace()
        false
    }

    companion object {
        private fun showRuntimeError(e: IOException) {
            val message = e.message ?: return
            Schedulers.androidUIThread().execute {
                H2CO3LauncherTools.showMessage(
                    H2CO3MessageManager.NotificationItem.Type.ERROR,
                    message
                )
            }
        }
    }
}

object WelcomeRuntime {
    /**
     * Checks all runtime components. Must be called off the main thread
     * because it reads version files/resources.
     */
    fun checkAll(): Map<RuntimeItem, Boolean> =
        RuntimeItem.entries.filter { it.isSupported() }.associateWith { it.isLatest() }

    /**
     * Writes the default JVM resolv.conf when missing, preserving the legacy
     * locale-dependent DNS selection.
     */
    fun ensureResolvConf() {
        try {
            val resolvConf = File(H2CO3LauncherTools.JAVA_PATH, "resolv.conf")
            if (!resolvConf.exists()) {
                val nameserver = if (
                    LocaleUtils.getSystemLocale().displayName == Locale.CHINA.displayName
                ) {
                    "nameserver 8.8.8.8\nnameserver 8.8.4.4"
                } else {
                    "nameserver 1.1.1.1\nnameserver 1.0.0.1"
                }
                FileUtils.writeText(resolvConf, nameserver)
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }
}
