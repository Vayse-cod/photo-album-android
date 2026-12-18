package com.evil.photoalbum.data

import android.net.Uri
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Изображение из MediaStore (галереи). */
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val relativePath: String,
    val dateAddedMs: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val mimeType: String?,
    val source: String,
    val bucket: String
)

@Entity(tableName = "albums", indices = [Index(value = ["name"], unique = true)])
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "objects",
    indices = [Index(value = ["albumId", "name"], unique = true)]
)
data class ObjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val albumId: Long,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Служебные отметки для фото вне папок альбомов.
 * SKIPPED — пользователь нажал «Оставить как есть», фото скрыто из очереди.
 * RETURNED — фото вернулось из удалённого альбома и должно показаться в очереди,
 * даже если в настройках выбран режим «только новые».
 */
@Entity(tableName = "processed_media", indices = [Index(value = ["status"])])
data class ProcessedMediaEntity(
    @PrimaryKey val mediaId: Long,
    val relativePath: String,
    val displayName: String,
    val status: String,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_SKIPPED = "SKIPPED"
        const val STATUS_RETURNED = "RETURNED"
    }
}
