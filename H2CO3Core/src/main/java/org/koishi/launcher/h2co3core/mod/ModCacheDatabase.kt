package org.koishi.launcher.h2co3core.mod

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 模组仓库缓存库：内容为可重建的 API 响应缓存，无迁移价值，
 * schema 变更时直接重建即可。
 * H2CO3 无 androidx.room，以框架自带 SQLiteOpenHelper 等价上游 RoomDatabase。
 */
class ModCacheDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cache` (" +
                "`key` TEXT PRIMARY KEY, `time` INTEGER NOT NULL, `ttl` INTEGER NOT NULL, `json` TEXT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS `cache`")
        onCreate(db)
    }

    fun modCacheDao(): ModCacheDao = ModCacheDao(writableDatabase)

    fun runInTransaction(body: () -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            body()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearAllTables() {
        writableDatabase.execSQL("DELETE FROM `cache`")
    }

    companion object {
        private const val DATABASE_NAME = "mod_repository_cache.db"
        private const val DATABASE_VERSION = 1
    }
}