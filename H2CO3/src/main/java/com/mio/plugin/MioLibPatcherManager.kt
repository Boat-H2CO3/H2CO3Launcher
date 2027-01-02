package com.mio.plugin

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.koishi.launcher.h2co3.H2CO3LauncherApplication
import org.koishi.launcher.h2co3core.util.gson.JsonUtils

/**
 * MioLibPatcher 管理：启用/禁用与功能开关，SharedPreferences + Gson 持久化
 * （等价替代上游 DataStore 的 plugin_settings.json）。
 * 功能开关对应 MioLibPatcher README 的系统属性，默认全部关闭（与 README 默认一致）；
 * 启用状态默认 true，沿袭原先无条件的 -javaagent 注入行为。
 */
object MioLibPatcherManager {

    /** 持久化模型（对齐上游 PluginPreference 的 miolibpatcher 字段与默认值） */
    private data class PatcherPrefs(
        val enabled: Boolean = true,
        val alc10: Boolean = false,
        val sablerapier: Boolean = true,
        val asmBackport: Boolean = false,
    )

    private const val KEY_PATCHER = "miolibpatcher"

    private val preference = MutableStateFlow(PatcherPrefs())

    @Volatile
    private var loaded = false

    @JvmStatic
    fun isEnabled(): Boolean = snapshot().enabled

    @JvmStatic
    fun isAlc10(): Boolean = snapshot().alc10

    @JvmStatic
    fun isSablerapier(): Boolean = snapshot().sablerapier

    @JvmStatic
    fun isAsmBackport(): Boolean = snapshot().asmBackport

    @JvmStatic
    fun setEnabled(enabled: Boolean) {
        update { it.copy(enabled = enabled) }
    }

    @JvmStatic
    fun setAlc10(enabled: Boolean) {
        update { it.copy(alc10 = enabled) }
    }

    @JvmStatic
    fun setSablerapier(enabled: Boolean) {
        update { it.copy(sablerapier = enabled) }
    }

    @JvmStatic
    fun setAsmBackport(enabled: Boolean) {
        update { it.copy(asmBackport = enabled) }
    }

    /** 启动 JVM 时按开关生成的功能属性参数（完整 -D 参数，启用时由启动器追加）。
     *  ALC10/ASM 后门默认关闭、开启时置属性；Sable Rapier 默认开启（不设置属性），
     *  关闭时设置 false 强制禁用（对应 MioLibPatcher README 的 override 逻辑） */
    @JvmStatic
    fun getJvmOptions(): List<String> {
        val pref = snapshot()
        return buildList {
            if (pref.alc10) add("-Dmiolibpatcher.alc10=true")
            if (!pref.sablerapier) add("-Dmiolibpatcher.sablerapier=false")
            if (pref.asmBackport) add("-Dmiolibpatcher.asmBackport=true")
        }
    }

    /** 首次访问时同步加载持久化配置（小文件，仅一次），与 PluginManager 同模式 */
    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val context = H2CO3LauncherApplication.getAppContext()
            val raw = PluginSettingsStore.getString(context, KEY_PATCHER)
            preference.value = raw?.let {
                runCatching { JsonUtils.GSON.fromJson(it, PatcherPrefs::class.java) }.getOrNull()
            } ?: PatcherPrefs()
            loaded = true
        }
    }

    private fun snapshot(): PatcherPrefs {
        ensureLoaded()
        return preference.value
    }

    private fun update(transform: (PatcherPrefs) -> PatcherPrefs) {
        snapshot()
        preference.update(transform)
        val context = H2CO3LauncherApplication.getAppContext()
        PluginSettingsStore.putString(context, KEY_PATCHER, JsonUtils.GSON.toJson(preference.value))
    }
}