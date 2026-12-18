package com.evil.photoalbum.util

/**
 * Правила для «альбомов галереи» — существующих папок с фото на устройстве
 * (DCIM/Camera, Pictures/Screenshots, Download, MAX, Telegram и т.п.), которые не являются
 * папками приложения «Pictures/ФотоАльбомы/...». Чистые функции, покрываются unit-тестами.
 */
object GalleryFolders {
    const val DEFAULT_NAME = "Галерея"

    fun normalize(path: String): String = FolderNames.normalizeRelativePath(path)

    /** Папки приложения (альбомы/объекты и «ВозвратИзАльбомов») не считаются альбомами галереи. */
    fun isAppManaged(relativePath: String): Boolean {
        val p = normalize(relativePath)
        return FolderNames.isInAlbumRoot(p) || FolderNames.isInReturnRoot(p)
    }

    fun isHidden(relativePath: String): Boolean {
        val p = normalize(relativePath)
        return p.split('/').any { it.startsWith(".") }
    }

    fun isGalleryPath(relativePath: String): Boolean {
        val p = normalize(relativePath)
        return p.isNotEmpty() && !isAppManaged(p) && !isHidden(p)
    }

    fun folderName(relativePath: String): String {
        val p = normalize(relativePath)
        return p.substringAfterLast('/').ifBlank { p }.ifBlank { DEFAULT_NAME }
    }

    /**
     * Отображаемые имена папок: обычно последний сегмент пути («Camera», «Screenshots»),
     * а если у разных папок он совпадает — полный путь («DCIM/Camera», «Pictures/Camera»).
     */
    fun displayNames(paths: Collection<String>): Map<String, String> {
        val normalized = paths.map { normalize(it) }.filter { it.isNotEmpty() }.distinct()
        val byLeaf = normalized.groupBy { folderName(it).lowercase() }
        return normalized.associateWith { p ->
            val leaf = folderName(p)
            if ((byLeaf[leaf.lowercase()]?.size ?: 0) > 1) p else leaf
        }
    }

    /** Имя папки после переименования: без запрещённых символов, ведущих точек и лишних пробелов. */
    fun sanitizeFolderName(raw: String): String =
        FolderNames.sanitizePart(raw).trimStart('.').trim()

    /** Новый относительный путь папки (родительская папка сохраняется). Пустая строка — некорректное имя. */
    fun renamedPath(oldRelativePath: String, rawNewName: String): String {
        val oldNorm = normalize(oldRelativePath)
        val newName = sanitizeFolderName(rawNewName)
        val parent = oldNorm.substringBeforeLast('/', missingDelimiterValue = "")
        return when {
            newName.isEmpty() -> ""
            parent.isEmpty() -> newName
            else -> "$parent/$newName"
        }
    }
}
