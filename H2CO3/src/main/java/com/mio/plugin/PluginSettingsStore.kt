package com.mio.plugin

import android.content.Context
import android.content.SharedPreferences

/**
 * 插件相关设置的 SharedPreferences 持久化入口，等价替代 FCL 上游的 appSettingsDataStore。
 * 统一落在 "plugin_settings" 文件，各模块以独立键存放 JSON 串（Gson 序列化）。
 * 写入用 apply（内存同步、磁盘异步），与上游 DataStore 的异步落盘语义一致；
 * 扫描与读取在非主线程进行，使用 application context。
 */
internal object PluginSettingsStore {
    private const val PREFS_NAME = "plugin_settings"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getString(context: Context, key: String): String? =
        prefs(context).getString(key, null)

    fun putString(context: Context, key: String, value: String) {
        prefs(context).edit().putString(key, value).apply()
    }
}