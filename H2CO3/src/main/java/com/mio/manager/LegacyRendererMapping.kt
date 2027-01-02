package com.mio.manager

import com.mio.data.Renderer

/**
 * H2CO3 旧配置渲染器枚举（H2CO3LauncherConfig.Renderer，config.json 存 ordinal）到新
 * [Renderer] ID 的映射。只读旧枚举语义，按 ordinal 与枚举名双入口，不反向依赖配置类，
 * 便于纯 JVM 单测与启动接线复用。
 *
 * 旧枚举声明顺序（ordinal）：
 * 0 RENDERER_GL4ES、1 RENDERER_VIRGL、2 RENDERER_VGPU、3 RENDERER_ZINK、
 * 4 RENDERER_FREEDRENO、5 RENDERER_GL4ESPLUS、6 RENDERER_CUSTOM、7 RENDERER_MOBILEGLUES。
 *
 * GL4ESPLUS（libgl4es_plus.so）映射到独立内置项 [Renderer.ID_GL4ESPLUS]，与 NGGL4ES
 * （libng_gl4es.so）库不同，不做近似映射以免换掉用户已选渲染器；其启动 env 由启动接线
 * 按 H2CO3 旧 GL4ESPLUS 分支注入。CUSTOM（libCustom.so，用户自定义）无固定内置对应，
 * 返回 null，由调用方保留自定义插件路径或回落默认。
 */
object LegacyRendererMapping {

    const val ORDINAL_GL4ES = 0
    const val ORDINAL_VIRGL = 1
    const val ORDINAL_VGPU = 2
    const val ORDINAL_ZINK = 3
    const val ORDINAL_FREEDRENO = 4
    const val ORDINAL_GL4ESPLUS = 5
    const val ORDINAL_CUSTOM = 6
    const val ORDINAL_MOBILEGLUES = 7

    /** 按旧枚举 ordinal 映射到新 Renderer ID；CUSTOM 或越界 ordinal 返回 null */
    fun idForOrdinal(ordinal: Int): String? = when (ordinal) {
        ORDINAL_GL4ES -> Renderer.ID_GL4ES
        ORDINAL_VIRGL -> Renderer.ID_VIRGL
        ORDINAL_VGPU -> Renderer.ID_VGPU
        ORDINAL_ZINK -> Renderer.ID_ZINK
        ORDINAL_FREEDRENO -> Renderer.ID_FREEDRENO
        ORDINAL_GL4ESPLUS -> Renderer.ID_GL4ESPLUS
        ORDINAL_MOBILEGLUES -> Renderer.ID_MOBILEGLUES
        else -> null
    }

    /** 按旧枚举名（如 "RENDERER_GL4ES"）映射到新 Renderer ID；CUSTOM 或未知名称返回 null */
    fun idForLegacyName(name: String): String? = when (name) {
        "RENDERER_GL4ES" -> Renderer.ID_GL4ES
        "RENDERER_VIRGL" -> Renderer.ID_VIRGL
        "RENDERER_VGPU" -> Renderer.ID_VGPU
        "RENDERER_ZINK" -> Renderer.ID_ZINK
        "RENDERER_FREEDRENO" -> Renderer.ID_FREEDRENO
        "RENDERER_GL4ESPLUS" -> Renderer.ID_GL4ESPLUS
        "RENDERER_MOBILEGLUES" -> Renderer.ID_MOBILEGLUES
        else -> null
    }
}