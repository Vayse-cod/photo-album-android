package com.evil.photoalbum.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.evil.photoalbum.PhotoAlbumApp
import com.evil.photoalbum.data.MediaRepository
import com.evil.photoalbum.data.SettingsStore
import com.evil.photoalbum.notify.Notifications
import com.evil.photoalbum.util.FolderNames
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MediaWatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: MediaRepository
    private lateinit var settings: SettingsStore
    private var observer: ContentObserver? = null
    private var debounceJob: Job? = null
    private var watermarkId: Long = 0L
    private var observing = false

    override fun onCreate() {
        super.onCreate()
        val container = (application as PhotoAlbumApp).container
        repository = container.repository
        settings = container.settings
        Notifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Notifications.ACTION_STOP_WATCH) {
            settings.backgroundWatchEnabled = false
            stopWatching()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(
                this,
                Notifications.ONGOING_NOTIFICATION_ID,
                Notifications.buildOngoingNotification(this),
                type
            )
        } catch (e: Exception) {
            Log.w(TAG, "Не удалось перейти в foreground: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        settings.serviceRunning = true
        if (!observing) startObserving()
        return START_STICKY
    }

    private fun startObserving() {
        observing = true
        scope.launch {
            watermarkId = withContext(Dispatchers.IO) {
                runCatching { repository.getAllImages().maxOfOrNull { it.id } ?: 0L }.getOrDefault(0L)
            }
            val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    debounceJob?.cancel()
                    debounceJob = scope.launch {
                        delay(1500)
                        checkForNewPhotos()
                    }
                }
            }
            observer = obs
            applicationContext.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                obs
            )
        }
    }

    private suspend fun checkForNewPhotos() {
        if (!settings.backgroundWatchEnabled) return
        try {
            val newItems = withContext(Dispatchers.IO) {
                val all = repository.getAllImages()
                val maxId = all.maxOfOrNull { it.id } ?: watermarkId
                val excluded = settings.excludedFolders
                val fresh = all.filter { item ->
                    item.id > watermarkId &&
                        !FolderNames.isInAlbumRoot(item.relativePath) &&
                        !FolderNames.isInReturnRoot(item.relativePath) &&
                        !FolderNames.isInExcludedFolder(item.relativePath, excluded)
                }
                if (maxId > watermarkId) watermarkId = maxId
                fresh
            }
            if (newItems.isNotEmpty()) Notifications.notifyNewPhotos(this, newItems)
        } catch (e: Exception) {
            Log.w(TAG, "Ошибка проверки новых фото: ${e.message}")
        }
    }

    private fun stopWatching() {
        debounceJob?.cancel()
        observer?.let { runCatching { applicationContext.contentResolver.unregisterContentObserver(it) } }
        observer = null
        observing = false
        settings.serviceRunning = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        debounceJob?.cancel()
        observer?.let { runCatching { applicationContext.contentResolver.unregisterContentObserver(it) } }
        observer = null
        observing = false
        settings.serviceRunning = false
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "MediaWatchService"

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, MediaWatchService::class.java))
            }.onFailure { Log.w(TAG, "Не удалось запустить службу: ${it.message}") }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, MediaWatchService::class.java)) }
        }
    }
}
