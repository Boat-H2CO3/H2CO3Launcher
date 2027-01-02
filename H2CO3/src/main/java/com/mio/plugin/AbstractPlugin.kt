package com.mio.plugin

import android.content.Context
import org.koishi.launcher.h2co3.H2CO3LauncherApplication

/**
 * 插件基类：统一列表懒初始化、插件扫描遍历（PluginManager.enabledApps）与刷新流程。
 * 子类（Kotlin object）实现 [parse] 解析各自 meta-data，通过 [items] 访问解析结果；
 * 对外属性由子类以 @JvmStatic 暴露（委托到 [items]），保持 Java 侧静态调用兼容。
 *
 * 线程安全沿袭 H2CO3 旧 RendererPlugin 的修复模式：[isInit] 用 @Volatile，[init] 加
 * @Synchronized，且先把解析结果填入列表、最后才置 [isInit]，避免另一线程看到已初始化
 * 却读到空列表。
 */
abstract class AbstractPlugin<T> {

    /** 解析结果（懒初始化：首次访问时扫描已启用的插件应用） */
    protected val items: MutableList<T> = mutableListOf()
        get() {
            if (!isInit && !initializing) {
                init(H2CO3LauncherApplication.getAppContext())
            }
            return field
        }

    @Volatile
    private var isInit = false

    /** 初始化进行中：onInit/parse 访问 items 时不得再次触发 init（否则递归 StackOverflowError） */
    @Volatile
    private var initializing = false

    @Synchronized
    fun init(context: Context) {
        if (isInit || initializing) return
        initializing = true
        try {
            onInit(context)
            PluginManager.enabledApps(context).forEach {
                parse(it)
            }
            isInit = true
        } finally {
            initializing = false
        }
    }

    @Synchronized
    fun refresh(context: Context) {
        initializing = true
        try {
            items.clear()
            isInit = false
            onInit(context)
            PluginManager.enabledApps(context).forEach {
                parse(it)
            }
            isInit = true
        } finally {
            initializing = false
        }
    }

    /** 解析前的准备（如内置条目），默认无操作 */
    protected open fun onInit(context: Context) {}

    protected abstract fun parse(app: PluginManager.PluginApp)
}