package com.evil.photoalbum.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.evil.photoalbum.util.FolderNames
import com.evil.photoalbum.util.GalleryFolders
import com.evil.photoalbum.util.ScreenshotTextAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class MoveOutcome(
    val successCount: Int,
    val failures: List<String>,
    val targetFolder: String? = null
)

data class BatchOutcome(
    val successCount: Int,
    val failures: List<String>
)

class MediaRepository(
    context: Context,
    private val db: AppDatabase,
    private val settings: SettingsStore
) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver get() = appContext.contentResolver
    private val collection: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    private val mediaAlbumMutex = Mutex()

    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    private fun requireAccess() {
        if (!hasAllFilesAccess()) {
            throw IllegalStateException("Нет доступа ко всем файлам. Разрешите его в настройках.")
        }
    }

    // ---------------------------------------------------------------- MediaStore

    private fun readItems(c: Cursor): List<MediaItem> {
        val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val iName = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
        val iRel = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
        val iDate = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
        val iSize = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
        val iW = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
        val iH = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
        val iMime = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
        val list = ArrayList<MediaItem>(c.count)
        while (c.moveToNext()) {
            val id = c.getLong(iId)
            val name = c.getString(iName) ?: "image_$id"
            val relRaw = c.getString(iRel) ?: ""
            val rel = FolderNames.normalizeRelativePath(relRaw)
            val dateSec = c.getLong(iDate)
            val bucket = rel.substringAfterLast('/', "")
            list += MediaItem(
                id = id,
                uri = ContentUris.withAppendedId(collection, id),
                displayName = name,
                relativePath = rel,
                dateAddedMs = dateSec * 1000L,
                size = c.getLong(iSize),
                width = c.getInt(iW),
                height = c.getInt(iH),
                mimeType = c.getString(iMime),
                source = FolderNames.sourceLabel(rel, bucket),
                bucket = bucket
            )
        }
        return list
    }

    private fun queryAll(): List<MediaItem> {
        val result = ArrayList<MediaItem>()
        resolver.query(
            collection,
            IMAGE_COLUMNS,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
        )?.use { c -> result.addAll(readItems(c)) }
        return result
    }

    /** Все изображения из галереи. При отсутствии доступа возвращает пустой список. */
    suspend fun getAllImages(): List<MediaItem> = withContext(Dispatchers.IO) {
        runCatching { queryAll() }
            .onFailure { Log.w(TAG, "Не удалось прочитать MediaStore: ${it.message}") }
            .getOrDefault(emptyList())
    }

    private fun queryItem(id: Long): MediaItem? =
        resolver.query(
            collection,
            IMAGE_COLUMNS,
            "${MediaStore.Images.Media._ID} = ?",
            arrayOf(id.toString()),
            null
        )?.use { c -> readItems(c).firstOrNull() }

    private fun existingNamesInFolder(targetRelWithoutSlash: String, ignoreIds: Set<Long>): MutableSet<String> {
        val names = HashSet<String>()
        val targetSlash = "$targetRelWithoutSlash/"
        var selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        if (ignoreIds.isNotEmpty()) {
            selection += " AND ${MediaStore.MediaColumns._ID} NOT IN (${ignoreIds.joinToString(",")})"
        }
        resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
            selection,
            arrayOf(targetSlash),
            null
        )?.use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.let { names.add(it.lowercase()) }
            }
        }
        return names
    }

    // ---------------------------------------------------------------- Queue actions

    suspend fun getProcessed(): List<ProcessedMediaEntity> = withContext(Dispatchers.IO) {
        db.processedDao().getAll()
    }

    suspend fun skipItems(items: List<MediaItem>): Unit = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        db.processedDao().upsertAll(
            items.map {
                ProcessedMediaEntity(
                    mediaId = it.id,
                    relativePath = it.relativePath,
                    displayName = it.displayName,
                    status = ProcessedMediaEntity.STATUS_SKIPPED
                )
            }
        )
    }

    suspend fun rescanGallery(): Unit = withContext(Dispatchers.IO) {
        db.processedDao().deleteByStatus(ProcessedMediaEntity.STATUS_SKIPPED)
        db.processedDao().deleteByStatus(ProcessedMediaEntity.STATUS_RETURNED)
        settings.minDateAddedSec = 0L
    }

    suspend fun deleteImages(items: List<MediaItem>): BatchOutcome = withContext(Dispatchers.IO) {
        var success = 0
        val failures = mutableListOf<String>()
        for (item in items) {
            try {
                requireAccess()
                val deleted = resolver.delete(item.uri, null, null)
                if (deleted <= 0 && queryItem(item.id) != null) {
                    throw IllegalStateException("файл не удалён")
                }
                db.processedDao().deleteById(item.id)
                success++
            } catch (t: Throwable) {
                Log.w(TAG, "Не удалось удалить ${item.displayName}: ${t.message}")
                failures += "${item.displayName}: ${t.message ?: "ошибка"}"
            }
        }
        BatchOutcome(success, failures)
    }

    // ---------------------------------------------------------------- Single move

    private fun decorateMoved(item: MediaItem, targetRel: String): MediaItem {
        val bucket = targetRel.substringAfterLast('/')
        return item.copy(
            relativePath = targetRel,
            bucket = bucket,
            source = FolderNames.sourceLabel(targetRel, bucket)
        )
    }

    private fun copyAndDelete(item: MediaItem, targetRel: String, desiredName: String): MediaItem {
        val sourceUri = queryItem(item.id)?.uri ?: item.uri
        val targetSlash = "$targetRel/"
        val existing = existingNamesInFolder(targetRel, emptySet())
        val uniqueName = FolderNames.uniqueDisplayName(desiredName, existing)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType ?: "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, targetSlash)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val newUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Не удалось создать файл в альбоме")
        try {
            val opened = resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(newUri)?.use { output -> input.copyTo(output) }
                true
            } ?: false
            if (!opened) throw IllegalStateException("Не удалось прочитать исходный файл")
            resolver.update(newUri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            val deleted = resolver.delete(sourceUri, null, null)
            if (deleted <= 0 && queryItem(item.id) != null) {
                throw IllegalStateException("Не удалось удалить исходный файл")
            }
            val newId = ContentUris.parseId(newUri)
            queryItem(newId)?.let { return it }
            return decorateMoved(
                item.copy(id = newId, uri = newUri, displayName = uniqueName),
                targetRel
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(newUri, null, null) }
            throw t
        }
    }

    /**
     * Переносит один файл в папку targetRel (без завершающего слэша).
     * Сначала пробует обновить RELATIVE_PATH (быстро, сохраняет ID и метаданные);
     * если провайдер не позволил — копирует файл и удаляет исходник.
     */
    private fun moveSingle(item: MediaItem, targetRel: String): MediaItem {
        requireAccess()
        val normalizedTarget = FolderNames.normalizeRelativePath(targetRel)
        val targetSlash = "$normalizedTarget/"
        val existing = existingNamesInFolder(normalizedTarget, ignoreIds = setOf(item.id))
        val finalName = FolderNames.uniqueDisplayName(item.displayName, existing)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.RELATIVE_PATH, targetSlash)
            if (finalName != item.displayName) put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
        }
        var movedByUpdate = false
        try {
            val updated = resolver.update(item.uri, values, null, null)
            if (updated > 0) {
                val after = queryItem(item.id)
                if (after != null && FolderNames.normalizeRelativePath(after.relativePath) == normalizedTarget) {
                    movedByUpdate = true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "update RELATIVE_PATH не сработал: ${e.message}")
        }
        if (movedByUpdate) {
            return decorateMoved(item.copy(displayName = finalName), normalizedTarget)
        }
        return copyAndDelete(item, normalizedTarget, finalName)
    }

    private fun relocateFolder(oldRel: String, newRel: String) {
        val oldNorm = FolderNames.normalizeRelativePath(oldRel)
        val newNorm = FolderNames.normalizeRelativePath(newRel)
        if (oldNorm == newNorm) return
        val items = queryAll().filter { it.relativePath == oldNorm }
        for (item in items) {
            moveSingle(item, newNorm)
        }
    }

    // ---------------------------------------------------------------- Albums

    suspend fun getAlbums(): List<AlbumEntity> = withContext(Dispatchers.IO) { db.albumDao().getAlbums() }

    suspend fun getObjects(): List<ObjectEntity> = withContext(Dispatchers.IO) { db.albumDao().getObjects() }

    suspend fun seedStarterAlbumsIfNeeded(): Unit = withContext(Dispatchers.IO) {
        if (settings.seeded) return@withContext
        runCatching {
            if (db.albumDao().getAlbums().isEmpty()) {
                suspend fun seed(name: String, objects: List<String>) {
                    val id = db.albumDao().insertAlbum(AlbumEntity(name = name))
                    objects.forEach { obj ->
                        db.albumDao().insertObject(ObjectEntity(albumId = id, name = obj))
                    }
                }
                seed("Работа", listOf("Офис", "Склад", "Документы"))
                seed("Личное", listOf("Встречи", "Еда", "Покупки", "Путешествия"))
            }
        }.onFailure { Log.w(TAG, "Не удалось создать стартовые альбомы: ${it.message}") }
        settings.seeded = true
    }

    private fun validateAlbumName(raw: String): String {
        val name = FolderNames.sanitizePart(raw)
        if (name.isEmpty()) throw IllegalStateException("Введите название альбома")
        return name
    }

    suspend fun createAlbum(rawName: String): Result<AlbumEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val name = validateAlbumName(rawName)
            val existing = db.albumDao().getAlbums()
            if (existing.any { it.name.equals(name, ignoreCase = true) }) {
                throw IllegalStateException("Альбом «$name» уже существует")
            }
            val entity = AlbumEntity(name = name)
            val id = db.albumDao().insertAlbum(entity)
            entity.copy(id = id)
        }
    }

    suspend fun renameAlbum(albumId: Long, rawNewName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireAccess()
            val newName = validateAlbumName(rawNewName)
            val albums = db.albumDao().getAlbums()
            val album = albums.firstOrNull { it.id == albumId }
                ?: throw IllegalStateException("Альбом не найден")
            if (albums.any { it.id != albumId && it.name.equals(newName, ignoreCase = true) }) {
                throw IllegalStateException("Альбом с названием «$newName» уже существует")
            }
            if (album.name == newName) return@runCatching
            val objects = db.albumDao().getObjectsForAlbum(albumId)
            relocateFolder(
                FolderNames.folderRelativePath(album.name, null),
                FolderNames.folderRelativePath(newName, null)
            )
            for (obj in objects) {
                relocateFolder(
                    FolderNames.folderRelativePath(album.name, obj.name),
                    FolderNames.folderRelativePath(newName, obj.name)
                )
            }
            db.albumDao().updateAlbum(album.copy(name = newName))
        }
    }

    suspend fun addObject(albumId: Long, rawName: String): Result<ObjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val name = FolderNames.sanitizePart(rawName)
            if (name.isEmpty()) throw IllegalStateException("Введите название объекта")
            db.albumDao().getAlbums().firstOrNull { it.id == albumId }
                ?: throw IllegalStateException("Альбом не найден")
            val existing = db.albumDao().getObjectsForAlbum(albumId)
            existing.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return@runCatching it }
            val entity = ObjectEntity(albumId = albumId, name = name)
            val id = db.albumDao().insertObject(entity)
            if (id == -1L) throw IllegalStateException("Объект «$name» уже существует")
            entity.copy(id = id)
        }
    }

    suspend fun deleteObject(albumId: Long, objectName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val album = db.albumDao().getAlbums().firstOrNull { it.id == albumId }
                ?: throw IllegalStateException("Альбом не найден")
            val obj = db.albumDao().getObjectsForAlbum(albumId).firstOrNull { it.name == objectName }
                ?: throw IllegalStateException("Объект не найден")
            val folderRel = FolderNames.folderRelativePath(album.name, obj.name)
            val count = if (hasAllFilesAccess()) queryAll().count { it.relativePath == folderRel } else 0
            if (count > 0) {
                throw IllegalStateException(
                    "В объекте «${obj.name}» ещё есть фото ($count). Сначала перенесите их в другой объект или альбом."
                )
            }
            db.albumDao().deleteObjectById(obj.id)
        }
    }

    /**
     * Удаляет альбом и его шаблоны. Фото либо удаляются из памяти (deleteFiles = true),
     * либо возвращаются в очередь в папку Pictures/ВозвратИзАльбомов.
     */
    suspend fun deleteAlbum(albumId: Long, deleteFiles: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireAccess()
            val album = db.albumDao().getAlbums().firstOrNull { it.id == albumId }
                ?: throw IllegalStateException("Альбом не найден")
            val objects = db.albumDao().getObjectsForAlbum(albumId)
            val folderRels = (listOf<String?>(null) + objects.map { it.name })
                .map { "${FolderNames.ALBUM_ROOT}/${FolderNames.folderName(album.name, it)}" }
                .toSet()
            val items = queryAll().filter { it.relativePath in folderRels }
            val failures = mutableListOf<String>()
            if (deleteFiles) {
                for (item in items) {
                    try {
                        val deleted = resolver.delete(item.uri, null, null)
                        if (deleted <= 0 && queryItem(item.id) != null) {
                            throw IllegalStateException("файл не удалён")
                        }
                        db.processedDao().deleteById(item.id)
                    } catch (t: Throwable) {
                        Log.w(TAG, "Не удалось удалить ${item.displayName}: ${t.message}")
                        failures += "${item.displayName}: ${t.message ?: "ошибка"}"
                    }
                }
            } else {
                for (item in items) {
                    try {
                        val moved = moveSingle(item, FolderNames.RETURN_ROOT)
                        db.processedDao().upsert(
                            ProcessedMediaEntity(
                                mediaId = moved.id,
                                relativePath = moved.relativePath,
                                displayName = moved.displayName,
                                status = ProcessedMediaEntity.STATUS_RETURNED
                            )
                        )
                        if (moved.id != item.id) db.processedDao().deleteById(item.id)
                    } catch (t: Throwable) {
                        Log.w(TAG, "Не удалось вернуть ${item.displayName}: ${t.message}")
                        failures += "${item.displayName}: ${t.message ?: "ошибка"}"
                    }
                }
            }
            if (failures.isNotEmpty()) {
                throw IllegalStateException("Не удалось обработать ${failures.size} фото: ${failures.first()}")
            }
            db.albumDao().deleteObjectsForAlbum(albumId)
            db.albumDao().deleteAlbum(album)
        }
    }

    /**
     * Создаёт объект в шаблонах (если его ещё нет) и переносит фото в папку
     * «Альбом — Объект» (или просто «Альбом», если объект не указан).
     */
    suspend fun moveToAlbum(items: List<MediaItem>, albumId: Long, objectNameRaw: String?): MoveOutcome =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) return@withContext MoveOutcome(0, emptyList())
            val album = db.albumDao().getAlbums().firstOrNull { it.id == albumId }
                ?: return@withContext MoveOutcome(0, listOf("Альбом не найден"))
            val typedObject = objectNameRaw?.let { FolderNames.sanitizePart(it) }?.takeIf { it.isNotEmpty() }
            val canonicalObject: String? = if (typedObject == null) {
                null
            } else {
                val existing = db.albumDao().getObjectsForAlbum(albumId)
                val match = existing.firstOrNull { it.name.equals(typedObject, ignoreCase = true) }
                if (match != null) {
                    match.name
                } else {
                    db.albumDao().insertObject(ObjectEntity(albumId = albumId, name = typedObject))
                    typedObject
                }
            }
            val targetRel = FolderNames.folderRelativePath(album.name, canonicalObject)
            val targetFolder = FolderNames.folderName(album.name, canonicalObject)
            var success = 0
            val failures = mutableListOf<String>()
            for (item in items) {
                try {
                    val moved = moveSingle(item, targetRel)
                    db.processedDao().deleteById(moved.id)
                    if (moved.id != item.id) db.processedDao().deleteById(item.id)
                    success++
                } catch (t: Throwable) {
                    Log.w(TAG, "Не удалось перенести ${item.displayName}: ${t.message}")
                    failures += "${item.displayName}: ${t.message ?: "ошибка"}"
                }
            }
            MoveOutcome(successCount = success, failures = failures, targetFolder = targetFolder)
        }

    // ---------------------------------------------------------------- Gallery albums (existing folders)

    private suspend fun updateProcessedAfterMove(
        item: MediaItem,
        moved: MediaItem,
        processed: Map<Long, ProcessedMediaEntity>
    ) {
        val rec = processed[item.id] ?: return
        val now = System.currentTimeMillis()
        db.processedDao().upsert(
            rec.copy(
                mediaId = moved.id,
                relativePath = FolderNames.normalizeRelativePath(moved.relativePath),
                displayName = moved.displayName,
                updatedAt = now
            )
        )
        if (moved.id != item.id) db.processedDao().deleteById(item.id)
    }

    /** Переносит выбранные фото в существующую папку-альбом галереи (вне Pictures/ФотоАльбомы). */
    suspend fun moveToGalleryFolder(items: List<MediaItem>, targetRelRaw: String): MoveOutcome =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) return@withContext MoveOutcome(0, emptyList())
            val targetNorm = GalleryFolders.normalize(targetRelRaw)
            if (!GalleryFolders.isGalleryPath(targetNorm)) {
                return@withContext MoveOutcome(0, listOf("Недопустимая папка назначения"))
            }
            val targetFolder = GalleryFolders.folderName(targetNorm)
            val processed = db.processedDao().getAll().associateBy { it.mediaId }
            var success = 0
            val failures = mutableListOf<String>()
            for (item in items) {
                try {
                    if (FolderNames.normalizeRelativePath(item.relativePath).equals(targetNorm, ignoreCase = true)) {
                        continue
                    }
                    val moved = moveSingle(item, targetNorm)
                    updateProcessedAfterMove(item, moved, processed)
                    success++
                } catch (t: Throwable) {
                    Log.w(TAG, "Не удалось перенести ${item.displayName} в $targetNorm: ${t.message}")
                    failures += "${item.displayName}: ${t.message ?: "ошибка"}"
                }
            }
            MoveOutcome(successCount = success, failures = failures, targetFolder = targetFolder)
        }

    /**
     * Переименовывает существующую папку-альбом галереи: переносит все её фото в папку с новым
     * именем в том же родительском каталоге (через MediaStore), обновляет служебные отметки
     * пропущенных фото и удаляет старую пустую папку.
     */
    suspend fun renameGalleryFolder(oldRelRaw: String, rawNewName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireAccess()
                val oldNorm = GalleryFolders.normalize(oldRelRaw)
                if (!GalleryFolders.isGalleryPath(oldNorm)) {
                    throw IllegalStateException("Этот альбом нельзя переименовать")
                }
                val newName = GalleryFolders.sanitizeFolderName(rawNewName)
                if (newName.isEmpty()) throw IllegalStateException("Введите название альбома")
                val newNorm = GalleryFolders.renamedPath(oldNorm, newName)
                if (newNorm == oldNorm) return@runCatching
                val all = queryAll()
                if (!newNorm.equals(oldNorm, ignoreCase = true)) {
                    val conflict = all.any {
                        val p = FolderNames.normalizeRelativePath(it.relativePath)
                        !p.equals(oldNorm, ignoreCase = true) && p.equals(newNorm, ignoreCase = true)
                    }
                    if (conflict) throw IllegalStateException("Альбом «$newName» уже существует")
                    val newDir = File(Environment.getExternalStorageDirectory(), newNorm)
                    if (newDir.exists()) throw IllegalStateException("Папка «$newName» уже существует")
                }
                val items = all.filter {
                    FolderNames.normalizeRelativePath(it.relativePath).equals(oldNorm, ignoreCase = true)
                }
                if (items.isEmpty()) throw IllegalStateException("В альбоме нет фото")
                val processed = db.processedDao().getAll().associateBy { it.mediaId }
                val failures = mutableListOf<String>()
                for (item in items) {
                    try {
                        val moved = moveSingle(item, newNorm)
                        updateProcessedAfterMove(item, moved, processed)
                    } catch (t: Throwable) {
                        Log.w(TAG, "Не удалось перенести ${item.displayName} при переименовании: ${t.message}")
                        failures += "${item.displayName}: ${t.message ?: "ошибка"}"
                    }
                }
                if (failures.isNotEmpty()) {
                    throw IllegalStateException("Не удалось перенести фото: ${failures.size}")
                }
                runCatching { File(Environment.getExternalStorageDirectory(), oldNorm).delete() }
                Unit
            }
        }

    /** Удаляет альбом галереи: все фото из папки удаляются с устройства, пустая папка — по возможности. */
    suspend fun deleteGalleryAlbum(relativePathRaw: String): BatchOutcome = withContext(Dispatchers.IO) {
        requireAccess()
        val norm = GalleryFolders.normalize(relativePathRaw)
        if (!GalleryFolders.isGalleryPath(norm)) {
            throw IllegalStateException("Этот альбом нельзя удалить")
        }
        val items = queryAll().filter {
            FolderNames.normalizeRelativePath(it.relativePath).equals(norm, ignoreCase = true)
        }
        val outcome = if (items.isEmpty()) BatchOutcome(0, emptyList()) else deleteImages(items)
        if (outcome.failures.isEmpty()) {
            runCatching { File(Environment.getExternalStorageDirectory(), norm).delete() }
        }
        outcome
    }

    /**
     * Возвращает альбом «Посмотреть», создавая его при необходимости,
     * и гарантирует наличие объектов «Фильмы» и «Сериалы».
     */
    suspend fun ensureMediaAlbum(): Long = withContext(Dispatchers.IO) {
        mediaAlbumMutex.withLock {
            val albumName = ScreenshotTextAnalyzer.ALBUM_NAME
            val existing = db.albumDao().getAlbums()
            val album = existing.firstOrNull { it.name.equals(albumName, ignoreCase = true) }
            val albumId = if (album == null) {
                db.albumDao().insertAlbum(AlbumEntity(name = albumName))
            } else {
                album.id
            }
            val currentObjects = db.albumDao().getObjectsForAlbum(albumId)
            listOf(ScreenshotTextAnalyzer.OBJECT_MOVIES, ScreenshotTextAnalyzer.OBJECT_SERIES)
                .forEach { objName ->
                    if (currentObjects.none { it.name.equals(objName, ignoreCase = true) }) {
                        db.albumDao().insertObject(ObjectEntity(albumId = albumId, name = objName))
                    }
                }
            albumId
        }
    }

    companion object {
        private const val TAG = "MediaRepository"
        private val IMAGE_COLUMNS = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.MIME_TYPE
        )
    }
}
