package org.koishi.launcher.h2co3launcher.plugins

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools

object RendererPlugin {
    data class Renderer(
        val name: String,
        val des: String,
        val glName: String,
        val eglName: String,
        val path: String,
        val h2co3Env: List<String>,
        val compatEnv: List<String>
    )

    @Volatile
    private var isInit = false
    private const val PACKAGE_FLAGS =
        PackageManager.GET_META_DATA or PackageManager.GET_SHARED_LIBRARY_FILES

    private val _rendererList: MutableList<Renderer> = mutableListOf()

    @JvmStatic
    val rendererList: MutableList<Renderer>
        get() {
            if (!isInit) {
                init(H2CO3LauncherTools.CONTEXT)
            }
            return _rendererList
        }

    @JvmStatic
    var selected: Renderer? = null

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (isInit) return
        val parsed = mutableListOf<Renderer>()
        val queryIntentActivities =
            context.packageManager.queryIntentActivities(Intent("android.intent.action.MAIN"), PACKAGE_FLAGS)
        queryIntentActivities.forEach {
            parse(it.activityInfo.applicationInfo, parsed)
        }
        _rendererList.addAll(parsed)
        isInit = true
    }

    @JvmStatic
    fun isAvailable(): Boolean {
        return rendererList.isNotEmpty()
    }

    private fun parse(info: ApplicationInfo, target: MutableList<Renderer>) {
        if (info.flags and ApplicationInfo.FLAG_SYSTEM == 0) {
            val metaData = info.metaData ?: return
            if (metaData.getBoolean("h2co3LauncherPlugin", false)) {
                val rendererString = metaData.getString("renderer") ?: return
                val des = metaData.getString("des") ?: return
                val h2co3EnvString = metaData.getString("h2co3Env") ?: return
                val compatEnvString = metaData.getString("pojavEnv") ?: return
                val nativeLibraryDir = info.nativeLibraryDir ?: return
                val renderer = rendererString.split(":")
                if (renderer.size < 3) return
                val h2co3Env = h2co3EnvString.split(":")
                val compatEnv = compatEnvString.split(":")
                target.add(
                    Renderer(
                        renderer[0],
                        des,
                        renderer[1],
                        renderer[2],
                        nativeLibraryDir,
                        h2co3Env,
                        compatEnv
                    )
                )
            }
        }
    }
}