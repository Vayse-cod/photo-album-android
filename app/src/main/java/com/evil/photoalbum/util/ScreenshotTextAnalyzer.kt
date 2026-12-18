package com.evil.photoalbum.util

enum class MediaKind(val label: String) {
    MOVIE("Фильм"),
    SERIES("Сериал")
}

/** Подсказка по скриншоту: что это и куда положить. */
data class ScreenSuggestion(
    val kind: MediaKind,
    val title: String,
    val albumName: String = ScreenshotTextAnalyzer.ALBUM_NAME,
    val objectName: String
)

/** Строка, распознанная OCR: текст, высота шрифта в пикселях и уверенность. */
data class OcrLine(
    val text: String,
    val heightPx: Int,
    val confidence: Float = 100f
)

/**
 * Эвристический анализ текста скриншота (без сети и без моделей):
 * 1) выбирает заголовок — строки с самым крупным шрифтом, отбрасывая UI-шум YouTube;
 * 2) определяет «Фильм» или «Сериал» по ключевым словам;
 * 3) возвращает подсказку «Посмотреть → Фильмы/Сериалы».
 */
object ScreenshotTextAnalyzer {
    const val ALBUM_NAME = "Посмотреть"
    const val OBJECT_MOVIES = "Фильмы"
    const val OBJECT_SERIES = "Сериалы"

    private const val MIN_CONFIDENCE = 35f
    private const val BIG_LINE_RATIO = 0.80f
    private const val MAX_TITLE_LINES = 2
    private const val MAX_TITLE_LENGTH = 140

    private val SERIES_REGEX = Regex(
        "(?iu)(сериал|сезон|сери[яйюеи]|эпизод|season|episode|ep\\.?\\s*\\d+|\\bs\\d{1,2}\\s*e\\d{1,3}\\b)"
    )
    private val MOVIE_REGEX = Regex(
        "(?iu)(фильм|кинофильм|кинокартин|кино|трейлер|movie|film|trailer)"
    )
    private val LEADING_KIND_REGEX = Regex(
        "(?iu)^(новый\\s+|новая\\s+|новое\\s+)?(сериал|мини-?сериал|мультсериал|фильм|кинофильм|мультфильм)\\s*[:\\-—–]?\\s*"
    )
    private val TRAILING_SEPARATOR_REGEX = Regex("[\\s|•·\\-—–,;:]+$")
    private val MULTI_SPACES = Regex("\\s+")

    private val UI_EXACT = setOf(
        "shorts", "youtube", "подписаться", "вы подписаны", "подписан", "поделиться", "сохранить",
        "нравится", "не нравится", "комментарии", "комментарий", "скачать", "отправить",
        "пожаловаться", "смотреть позже", "назад", "поиск", "главная", "библиотека", "подписки",
        "войти", "remix", "remix this video", "share", "save", "like", "dislike", "comments",
        "subscribe", "subscribed", "watch later", "download", "send", "report", "cancel", "ok",
        "настройки", "готово", "отмена", "ещё", "еще", "описание", "показать больше"
    )
    private val UI_PATTERNS = listOf(
        Regex("(?iu)^\\d{1,2}:\\d{2}(:\\d{2})?$"),
        Regex("(?iu)^[\\d\\s.,]+\\s*(тыс\\.?|млн\\.?|млрд\\.?|k|m|b)?\\s*(просмотр[а-яё]*|views?)?$"),
        Regex("(?iu)^(\\d+\\s*)?[а-яё]+\\s+назад$"),
        Regex("(?iu)^\\d+\\s*[a-z]+\\s+ago$"),
        Regex("(?iu)^(нравится|likes?)\\s*[\\d\\s.,]+[а-яёa-z.]*$"),
        Regex("(?iu)^[\\d\\s.,]+\\s*(комментари[а-яё]*|comments?)$")
    )

    private fun isNoiseLine(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return true
        if (t.none { it.isLetter() }) return true
        if (t.length < 2) return true
        if (t.lowercase() in UI_EXACT) return true
        return UI_PATTERNS.any { it.matches(t) }
    }

    private fun cleanTitle(text: String): String {
        var t = text.trim()
        t = LEADING_KIND_REGEX.replace(t, "")
        t = t.replace("«", "").replace("»", "").replace("\"", "").replace("“", "").replace("”", "")
        t = t.trim().trim('«', '»', '"', '“', '”', '\'', ' ', '-', '—', '–', ',', ':', ';', '|')
        t = TRAILING_SEPARATOR_REGEX.replace(t, "")
        return t.replace(MULTI_SPACES, " ").trim()
    }

    fun pickTitle(lines: List<OcrLine>): String? {
        val candidates = lines
            .map { OcrLine(it.text.trim().replace(MULTI_SPACES, " "), it.heightPx, it.confidence) }
            .filter { it.heightPx > 0 && it.confidence >= MIN_CONFIDENCE && !isNoiseLine(it.text) }
        if (candidates.isEmpty()) return null
        val maxHeight = candidates.maxOf { it.heightPx }
        val big = candidates.filter { it.heightPx >= maxHeight * BIG_LINE_RATIO }.take(MAX_TITLE_LINES)
        val raw = big.joinToString(" ") { it.text }.trim()
        if (raw.isEmpty()) return null
        val cleaned = cleanTitle(raw).take(MAX_TITLE_LENGTH).trim()
        return cleaned.ifEmpty { raw.take(MAX_TITLE_LENGTH) }
    }

    fun detectKind(text: String): MediaKind? = when {
        SERIES_REGEX.containsMatchIn(text) -> MediaKind.SERIES
        MOVIE_REGEX.containsMatchIn(text) -> MediaKind.MOVIE
        else -> null
    }

    fun analyze(lines: List<OcrLine>): ScreenSuggestion? {
        if (lines.isEmpty()) return null
        val title = pickTitle(lines) ?: return null
        val allText = lines
            .filter { it.confidence >= MIN_CONFIDENCE && it.text.isNotBlank() }
            .joinToString(" ") { it.text }
        val kind = detectKind(allText) ?: return null
        val objectName = when (kind) {
            MediaKind.MOVIE -> OBJECT_MOVIES
            MediaKind.SERIES -> OBJECT_SERIES
        }
        return ScreenSuggestion(kind = kind, title = title, objectName = objectName)
    }
}
