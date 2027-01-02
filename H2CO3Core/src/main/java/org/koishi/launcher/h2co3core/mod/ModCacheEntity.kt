package org.koishi.launcher.h2co3core.mod

/**
 * 模组仓库远程查询结果缓存条目。
 * 列名与上游 Room 表保持一致；json 为 NULL 表示负缓存（远程确认未命中）。
 * H2CO3 无 androidx.room，以框架自带 SQLite 等价实现，故不带 Room 注解。
 */
data class ModCacheEntity(
    val key: String,
    val time: Long,
    val ttl: Long,
    val json: String?,
)