package com.evil.photoalbum.data

import android.content.Context
import com.evil.photoalbum.util.QueueViewMode
import com.evil.photoalbum.util.SimilarityAnalyzer

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("photo_album_settings", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var seeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_SEEDED, value).apply()

    var backgroundWatchEnabled: Boolean
        get() = prefs.getBoolean(KEY_BACKGROUND_WATCH, true)
        set(value) = prefs.edit().putBoolean(KEY_BACKGROUND_WATCH, value).apply()

    /** 0 — разбираем все фото; иначе — только добавленные позже указанного времени (секунды epoch). */
    var minDateAddedSec: Long
        get() = prefs.getLong(KEY_MIN_DATE_ADDED, 0L)
        set(value) = prefs.edit().putLong(KEY_MIN_DATE_ADDED, value).apply()

    /** Флаг для fallback-проверки через WorkManager: служба наблюдения запущена. */
    var serviceRunning: Boolean
        get() = prefs.getBoolean(KEY_SERVICE_RUNNING, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVICE_RUNNING, value).apply()

    var workerLastCheckSec: Long
        get() = prefs.getLong(KEY_WORKER_LAST_CHECK, 0L)
        set(value) = prefs.edit().putLong(KEY_WORKER_LAST_CHECK, value).apply()

    var excludedFolders: Set<String>
        get() = prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, value).apply()

    /** Выбранный режим отображения очереди: list / grid / table. */
    var queueViewMode: String
        get() = prefs.getString(KEY_QUEUE_VIEW_MODE, QueueViewMode.LIST.key) ?: QueueViewMode.LIST.key
        set(value) = prefs.edit().putString(KEY_QUEUE_VIEW_MODE, value).apply()

    /** Умное распознавание фильмов/сериалов на скриншотах (офлайн-OCR). */
    var smartRecognizeEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMART_RECOGNIZE, true)
        set(value) = prefs.edit().putBoolean(KEY_SMART_RECOGNIZE, value).apply()

    /** Создан ли служебный альбом «Посмотреть» с объектами «Фильмы»/«Сериалы». */
    var mediaAlbumSeeded: Boolean
        get() = prefs.getBoolean(KEY_MEDIA_ALBUM_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_MEDIA_ALBUM_SEEDED, value).apply()

    /** Порог визуальной схожести (0.50..0.95): ниже — больше подсказок, выше — только уверенные совпадения. */
    var similarityThreshold: Float
        get() = SimilarityAnalyzer.clampThreshold(
            prefs.getFloat(KEY_SIMILARITY_THRESHOLD, SimilarityAnalyzer.DEFAULT_THRESHOLD)
        )
        set(value) = prefs.edit()
            .putFloat(KEY_SIMILARITY_THRESHOLD, SimilarityAnalyzer.clampThreshold(value))
            .apply()

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_SEEDED = "seeded"
        private const val KEY_BACKGROUND_WATCH = "background_watch_enabled"
        private const val KEY_MIN_DATE_ADDED = "min_date_added_sec"
        private const val KEY_SERVICE_RUNNING = "service_running"
        private const val KEY_WORKER_LAST_CHECK = "worker_last_check_sec"
        private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        private const val KEY_QUEUE_VIEW_MODE = "queue_view_mode"
        private const val KEY_SMART_RECOGNIZE = "smart_recognize_enabled"
        private const val KEY_MEDIA_ALBUM_SEEDED = "media_album_seeded"
        private const val KEY_SIMILARITY_THRESHOLD = "similarity_threshold"
    }
}
