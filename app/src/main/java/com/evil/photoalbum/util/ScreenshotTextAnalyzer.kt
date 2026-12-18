package com.evil.photoalbum.util

enum class MediaKind(val label: String) {
    MOVIE("Фильм"),
    SERIES("Сериал")
}

/** Подсказка по скриншоту: что это и куда положить. */
data class ScreenSuggestion(
    val kind: MediaKind,
    val title: String,
    override val albumName: String = ScreenshotTextAnalyzer.ALBUM_NAME,
    override val objectName: String
) : MoveSuggestion

/** Строка, распознанная OCR: текст, высота шрифта в пикселях и уверенность. */
data class OcrLine(
    val text: String,
    val heightPx: Int,
    val confidence: Float = 100f
)

/**
 * Эвристический анализ текста скриншота (без сети и без моделей):
 * 1) находит название: сначала в кавычках в любых строках (комментарии, описание, заголовок),
 *    затем после слов «фильм/сериал/…», и только потом — строки с самым крупным шрифтом;
 * 2) определяет «Фильм» или «Сериал»: по явным ключевым словам (сериал/сезон/серия/эпизод/S01E01;
 *    фильм/кино/трейлер/movie/film/trailer), а если их нет — по «киноконтексту» комментариев
 *    (актёр, режиссёр, сюжет, экранизация, вышел, пересматриваю и т.п.; тогда считаем фильмом);
 * 3) отбрасывает UI-шум YouTube (Shorts, Подписаться, просмотры, таймкоды, «Нравится», «Ответить»…);
 * 4) возвращает подсказку «Посмотреть → Фильмы/Сериалы».
 */
object ScreenshotTextAnalyzer {
    const val ALBUM_NAME = "Посмотреть"
    const val OBJECT_MOVIES = "Фильмы"
    const val OBJECT_SERIES = "Сериалы"

    private const val MIN_CONFIDENCE = 35f
    private const val BIG_LINE_RATIO = 0.80f
    private const val MAX_TITLE_LINES = 2
    private const val MAX_TITLE_LENGTH = 140
    private const val MAX_QUOTE_LENGTH = 90
    private const val MAX_TITLE_WORDS = 10

    private val SERIES_REGEX = Regex(
        "(?iu)(сериал|сезон|сери[яйюеи]|эпизод|season|episode|ep\\.?\\s*\\d+|\\bs\\d{1,2}\\s*e\\d{1,3}\\b)"
    )
    private val MOVIE_REGEX = Regex(
        "(?iu)(фильм|кинофильм|кинокартин|кино|трейлер|movie|film|trailer)"
    )

    /** Слова из обсуждения кино/сериалов: помогают понять, что в кавычках — название. */
    private val MEDIA_CONTEXT_REGEX = Regex(
        "(?iu)(акт[её]р|актрис|режисс[её]р|сценарист|сценари|сюжет|персонаж|экранизац|премьер|прокат|кастинг|дубляж|саундтрек|произведени|пересматр|пересмотр|вышел|вышла|вышло|выходит|посмотрел|посмотрела|смотрел|смотрела|советую|рекомендую|\\bроль\\b|\\bкниг|\\bроман|\\bавтор|\\bоскар\\b|\\bтв\\b|\\bnetflix\\b|\\bhbo\\b|\\bactor|\\bactress|\\bdirector\\b|\\bplot\\b)"
    )

    private val LEADING_KIND_REGEX = Regex(
        "(?iu)^(новый\\s+|новая\\s+|новое\\s+)?(сериал|мини-?сериал|мультсериал|фильм|кинофильм|мультфильм)\\s*[:\\-—–]?\\s*"
    )
    private val TRAILING_SEPARATOR_REGEX = Regex("[\\s|•·\\-—–,;:]+$")
    private val MULTI_SPACES = Regex("\\s+")

    private val NORMALIZED_QUOTE_REGEX = Regex("\"([^\"\\n]{2,90})\"")

