package org.koishi.launcher.h2co3core.mod

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

/** 按最旧优先取 key 与 json（容量淘汰用）的投影 */
data class ModCacheKeyJson(
    val key: String,
    val json: String?,
)

/**
 * 全同步 DAO：调用方（RemoteModCache）均在后台线程访问，缓存读写失败由
 * RemoteModCache 捕获并降级为直连网络。
 * H2CO3 以框架自带 SQLite 等价上游 Room DAO，方法语义一一对应。
 */
class ModCacheDao(private val db: SQLiteDatabase) {

    fun lookup(key: String): ModCacheEntity? {
        db.query("`cache`", null, "`key` = ?", arrayOf(key), null, null, null).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return ModCacheEntity(
                key = cursor.getString(cursor.getColumnIndexOrThrow("key")),
                time = cursor.getLong(cursor.getColumnIndexOrThrow("time")),
                ttl = cursor.getLong(cursor.getColumnIndexOrThrow("ttl")),
                json = cursor.getColumnIndexOrThrow("json").let { if (cursor.isNull(it)) null else cursor.getString(it) },
            )
        }
    }

    fun touch(key: String, time: Long) {
        db.execSQL("UPDATE `cache` SET `time` = ? WHERE `key` = ?", arrayOf(time, key))
    }

    fun upsert(entity: ModCacheEntity) {
        val values = ContentValues().apply {
            put("key", entity.key)
            put("time", entity.time)
            put("ttl", entity.ttl)
            put("json", entity.json)
        }
        db.insertWithOnConflict("`cache`", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteExpired(now: Long) {
        db.execSQL("DELETE FROM `cache` WHERE ttl != 0 AND time + ttl <= ?", arrayOf(now))
    }

    fun count(): Int {
        db.rawQuery("SELECT COUNT(*) FROM `cache`", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun totalBytes(): Long {
        db.rawQuery("SELECT COALESCE(SUM(LENGTH(json)), 0) FROM `cache`", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    fun oldestFirst(): List<ModCacheKeyJson> {
        val result = ArrayList<ModCacheKeyJson>()
        db.rawQuery("SELECT `key`, json FROM `cache` ORDER BY time ASC", null).use { cursor ->
            val keyIndex = cursor.getColumnIndexOrThrow("key")
            val jsonIndex = cursor.getColumnIndexOrThrow("json")
            while (cursor.moveToNext()) {
                result.add(
                    ModCacheKeyJson(
                        key = cursor.getString(keyIndex),
                        json = if (cursor.isNull(jsonIndex)) null else cursor.getString(jsonIndex),
                    )
                )
            }
        }
        return result
    }

    fun deleteKeys(keys: List<String>) {
        if (keys.isEmpty()) return
        val placeholders = keys.joinToString(",") { "?" }
        db.execSQL("DELETE FROM `cache` WHERE `key` IN ($placeholders)", keys.toTypedArray())
    }

    fun clearAll() {
        db.execSQL("DELETE FROM `cache`")
    }
}