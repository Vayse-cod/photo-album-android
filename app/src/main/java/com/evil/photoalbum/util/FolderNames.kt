package com.evil.photoalbum.util

/**
 * Правила именования папок-альбомов и вспомогательные проверки путей.
 * Не зависит от Android API, чтобы покрываться обычными unit-тестами.
 */
object FolderNames {
    const val ALBUM_ROOT = "Pictures/ФотоАльбомы"
    const val RETURN_ROOT = "Pictures/ВозвратИзАльбомов"
    const val OBJECT_SEPARATOR = " — "

    private val INVALID_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
    private val MULTI_SPACES = Regex("\\s+")

    fun sanitizePart(raw: String): String {
        val cleaned = raw.trim()
            .replace(INVALID_CHARS, " ")
            .replace(MULTI_SPACES, " ")
            .trim()
            .trimEnd('.')
        return cleaned.take(60).trim()
    }

    fun folderName(albumName: String, objectName: String?): String {
        val album = sanitizePart(albumName)
        val obj = objectName?.let { sanitizePart(it) }.orEmpty()
        return if (obj.isEmpty()) album else "$album$OBJECT_SEPARATOR$obj"
    }

    fun folderRelativePath(albumName: String, objectName: String?): String =
        "$ALBUM_ROOT/${folderName(albumName, objectName)}"

    fun normalizeRelativePath(path: String): String =
        path.trim().replace('\\', '/').trim('/')

    fun isInAlbumRoot(relativePath: String): Boolean {
        val p = normalizeRelativePath(relativePath)
        return p == ALBUM_ROOT || p.startsWith("$ALBUM_ROOT/")
    }

    fun isInReturnRoot(relativePath: String): Boolean {
        val p = normalizeRelativePath(relativePath)
        return p == RETURN_ROOT || p.startsWith("$RETURN_ROOT/")
    }

    fun isInExcludedFolder(relativePath: String, excluded: Set<String>): Boolean {
        val p = normalizeRelativePath(relativePath).lowercase()
        if (p.isEmpty()) return false
        return excluded.any { raw ->
            val ex = normalizeRelativePath(raw).lowercase()
            ex.isNotEmpty() && (p == ex || p.startsWith("$ex/"))
        }
    }

    fun sourceLabel(relativePath: String, bucket: String): String {
        val p = normalizeRelativePath(relativePath).lowercase()
        val b = bucket.trim()
        return when {
            p.contains("screenshot") || p.contains("снимки экрана") || p.contains("screenshots") -> "Скриншот"
            p == "dcim/camera" || p.startsWith("dcim/camera/") || b.equals("Camera", ignoreCase = true) -> "Камера"
            p == "download" || p.startsWith("download/") || p == "downloads" || p.startsWith("downloads/") -> "Загрузки"
            p == RETURN_ROOT.lowercase() || p.startsWith("${RETURN_ROOT.lowercase()}/") -> "Возврат"
            b.isNotBlank() -> b
            else -> "Галерея"
        }
    }

    fun uniqueDisplayName(original: String, existingLowercaseNames: Set<String>): String {
        if (original.lowercase() !in existingLowercaseNames) return original
        val dot = original.lastIndexOf('.')
        val base = if (dot > 0) original.substring(0, dot) else original
        val ext = if (dot > 0) original.substring(dot) else ""
        var index = 1
        while (true) {
            val candidate = "$base ($index)$ext"
            if (candidate.lowercase() !in existingLowercaseNames) return candidate
            index++
        }
    }
}
