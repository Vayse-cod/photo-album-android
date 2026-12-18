package com.evil.photoalbum.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Сохранённый визуальный эмбеддинг фото (L2-нормированный вектор). */
class StoredEmbedding(
    val vector: FloatArray,
    val size: Long,
    val dateAddedMs: Long
)

/**
 * Отдельная лёгкая SQLite-база для визуальных эмбеддингов (не трогает основную Room-базу альбомов).
 * Ключ — MediaStore ID; размер и дата добавления нужны, чтобы пересчитать вектор, если файл изменился.
 */
class EmbeddingStore(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                media_id INTEGER PRIMARY KEY,
                size INTEGER NOT NULL,
                date_added_ms INTEGER NOT NULL,
                vector BLOB NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE")
        onCreate(db)
    }

    @Synchronized
    fun get(mediaId: Long): StoredEmbedding? {
        readableDatabase.query(
            TABLE, arrayOf(COL_SIZE, COL_DATE, COL_VECTOR),
            "$COL_ID = ?", arrayOf(mediaId.toString()), null, null, null
        ).use { c ->
            if (!c.moveToFirst()) return null
            val blob = c.getBlob(2) ?: return null
            if (blob.isEmpty() || blob.size % 4 != 0) return null
            return StoredEmbedding(blobToVector(blob), c.getLong(0), c.getLong(1))
        }
    }

    @Synchronized
    fun put(mediaId: Long, size: Long, dateAddedMs: Long, vector: FloatArray) {
        val values = ContentValues().apply {
            put(COL_ID, mediaId)
            put(COL_SIZE, size)
            put(COL_DATE, dateAddedMs)
            put(COL_VECTOR, vectorToBlob(vector))
        }
        writableDatabase.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun remove(mediaId: Long) {
        writableDatabase.delete(TABLE, "$COL_ID = ?", arrayOf(mediaId.toString()))
    }

    @Synchronized
    fun count(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    private fun vectorToBlob(vector: FloatArray): ByteArray {
        val buf = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.asFloatBuffer().put(vector)
        return buf.array()
    }

    private fun blobToVector(blob: ByteArray): FloatArray {
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(blob.size / 4)
        buf.asFloatBuffer().get(out)
        return out
    }

    companion object {
        private const val DB_NAME = "embeddings.db"
        private const val DB_VERSION = 1
        private const val TABLE = "embeddings"
        private const val COL_ID = "media_id"
        private const val COL_SIZE = "size"
        private const val COL_DATE = "date_added_ms"
        private const val COL_VECTOR = "vector"
    }
}
