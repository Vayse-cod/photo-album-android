package com.evil.photoalbum.service

import android.content.Context
import android.os.Environment
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.evil.photoalbum.PhotoAlbumApp
import com.evil.photoalbum.notify.Notifications
import com.evil.photoalbum.util.FolderNames

/**
 * Резервная периодическая проверка (раз в ~15 минут) на случай, если система
 * остановила foreground-службу. Когда служба работает, проверка ничего не делает.
 */
class WatchWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as PhotoAlbumApp).container
        val settings = container.settings
        if (!settings.onboardingDone || !settings.backgroundWatchEnabled) return Result.success()
        if (!Environment.isExternalStorageManager()) return Result.success()
        val nowSec = System.currentTimeMillis() / 1000L
        val lastCheck = settings.workerLastCheckSec
        if (settings.serviceRunning) {
            settings.workerLastCheckSec = nowSec
            return Result.success()
        }
        if (lastCheck == 0L) {
            settings.workerLastCheckSec = nowSec
            return Result.success()
        }
        return try {
            val all = container.repository.getAllImages()
            val excluded = settings.excludedFolders
            val fresh = all.filter { item ->
                val sec = item.dateAddedMs / 1000L
                sec > lastCheck &&
                    !FolderNames.isInAlbumRoot(item.relativePath) &&
                    !FolderNames.isInReturnRoot(item.relativePath) &&
                    !FolderNames.isInExcludedFolder(item.relativePath, excluded)
            }
            settings.workerLastCheckSec = nowSec
            if (fresh.isNotEmpty()) Notifications.notifyNewPhotos(applicationContext, fresh)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Ошибка фоновой проверки: ${e.message}")
            Result.success()
        }
    }

    companion object {
        private const val TAG = "WatchWorker"
    }
}
