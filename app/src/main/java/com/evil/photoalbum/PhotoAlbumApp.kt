package com.evil.photoalbum

import android.app.Application
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.evil.photoalbum.data.AppDatabase
import com.evil.photoalbum.data.EmbeddingStore
import com.evil.photoalbum.data.MediaRepository
import com.evil.photoalbum.data.RecognitionCache
import com.evil.photoalbum.data.SettingsStore
import com.evil.photoalbum.notify.Notifications
import com.evil.photoalbum.recognition.ImageEmbedder
import com.evil.photoalbum.recognition.TesseractOcr
import com.evil.photoalbum.service.WatchWorker
import com.evil.photoalbum.update.UpdateRepository
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val settings: SettingsStore = SettingsStore(context)
    val db: AppDatabase = AppDatabase.get(context)
    val repository: MediaRepository = MediaRepository(context, db, settings)
    val updateRepository: UpdateRepository = UpdateRepository(context)
    val recognitionCache: RecognitionCache = RecognitionCache(context)
    val screenshotOcr: TesseractOcr = TesseractOcr(context)
    val imageEmbedder: ImageEmbedder = ImageEmbedder(context)
    val embeddingStore: EmbeddingStore = EmbeddingStore(context)
}

class PhotoAlbumApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.ensureChannels(this)
        runCatching {
            val request = PeriodicWorkRequestBuilder<WatchWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "media_watch_fallback",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
