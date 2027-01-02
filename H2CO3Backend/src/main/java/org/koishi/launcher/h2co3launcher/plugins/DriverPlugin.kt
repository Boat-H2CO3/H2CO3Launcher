package org.koishi.launcher.h2co3launcher.plugins

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools

object DriverPlugin {
    const val DEFAULT_DRIVER_LIB = "libvulkan_freedreno.so"
    const val GPU_ADRENO = "adreno"
    const val GPU_MALI = "mali"
    const val GPU_ANY = "any"

    data class Driver(val driver: String, val path: String, val lib: String = DEFAULT_DRIVER_LIB, val gpu: String = GPU_ADRENO)

    @Volatile
    private var isInit = false
    private const val PACKAGE_FLAGS =
        PackageManager.GET_META_DATA or PackageManager.GET_SHARED_LIBRARY_FILES
    private val _driverList = mutableListOf<Driver>()

    @JvmStatic
    val driverList: MutableList<Driver>
        get() {
            ensureInit()
            return _driverList
        }

    @JvmStatic
    var selected: Driver = Driver("Turnip", "")

    private fun ensureInit() {
        if (!isInit) {
            init(H2CO3LauncherTools.CONTEXT)
        }
    }

    @JvmStatic
    @Synchronized
    @SuppressLint("QueryPermissionsNeeded")
    fun init(context: Context) {
        if (isInit) return
        val parsed = mutableListOf(Driver("Turnip", context.applicationInfo.nativeLibraryDir))
        val queryIntentActivities =
            context.packageManager.queryIntentActivities(Intent("android.intent.action.MAIN"),
                PACKAGE_FLAGS
            )
        queryIntentActivities.forEach {
            parse(it.activityInfo.applicationInfo, parsed)
        }
        _driverList.clear()
        _driverList.addAll(parsed)
        selected = _driverList[0]
        isInit = true
    }

    private fun parse(info: ApplicationInfo, target: MutableList<Driver>) {
        if (info.flags and ApplicationInfo.FLAG_SYSTEM == 0) {
            val metaData = info.metaData ?: return
            if (metaData.getBoolean("h2co3LauncherPlugin", false)) {
                val driver = metaData.getString("driver") ?: return
                val nativeLibraryDir = info.nativeLibraryDir
                target.add(
                    Driver(
                        driver,
                        nativeLibraryDir,
                        metaData.getString("driverLib") ?: DEFAULT_DRIVER_LIB,
                        metaData.getString("driverGpu") ?: GPU_ADRENO
                    )
                )
            }
        }
    }
}