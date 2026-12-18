package com.evil.photoalbum.data

import android.net.Uri

/**
 * Существующий альбом галереи — папка на устройстве вне «Pictures/ФотоАльбомы».
 * [relativePath] — нормализованный путь папки (например, «DCIM/Camera»),
 * [name] — уникальное отображаемое имя (обычно последний сегмент пути).
 */
data class GalleryAlbum(
    val relativePath: String,
    val name: String,
    val photos: List<MediaItem>
) {
    val photoCount: Int get() = photos.size
    val coverUri: Uri? get() = photos.firstOrNull()?.uri
}