    /** Слова-маркеры, после которых может идти название. */
    private val KEYWORD_SPLIT_REGEX = Regex(
        "(?iu)\\b(сериал|мини-?сериал|мультсериал|фильм|кинофильм|мультфильм|кино|трейлер|movie|film|series|trailer)\\b\\s*([:\\-—–])?\\s*"
    )

    /** «Вторая жизнь Уве — отличный фильм» / «Дюна: это фильм» → берём часть до тире/двоеточия. */
    private val TITLE_BEFORE_KIND_REGEX = Regex(
        "(?iu)^(.{2,90}?)\\s*[—–\\-:,]\\s*(?:это\\s+)?(?:(?:отличн|хорош|замечательн|великолепн|лучш|неплох|интересн|современн|нов|стар|добр|любим|мо[йяё]|наш|известн|популярн|российск|советск|зарубежн|американск|французск|корейск|японск|британск)[а-яё]*\\s+)?(?:фильм|сериал|мультфильм|мини-?сериал|кинокартин[а-яё]*|трейлер|movie|film|series|trailer)\\b.*$"
    )

    private val BAD_TAIL_FIRST_WORDS = setOf(
        "это", "вышел", "вышла", "вышло", "выходит", "уже", "сейчас", "скоро", "онлайн",
        "бесплатно", "смотреть", "сезон", "сезоны", "серия", "серии", "сериал", "сериалы",
        "фильм", "фильмы", "кино", "трейлер", "все", "всё", "новый", "новая", "новое", "на", "в",
        "с", "о", "об", "про", "для", "от", "до", "по", "как", "что", "где", "когда", "или",
        "все", "серии", "сезонов", "сезона"
    )

    private val UI_EXACT = setOf(
        "shorts", "youtube", "подписаться", "вы подписаны", "подписан", "поделиться", "сохранить",
        "нравится", "не нравится", "комментарии", "комментарий", "скачать", "отправить",
        "пожаловаться", "смотреть позже", "назад", "поиск", "главная", "библиотека", "подписки",
        "войти", "remix", "remix this video", "share", "save", "like", "dislike", "comments",
        "subscribe", "subscribed", "watch later", "download", "send", "report", "cancel", "ok",
        "настройки", "готово", "отмена", "ещё", "еще", "описание", "показать больше",
        "ответить", "ответы", "показать ответы", "показать больше ответов", "скрыть ответы",
        "перевести", "посмотреть перевод", "свернуть", "только что", "топ", "сначала",
        "пожаловаться на комментарий", "ответить @"
    )
    /** Типовые фразы из описаний/заголовков, которые не являются названием. */
    private val NON_TITLE_PHRASES = setOf(
        "смотреть онлайн", "смотреть бесплатно", "смотреть в хорошем качестве", "новинки кино",
        "лучшие фильмы", "лучшие сериалы", "топ фильмов", "топ сериалов", "подборка фильмов",
        "подборка сериалов", "премьера", "трейлер", "официальный трейлер", "все серии",
        "все сезоны", "новый сезон", "описание", "показать больше", "читать далее",
        "watch online", "official trailer", "full movie", "best movies", "top movies"
    )
    private val UI_PATTERNS = listOf(
        Regex("(?iu)^\\d{1,2}:\\d{2}(:\\d{2})?$"),
        Regex("(?iu)^[\\d\\s.,]+\\s*(тыс\\.?|млн\\.?|млрд\\.?|k|m|b)?\\s*(просмотр[а-яё]*|views?)?$"),
        Regex("(?iu)^(\\d+\\s*)?(секунд[уы]?|минут[уы]?|час(ов|а)?|ч\\.?|дн[яей]|день|недел[иью]|месяц[аев]?|год[а]?|лет)\\s+назад$"),
        Regex("(?iu)^\\d+\\s*[a-z]+\\s+ago$"),
        Regex("(?iu)^(нравится|likes?)\\s*[\\d\\s.,]+[а-яёa-z.]*$"),
        Regex("(?iu)^[\\d\\s.,]+\\s*(комментари[а-яё]*|comments?|ответ[а-яё]*|replies)$"),
        Regex("(?iu)^@[\\w.\\-]+$"),
        Regex("(?iu)^(ответить|нравится|поделиться|пожаловаться)(\\s+@[\\w.\\-]+)?$")
    )

