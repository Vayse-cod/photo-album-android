package com.evil.photoalbum

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.evil.photoalbum.data.AlbumEntity
import com.evil.photoalbum.data.GalleryAlbum
import com.evil.photoalbum.data.MediaItem
import com.evil.photoalbum.data.ObjectEntity
import com.evil.photoalbum.data.ProcessedMediaEntity
import com.evil.photoalbum.service.MediaWatchService
import com.evil.photoalbum.update.UpdateCheckResult
import com.evil.photoalbum.update.UpdateInfo
import com.evil.photoalbum.util.FolderNames
import com.evil.photoalbum.util.GalleryFolders
import com.evil.photoalbum.util.MoveSuggestion
import com.evil.photoalbum.util.QueueViewMode
import com.evil.photoalbum.util.ReferenceEmbedding
import com.evil.photoalbum.util.ScreenSuggestion
import com.evil.photoalbum.util.ScreenshotTextAnalyzer
import com.evil.photoalbum.util.SimilarityAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AlbumUi(
    val album: AlbumEntity,
    val objects: List<ObjectEntity>,
    val totalCount: Int,
    val coverUri: Uri?,
    val objectCounts: Map<String, Int>,
    val unassignedCount: Int
)

data class AppUiState(
    val loaded: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val notificationsGranted: Boolean = true,
    val onboardingDone: Boolean = false,
    val existingCount: Int = 0,
    val queue: List<MediaItem> = emptyList(),
    val albumPhotos: List<MediaItem> = emptyList(),
    val albums: List<AlbumUi> = emptyList(),
    val backgroundWatchEnabled: Boolean = true,
    val excludedFolders: List<String> = emptyList(),
    val thresholdSec: Long = 0L,
    val queueViewMode: QueueViewMode = QueueViewMode.LIST,
    val availableUpdate: UpdateInfo? = null,
    val updateChecking: Boolean = false,
    val updateDownloading: Boolean = false,
    val updateProgress: Float? = null,
    val smartRecognitionEnabled: Boolean = true,
    val similarityThreshold: Float = SimilarityAnalyzer.DEFAULT_THRESHOLD,
    val galleryAlbums: List<GalleryAlbum> = emptyList(),
    val suggestions: Map<Long, MoveSuggestion> = emptyMap()
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as PhotoAlbumApp).container
    private val repository = container.repository
    private val settings = container.settings
    private val notificationManager = NotificationManagerCompat.from(application)

    private val _ui = MutableStateFlow(AppUiState())
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _openQueueRequests = MutableStateFlow(0)
    val openQueueRequests: StateFlow<Int> = _openQueueRequests.asStateFlow()

    private val refreshMutex = Mutex()
    private var mediaChangeJob: Job? = null
    private var autoUpdateChecked = false

    private data class SmartRequest(
        val queue: List<MediaItem>,
        val albumPhotos: List<MediaItem>,
        val albums: List<AlbumUi>
    )
    private var smartRequest: SmartRequest? = null
    private var smartWorkerJob: Job? = null
    private val embedFailedIds = mutableSetOf<Long>()

    init {
        refresh()
    }

    // ---------------------------------------------------------------- State

    fun refresh() {
        viewModelScope.launch {
            refreshMutex.withLock { loadState() }
        }
    }

    private suspend fun loadState() {
        val access = Environment.isExternalStorageManager()
        val notifications = notificationManager.areNotificationsEnabled()
        val onboardingDone = settings.onboardingDone
        val watchEnabled = settings.backgroundWatchEnabled
        val excluded = settings.excludedFolders
        val threshold = settings.minDateAddedSec
        val viewMode = QueueViewMode.fromKey(settings.queueViewMode)
        val smartEnabled = settings.smartRecognizeEnabled
        val simThreshold = settings.similarityThreshold

        if (!access) {
            _ui.update {
                it.copy(
                    loaded = true,
                    hasAllFilesAccess = false,
                    notificationsGranted = notifications,
                    onboardingDone = onboardingDone,
                    backgroundWatchEnabled = watchEnabled,
                    excludedFolders = excluded.sorted(),
                    thresholdSec = threshold,
                    queueViewMode = viewMode,
                    smartRecognitionEnabled = smartEnabled,
                    similarityThreshold = simThreshold
                )
            }
            return
        }

        val all = repository.getAllImages()
        val processed = repository.getProcessed()
        if (smartEnabled && !settings.mediaAlbumSeeded) {
            repository.ensureMediaAlbum()
            settings.mediaAlbumSeeded = true
        }
        val albums = repository.getAlbums()
        val objects = repository.getObjects()

        val skipped = processed
            .filter { it.status == ProcessedMediaEntity.STATUS_SKIPPED }
            .associateBy { it.mediaId }
        val returned = processed
            .filter { it.status == ProcessedMediaEntity.STATUS_RETURNED }
            .associateBy { it.mediaId }

        fun buildQueue(thresholdSec: Long): List<MediaItem> = all.filter { item ->
            if (FolderNames.isInAlbumRoot(item.relativePath)) return@filter false
            if (FolderNames.isInExcludedFolder(item.relativePath, excluded)) return@filter false
            val skip = skipped[item.id]
            if (skip != null && skip.relativePath == item.relativePath && skip.displayName == item.displayName) {
                return@filter false
            }
            if (thresholdSec == 0L) return@filter true
            val ret = returned[item.id]
            val isReturned = ret != null && ret.relativePath == item.relativePath && ret.displayName == item.displayName
            val sec = item.dateAddedMs / 1000L
            sec > thresholdSec || isReturned
        }

        val queue = buildQueue(threshold)
        val existingCount = if (!onboardingDone) buildQueue(0L).size else 0
        val albumPhotos = all.filter { FolderNames.isInAlbumRoot(it.relativePath) }
        val albumUis = buildAlbumUis(albums, objects, albumPhotos)
        val galleryAlbums = buildGalleryAlbums(all)

        val cachedSuggestions = HashMap<Long, ScreenSuggestion>()
        if (smartEnabled) {
            for (item in queue) {
                if (item.source == "Скриншот") {
                    val cached = container.recognitionCache.get(item)
                    if (cached.analyzed) {
                        cached.suggestion?.let { cachedSuggestions[item.id] = it }
                    }
                }
            }
        }
        val queueIds = queue.map { it.id }.toSet()
        val mergedSuggestions: Map<Long, MoveSuggestion> = if (!smartEnabled) {
            emptyMap()
        } else {
            _ui.value.suggestions.filterKeys { it in queueIds } + cachedSuggestions
        }

        _ui.update { state ->
            state.copy(
                loaded = true,
                hasAllFilesAccess = true,
                notificationsGranted = notifications,
                onboardingDone = onboardingDone,
                existingCount = existingCount,
                queue = queue,
                albumPhotos = albumPhotos,
                albums = albumUis,
                backgroundWatchEnabled = watchEnabled,
                excludedFolders = excluded.sorted(),
                thresholdSec = threshold,
                queueViewMode = viewMode,
                smartRecognitionEnabled = smartEnabled,
                similarityThreshold = simThreshold,
                galleryAlbums = galleryAlbums,
                suggestions = mergedSuggestions
            )
        }
        if (smartEnabled) {
            scheduleSmart(queue, albumPhotos, albumUis)
        }
    }

    private fun buildGalleryAlbums(all: List<MediaItem>): List<GalleryAlbum> {
        val groups = all
            .filter { GalleryFolders.isGalleryPath(it.relativePath) }
            .groupBy { GalleryFolders.normalize(it.relativePath) }
        if (groups.isEmpty()) return emptyList()
        val names = GalleryFolders.displayNames(groups.keys)
        return groups.map { (path, photos) ->
            GalleryAlbum(
                relativePath = path,
                name = names[path] ?: GalleryFolders.folderName(path),
                photos = photos
            )
        }.sortedBy { it.name.lowercase() }
    }

    private fun buildAlbumUis(
        albums: List<AlbumEntity>,
        objects: List<ObjectEntity>,
        albumPhotos: List<MediaItem>
    ): List<AlbumUi> {
        val objectsByAlbum = objects.groupBy { it.albumId }
        return albums.map { album ->
            val albumObjects = objectsByAlbum[album.id].orEmpty()
            val folderToObject: Map<String, String?> = buildMap {
                put(FolderNames.folderName(album.name, null), null)
                albumObjects.forEach { put(FolderNames.folderName(album.name, it.name), it.name) }
            }
            val photos = albumPhotos.filter { folderToObject.containsKey(it.relativePath.substringAfterLast('/')) }
            val counts = HashMap<String, Int>()
            var unassigned = 0
            for (photo in photos) {
                val obj = folderToObject[photo.relativePath.substringAfterLast('/')]
                if (obj == null) unassigned++ else counts[obj] = (counts[obj] ?: 0) + 1
            }
            AlbumUi(
                album = album,
                objects = albumObjects,
                totalCount = photos.size,
                coverUri = photos.firstOrNull()?.uri,
                objectCounts = counts,
                unassignedCount = unassigned
            )
        }
    }

    // ---------------------------------------------------------------- Lifecycle & permissions

    fun onResume() {
        refresh()
        val app = getApplication<Application>()
        if (settings.onboardingDone && settings.backgroundWatchEnabled && Environment.isExternalStorageManager()) {
            MediaWatchService.start(app)
        }
        maybeAutoCheckUpdates()
    }

    fun onMediaStoreChanged() {
        mediaChangeJob?.cancel()
        mediaChangeJob = viewModelScope.launch {
            delay(700)
            refresh()
        }
    }

    fun requestOpenQueue() {
        _openQueueRequests.update { it + 1 }
    }

    fun openAllFilesAccessSettings() {
        val app = getApplication<Application>()
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${app.packageName}")),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        )
        for (intent in intents) {
            try {
                app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
                Log.w(TAG, "Не удалось открыть настройки доступа: ${e.message}")
            }
        }
        postMessage("Не удалось открыть настройки доступа")
    }

    fun openBatteryOptimizationSettings() {
        val app = getApplication<Application>()
        val intents = listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${app.packageName}")),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
        for (intent in intents) {
            try {
                app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
                Log.w(TAG, "Не удалось открыть настройки батареи: ${e.message}")
            }
        }
    }

    fun openInGallery(photo: MediaItem) {
        val app = getApplication<Application>()
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(photo.uri, photo.mimeType ?: "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            app.startActivity(intent)
        } catch (e: Exception) {
            postMessage("Не найдено приложение для просмотра фото")
        }
    }

    // ---------------------------------------------------------------- Onboarding

    fun completeOnboarding(includeExisting: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { repository.seedStarterAlbumsIfNeeded() }
            }
            settings.onboardingDone = true
            settings.backgroundWatchEnabled = true
            settings.minDateAddedSec = if (includeExisting) 0L else System.currentTimeMillis() / 1000L
            val app = getApplication<Application>()
            if (Environment.isExternalStorageManager()) {
                MediaWatchService.start(app)
            }
            refresh()
            maybeAutoCheckUpdates()
            onDone()
        }
    }

    // ---------------------------------------------------------------- Queue actions

    fun skipPhotos(items: List<MediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { repository.skipItems(items) }
            }
            result.onSuccess {
                refresh()
                postMessage(if (items.size == 1) "Фото оставлено как есть" else "Оставлено как есть: ${items.size}")
            }.onFailure {
                postMessage("Ошибка: ${it.message ?: "не удалось пропустить фото"}")
            }
        }
    }

    fun deletePhotos(items: List<MediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.deleteImages(items) }
            refresh()
            if (outcome.failures.isEmpty()) {
                postMessage(if (items.size == 1) "Фото удалено" else "Удалено фото: ${outcome.successCount}")
            } else {
                postMessage("Удалено: ${outcome.successCount}, ошибок: ${outcome.failures.size}. ${outcome.failures.first()}")
            }
        }
    }

    fun moveToAlbum(
        items: List<MediaItem>,
        albumId: Long,
        objectNameRaw: String?,
        onDone: (Boolean) -> Unit
    ) {
        if (items.isEmpty()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.moveToAlbum(items, albumId, objectNameRaw) }
            refresh()
            val folder = outcome.targetFolder ?: "альбом"
            when {
                outcome.failures.isEmpty() && outcome.successCount > 0 -> {
                    postMessage("Перенесено: ${outcome.successCount} → $folder")
                    onDone(true)
                }
                outcome.successCount > 0 -> {
                    postMessage(
                        "Перенесено: ${outcome.successCount}, ошибок: ${outcome.failures.size}. ${outcome.failures.first()}"
                    )
                    onDone(true)
                }
                else -> {
                    postMessage(outcome.failures.firstOrNull() ?: "Не удалось перенести фото")
                    onDone(false)
                }
            }
        }
    }

    fun rescanGallery() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.rescanGallery() }
            refresh()
            postMessage("Галерея пересканирована: пропущенные фото возвращены в очередь")
        }
    }

    // ---------------------------------------------------------------- Albums

    fun createAlbum(rawName: String, onCreated: (AlbumEntity?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.createAlbum(rawName) }
            result.onSuccess { album ->
                refresh()
                onCreated(album)
            }.onFailure {
                postMessage(it.message ?: "Не удалось создать альбом")
                onCreated(null)
            }
        }
    }

    fun renameAlbum(albumId: Long, rawNewName: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.renameAlbum(albumId, rawNewName) }
            result.onSuccess {
                refresh()
                postMessage("Альбом переименован")
                onDone(true)
            }.onFailure {
                refresh()
                postMessage(it.message ?: "Не удалось переименовать альбом")
                onDone(false)
            }
        }
    }

    fun addObject(albumId: Long, rawName: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.addObject(albumId, rawName) }
            result.onSuccess {
                refresh()
                onDone(true)
            }.onFailure {
                postMessage(it.message ?: "Не удалось добавить объект")
                onDone(false)
            }
        }
    }

    fun deleteObject(albumId: Long, objectName: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.deleteObject(albumId, objectName) }
            result.onSuccess {
                refresh()
                postMessage("Объект «$objectName» удалён из шаблонов")
            }.onFailure {
                postMessage(it.message ?: "Не удалось удалить объект")
            }
        }
    }

    fun deleteAlbum(albumId: Long, deleteFiles: Boolean, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.deleteAlbum(albumId, deleteFiles) }
            result.onSuccess {
                refresh()
                postMessage(if (deleteFiles) "Альбом удалён вместе с фото" else "Альбом удалён, фото возвращены в очередь")
                onDone(true)
            }.onFailure {
                refresh()
                postMessage(it.message ?: "Не удалось удалить альбом")
                onDone(false)
            }
        }
    }

    // ---------------------------------------------------------------- Gallery albums (existing folders)

    fun moveToGalleryFolder(items: List<MediaItem>, targetRelativePath: String, onDone: (Boolean) -> Unit) {
        if (items.isEmpty()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                repository.moveToGalleryFolder(items, targetRelativePath)
            }
            refresh()
            val folder = outcome.targetFolder ?: GalleryFolders.folderName(targetRelativePath)
            when {
                outcome.failures.isEmpty() && outcome.successCount > 0 -> {
                    postMessage("Перенесено: ${outcome.successCount} → $folder")
                    onDone(true)
                }
                outcome.successCount > 0 -> {
                    postMessage(
                        "Перенесено: ${outcome.successCount}, ошибок: ${outcome.failures.size}. ${outcome.failures.first()}"
                    )
                    onDone(true)
                }
                outcome.failures.isNotEmpty() -> {
                    postMessage(outcome.failures.first())
                    onDone(false)
                }
                else -> {
                    postMessage("Фото уже в альбоме «$folder»")
                    onDone(false)
                }
            }
        }
    }

    fun renameGalleryAlbum(relativePath: String, rawNewName: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.renameGalleryFolder(relativePath, rawNewName)
            }
            result.onSuccess {
                refresh()
                postMessage("Альбом переименован")
                onDone(true)
            }.onFailure {
                refresh()
                postMessage(it.message ?: "Не удалось переименовать альбом")
                onDone(false)
            }
        }
    }

    fun deleteGalleryAlbum(relativePath: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    repository.deleteGalleryAlbum(relativePath)
                }
                refresh()
                when {
                    outcome.failures.isEmpty() && outcome.successCount > 0 -> {
                        postMessage("Удалено фото: ${outcome.successCount}")
                        onDone(true)
                    }
                    outcome.successCount > 0 -> {
                        postMessage(
                            "Удалено: ${outcome.successCount}, ошибок: ${outcome.failures.size}. ${outcome.failures.first()}"
                        )
                        onDone(true)
                    }
                    outcome.failures.isNotEmpty() -> {
                        postMessage(outcome.failures.first())
                        onDone(false)
                    }
                    else -> {
                        postMessage("В альбоме нет фото")
                        onDone(false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refresh()
                postMessage(e.message ?: "Не удалось удалить альбом")
                onDone(false)
            }
        }
    }

    fun setSimilarityThreshold(value: Float) {
        val clamped = SimilarityAnalyzer.clampThreshold(value)
        val changed = settings.similarityThreshold != clamped
        settings.similarityThreshold = clamped
        _ui.update { it.copy(similarityThreshold = clamped) }
        if (changed && _ui.value.smartRecognitionEnabled) {
            refresh()
        }
    }

    // ---------------------------------------------------------------- Smart recognition (OCR + визуальная схожесть)

    private fun scheduleSmart(queue: List<MediaItem>, albumPhotos: List<MediaItem>, albums: List<AlbumUi>) {
        if (!_ui.value.smartRecognitionEnabled) return
        if (queue.isEmpty()) return
        smartRequest = SmartRequest(queue, albumPhotos, albums)
        if (smartWorkerJob?.isActive != true) {
            smartWorkerJob = viewModelScope.launch { runSmartWorker() }
        }
    }

    private suspend fun runSmartWorker() {
        while (true) {
            val request = smartRequest ?: break
            smartRequest = null
            try {
                processSmartRequest(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Умное распознавание не удалось: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        smartWorkerJob = null
    }

    private fun cancelSmart() {
        smartRequest = null
        smartWorkerJob?.cancel()
        smartWorkerJob = null
    }

    private suspend fun processSmartRequest(request: SmartRequest) {
        if (!settings.smartRecognizeEnabled) return

        // 1. Фото из альбомов/объектов → эмбеддинги-образцы.
        val targetByPath = HashMap<String, Pair<String, String?>>()
        for (au in request.albums) {
            targetByPath[FolderNames.folderRelativePath(au.album.name, null).lowercase()] = au.album.name to null
            for (obj in au.objects) {
                targetByPath[FolderNames.folderRelativePath(au.album.name, obj.name).lowercase()] =
                    au.album.name to obj.name
            }
        }
        val refs = ArrayList<ReferenceEmbedding>()
        for (photo in request.albumPhotos) {
            if (smartRequest != null) return
            val path = FolderNames.normalizeRelativePath(photo.relativePath).lowercase()
            val target = targetByPath[path] ?: continue
            val vector = loadOrComputeEmbedding(photo) ?: continue
            refs.add(ReferenceEmbedding(photo.id, target.first, target.second, vector))
        }
        Log.i(TAG, "Smart recognition: refs=${refs.size}, queue=${request.queue.size}")

        // 2. Каждое фото очереди: OCR (для скриншотов) + схожесть с альбомами.
        for (item in request.queue) {
            if (smartRequest != null) return
            if (!settings.smartRecognizeEnabled) return
            if (_ui.value.queue.none { it.id == item.id }) continue
            var chosen: MoveSuggestion? = null
            if (item.source == "Скриншот") {
                val cached = container.recognitionCache.get(item)
                val ocrSuggestion: ScreenSuggestion? = if (cached.analyzed) {
                    cached.suggestion
                } else {
                    try {
                        val lines = container.screenshotOcr.recognize(item.uri)
                        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
                        container.recognitionCache.put(item, suggestion)
                        suggestion
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "OCR не удался для ${item.displayName}: ${e.message}")
                        null
                    }
                }
                chosen = ocrSuggestion
            }
            if (chosen == null && refs.isNotEmpty()) {
                val vector = loadOrComputeEmbedding(item)
                if (vector != null) {
                    val ranked = SimilarityAnalyzer.rankedTargets(vector, refs, excludeMediaId = item.id)
                    if (ranked.isNotEmpty()) {
                        Log.i(
                            TAG,
                            "Similarity ${item.displayName}: " + ranked.take(5).joinToString { s ->
                                val label = s.objectName?.let { "${s.albumName}—$it" } ?: s.albumName
                                "${label}=${String.format(java.util.Locale.US, "%.3f", s.score)}/${s.referenceCount}"
                            }
                        )
                    }
                    val similar = SimilarityAnalyzer.bestMatch(
                        vector = vector,
                        references = refs,
                        excludeMediaId = item.id,
                        minSimilarity = settings.similarityThreshold
                    )
                    if (similar != null) chosen = similar
                }
            }
            _ui.update { state ->
                if (state.queue.none { it.id == item.id }) {
                    state
                } else {
                    state.copy(
                        suggestions = if (chosen != null) {
                            state.suggestions + (item.id to chosen)
                        } else {
                            state.suggestions - item.id
                        }
                    )
                }
            }
        }
    }

    private suspend fun loadOrComputeEmbedding(item: MediaItem): FloatArray? {
        val cached = withContext(Dispatchers.IO) { container.embeddingStore.get(item.id) }
        if (cached != null && cached.size == item.size && cached.dateAddedMs == item.dateAddedMs) {
            return cached.vector
        }
        if (item.id in embedFailedIds) return null
        val vector = container.imageEmbedder.embed(item.uri)
        if (vector == null) {
            embedFailedIds.add(item.id)
            return null
        }
        withContext(Dispatchers.IO) {
            container.embeddingStore.put(item.id, item.size, item.dateAddedMs, vector)
        }
        return vector
    }

    fun setSmartRecognitionEnabled(enabled: Boolean) {
        settings.smartRecognizeEnabled = enabled
        if (!enabled) {
            cancelSmart()
            _ui.update { it.copy(smartRecognitionEnabled = false, suggestions = emptyMap()) }
        } else {
            _ui.update { it.copy(smartRecognitionEnabled = true) }
        }
        refresh()
    }

    fun applySuggestion(item: MediaItem, suggestion: MoveSuggestion?) {
        if (suggestion == null) return
        viewModelScope.launch {
            val albumId = withContext(Dispatchers.IO) {
                when (suggestion) {
                    is ScreenSuggestion -> repository.ensureMediaAlbum()
                    else -> repository.getAlbums()
                        .firstOrNull { it.name.equals(suggestion.albumName, ignoreCase = true) }?.id
                }
            }
            if (albumId == null) {
                postMessage("Альбом «${suggestion.albumName}» не найден")
                return@launch
            }
            moveToAlbum(listOf(item), albumId, suggestion.objectName) { }
        }
    }

    // ---------------------------------------------------------------- Updates

    private fun maybeAutoCheckUpdates() {
        if (autoUpdateChecked || !settings.onboardingDone) return
        autoUpdateChecked = true
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_ui.value.updateChecking || _ui.value.updateDownloading) return
        viewModelScope.launch {
            _ui.update { it.copy(updateChecking = true) }
            val result = withContext(Dispatchers.IO) {
                container.updateRepository.check(BuildConfig.VERSION_NAME)
            }
            _ui.update { it.copy(updateChecking = false) }
            when (result) {
                is UpdateCheckResult.Available -> _ui.update { it.copy(availableUpdate = result.info) }
                UpdateCheckResult.UpToDate -> if (manual) {
                    postMessage("Установлена последняя версия: ${BuildConfig.VERSION_NAME}")
                }
                is UpdateCheckResult.Failure -> if (manual) {
                    postMessage("Не удалось проверить обновления: ${result.message}")
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        if (_ui.value.updateDownloading) return
        _ui.update { it.copy(availableUpdate = null) }
    }

    fun downloadAndInstallUpdate() {
        val info = _ui.value.availableUpdate ?: return
        if (_ui.value.updateDownloading || _ui.value.updateChecking) return
        val updates = container.updateRepository
        if (!updates.canInstallPackages()) {
            postMessage("Разрешите установку обновлений для «ФотоАльбом» в настройках")
            updates.openInstallPermissionSettings()
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(updateDownloading = true, updateProgress = 0f) }
            val result = updates.downloadApk(info) { progress ->
                _ui.update { state -> state.copy(updateProgress = progress) }
            }
            result.onSuccess { file ->
                _ui.update { it.copy(updateDownloading = false, updateProgress = null) }
                updates.installApk(file).onSuccess {
                    _ui.update { it.copy(availableUpdate = null) }
                }.onFailure { error ->
                    postMessage("Не удалось запустить установку: ${error.message ?: "ошибка"}")
                }
            }.onFailure { error ->
                _ui.update { it.copy(updateDownloading = false, updateProgress = null) }
                postMessage("Не удалось скачать обновление: ${error.message ?: "ошибка сети"}")
            }
        }
    }

    // ---------------------------------------------------------------- Settings

    fun setQueueViewMode(mode: QueueViewMode) {
        settings.queueViewMode = mode.key
        _ui.update { it.copy(queueViewMode = mode) }
    }

    fun setBackgroundWatchEnabled(enabled: Boolean) {
        settings.backgroundWatchEnabled = enabled
        val app = getApplication<Application>()
        if (enabled) {
            if (settings.onboardingDone && Environment.isExternalStorageManager()) {
                MediaWatchService.start(app)
            }
            postMessage("Фоновая служба включена")
        } else {
            MediaWatchService.stop(app)
            postMessage("Фоновая служба выключена")
        }
        refresh()
    }

    fun addExcludedFolder(raw: String, onDone: (Boolean) -> Unit) {
        val normalized = FolderNames.normalizeRelativePath(raw)
        if (normalized.isEmpty()) {
            postMessage("Введите путь папки, например DCIM/Camera")
            onDone(false)
            return
        }
        val current = settings.excludedFolders
        if (current.any { it.equals(normalized, ignoreCase = true) }) {
            postMessage("Эта папка уже исключена")
            onDone(false)
            return
        }
        settings.excludedFolders = current + normalized
        refresh()
        onDone(true)
    }

    fun removeExcludedFolder(path: String) {
        settings.excludedFolders = settings.excludedFolders - path
        refresh()
    }

    private fun postMessage(message: String) {
        _messages.tryEmit(message)
    }

    companion object {
        private const val TAG = "AppViewModel"
    }
}
