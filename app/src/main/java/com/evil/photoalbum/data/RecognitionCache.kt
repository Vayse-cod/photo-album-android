package com.evil.photoalbum.data

import android.content.Context
import com.evil.photoalbum.util.MediaKind
import com.evil.photoalbum.util.ScreenSuggestion
import com.evil.photoalbum.util.ScreenshotTextAnalyzer
import org.json.JSONObject

data class CachedRecognition(
    val analyzed: Boolean,
    val suggestion: ScreenSuggestion?
)

/**
 * Кэш результатов OCR по MediaStore ID: хранит и «ничего не найдено»,
 * чтобы не распознавать один и тот же скриншот повторно при каждом запуске.
 */
class RecognitionCache(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("ocr_cache", Context.MODE_PRIVATE)

    fun get(item: MediaItem): CachedRecognition {
        val raw = prefs.getString(key(item.id), null)
            ?: return CachedRecognition(analyzed = false, suggestion = null)
        return runCatching {
            val json = JSONObject(raw)
            if (json.optString("path") != item.relativePath || json.optString("name") != item.displayName) {
                return@runCatching CachedRecognition(analyzed = false, suggestion = null)
            }
            val kind = runCatching { MediaKind.valueOf(json.optString("kind")) }.getOrNull()
            val title = json.optString("title")
            val suggestion = if (kind != null && title.isNotBlank()) {
                ScreenSuggestion(
                    kind = kind,
                    title = title,
                    objectName = if (kind == MediaKind.MOVIE) {
                        ScreenshotTextAnalyzer.OBJECT_MOVIES
                    } else {
                        ScreenshotTextAnalyzer.OBJECT_SERIES
                    }
                )
            } else {
                null
            }
            CachedRecognition(analyzed = true, suggestion = suggestion)
        }.getOrElse { CachedRecognition(analyzed = false, suggestion = null) }
    }

    fun put(item: MediaItem, suggestion: ScreenSuggestion?) {
        val json = JSONObject().apply {
            put("path", item.relativePath)
            put("name", item.displayName)
            put("kind", suggestion?.kind?.name ?: "NONE")
            put("title", suggestion?.title ?: "")
        }
        prefs.edit().putString(key(item.id), json.toString()).apply()
    }

    companion object {
        private fun key(mediaId: Long): String = "media_$mediaId"
    }
}