    private data class QuoteOccurrence(
        val title: String,
        val heightPx: Int,
        val lineText: String,
        val lineIndex: Int
    )

    private data class QuoteCandidate(
        val title: String,
        val count: Int,
        val hasExplicitKind: Boolean,
        val hasContext: Boolean,
        val isBig: Boolean,
        val firstIndex: Int,
        val score: Int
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

    private fun isValidTitle(title: String, maxLength: Int = MAX_QUOTE_LENGTH): Boolean {
        if (title.length < 2 || title.length > maxLength) return false
        if (title.count { it.isLetter() } < 2) return false
        if (title.lowercase() in UI_EXACT) return false
        if (title.lowercase() in NON_TITLE_PHRASES) return false
        if (title.length > 10 && isNoiseLine(title)) return false
        if (title.any { it == '@' || it == '#' || it == '/' || it == '<' || it == '>' }) return false
        val words = title.split(MULTI_SPACES).filter { it.isNotBlank() }
        if (words.size > MAX_TITLE_WORDS) return false
        val last = title.trimEnd().lastOrNull() ?: return false
        if (last == '?' || last == '!') return false
        return true
    }

    /** Все виды кавычек OCR приводит к одному виду, чтобы находить «…», “…”, „…“ и "...". */
    private fun normalizeQuotes(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(if (ch == '«' || ch == '»' || ch == '“' || ch == '”' || ch == '„' || ch == '‟') '"' else ch)
        }
        return sb.toString()
    }

    private fun collectQuoteOccurrences(lines: List<OcrLine>): List<QuoteOccurrence> {
        val result = ArrayList<QuoteOccurrence>()
        for (i in lines.indices) {
            var joined = normalizeQuotes(lines[i].text)
            var j = i
            var guard = 0
            while (joined.count { it == '"' } % 2 != 0 && j + 1 < lines.size && guard < 2) {
                j++
                guard++
                joined = "$joined ${normalizeQuotes(lines[j].text)}"
            }
            val height = maxOf(lines[i].heightPx, lines[j].heightPx)
            for (match in NORMALIZED_QUOTE_REGEX.findAll(joined)) {
                val raw = match.groupValues[1].trim()
                if (raw.length < 2) continue
                val cleaned = cleanTitle(raw).take(MAX_QUOTE_LENGTH).trim()
                if (!isValidTitle(cleaned)) continue
                result.add(QuoteOccurrence(cleaned, height, lines[i].text, i))
            }
        }
        return result
    }

    private fun pickQuoteTitle(
        lines: List<OcrLine>,
        screenExplicitKind: MediaKind?,
        maxHeight: Int
    ): String? {
        val occurrences = collectQuoteOccurrences(lines)
        if (occurrences.isEmpty()) return null
        val grouped = occurrences.groupBy { it.title.lowercase() }
        val candidates = grouped.values.mapNotNull { occs ->
            val first = occs.minByOrNull { it.lineIndex } ?: return@mapNotNull null
            val title = first.title
            val count = occs.size
            val hasExplicitKind = occs.any { detectKind(it.lineText + " " + title) != null }
            val hasContext = hasExplicitKind || occs.any { MEDIA_CONTEXT_REGEX.containsMatchIn(it.lineText) }
            val isBig = occs.any { it.heightPx >= maxHeight * BIG_LINE_RATIO }
            val wordCount = title.split(MULTI_SPACES).size
            val accepted = hasExplicitKind || hasContext || isBig || count >= 2 ||
                (screenExplicitKind != null && wordCount >= 2)
            if (!accepted) return@mapNotNull null
            // Одиночное слово без контекста/повтора/крупного шрифта — скорее реплика, чем название.
            if (wordCount == 1 && !hasExplicitKind && !hasContext && !isBig && count < 2) {
                return@mapNotNull null
            }
            val score = count * 50 +
                (if (hasExplicitKind) 25 else 0) +
                (if (hasContext) 15 else 0) +
                (if (isBig) 20 else 0) +
                wordCount.coerceAtMost(6) * 3
            QuoteCandidate(title, count, hasExplicitKind, hasContext, isBig, first.lineIndex, score)
        }
        return candidates
            .sortedWith(compareByDescending<QuoteCandidate> { it.score }
                .thenBy { it.firstIndex }
                .thenByDescending { it.title.length })
            .firstOrNull()
            ?.title
    }

    private fun pickKeywordTitle(lines: List<OcrLine>): String? {
        for (line in lines) {
            val text = line.text
            // «Вторая жизнь Уве — отличный фильм»
            TITLE_BEFORE_KIND_REGEX.find(text)?.let { m ->
                val before = m.groupValues[1].trim().trim('«', '»', '"', '“', '”', '\'', ' ', '-', '—', '–', ',', ':', ';', '|')
                val cleanedBefore = cleanTitle(before).take(MAX_QUOTE_LENGTH).trim()
                if (isValidTitle(cleanedBefore) && cleanedBefore.firstOrNull()?.isUpperCase() == true) {
                    return cleanedBefore
                }
            }
            for (match in KEYWORD_SPLIT_REGEX.findAll(text)) {
                val restRaw = text.substring(match.range.last + 1).trim()
                val separator = match.groupValues[2].isNotEmpty()
                var rest = restRaw.trimStart(' ', ':', '-', '—', '–', ',', ';', '.', '|')
                if (rest.length < 2) continue
                if (rest.firstOrNull()?.isDigit() == true) continue
                if (rest.firstOrNull()?.isLetter() != true) continue
                if (!separator && rest.firstOrNull()?.isUpperCase() != true) continue
                val cleaned = cleanTitle(rest).take(MAX_QUOTE_LENGTH).trim()
                if (!isValidTitle(cleaned)) continue
                val firstWord = cleaned.substringBefore(' ').trim('«', '»', '"', ',', ':', ';', '—', '–', '-').lowercase()
                if (firstWord in BAD_TAIL_FIRST_WORDS) continue
                return cleaned
            }
        }
        return null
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
        val valid = lines
            .map { OcrLine(it.text.trim().replace(MULTI_SPACES, " "), it.heightPx, it.confidence) }
            .filter { it.heightPx > 0 && it.confidence >= MIN_CONFIDENCE && it.text.isNotBlank() && !isNoiseLine(it.text) }
        if (valid.isEmpty()) return null
        val allText = valid.joinToString(" ") { it.text }
        val explicitKind = detectKind(allText)
        val hasContext = MEDIA_CONTEXT_REGEX.containsMatchIn(allText)
        val maxHeight = valid.maxOf { it.heightPx }

        val quoteTitle = pickQuoteTitle(valid, explicitKind, maxHeight)
        val keywordTitle = if (quoteTitle == null) pickKeywordTitle(valid) else null
        val foundInText = quoteTitle != null || keywordTitle != null

        val kind = explicitKind ?: if (hasContext && foundInText) MediaKind.MOVIE else null
        if (kind == null) return null

        val title = quoteTitle
            ?: keywordTitle
            ?: pickTitle(lines)
            ?: return null
        val objectName = when (kind) {
            MediaKind.MOVIE -> OBJECT_MOVIES
            MediaKind.SERIES -> OBJECT_SERIES
        }
        return ScreenSuggestion(kind = kind, title = title, objectName = objectName)
    }
}
