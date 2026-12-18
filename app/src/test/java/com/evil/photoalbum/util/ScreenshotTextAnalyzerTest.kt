package com.evil.photoalbum.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotTextAnalyzerTest {

    @Test
    fun recognizesRussianSeriesScreenshot() {
        val lines = listOf(
            OcrLine("Shorts", 22),
            OcrLine("Сериал «Слово пацана. Кровь на асфальте»", 62, 92f),
            OcrLine("1 сезон, все серии — смотреть онлайн", 46, 88f),
            OcrLine("Кинопоиск", 34, 90f),
            OcrLine("1,2 млн просмотров", 26, 90f),
            OcrLine("2 дня назад", 26, 90f),
            OcrLine("Нравится", 28, 90f),
            OcrLine("Поделиться", 28, 90f),
            OcrLine("Сохранить", 28, 90f),
            OcrLine("12:34", 24, 90f)
        )
        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(MediaKind.SERIES, suggestion.kind)
        assertEquals("Сериалы", suggestion.objectName)
        assertEquals("Посмотреть", suggestion.albumName)
        assertTrue(suggestion.title.contains("Слово пацана"))
    }

    @Test
    fun recognizesMovieTrailerScreenshot() {
        val lines = listOf(
            OcrLine("Фильм «Дюна: Часть вторая»", 58, 93f),
            OcrLine("Официальный трейлер", 44, 90f),
            OcrLine("Премьера фильма 2026", 30, 88f),
            OcrLine("12 тыс. просмотров", 24, 90f),
            OcrLine("Поделиться", 26, 90f)
        )
        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(MediaKind.MOVIE, suggestion.kind)
        assertEquals("Фильмы", suggestion.objectName)
        assertEquals("Дюна: Часть вторая", suggestion.title)
    }

    @Test
    fun titleWrappedInTwoLinesIsJoined() {
        val lines = listOf(
            OcrLine("Сериал «Слово пацана.", 56, 92f),
            OcrLine("Кровь на асфальте»", 56, 92f),
            OcrLine("Смотреть онлайн", 30, 90f),
            OcrLine("Подписаться", 24, 90f)
        )
        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(MediaKind.SERIES, suggestion.kind)
        assertEquals("Слово пацана. Кровь на асфальте", suggestion.title)
    }

    @Test
    fun kindCanComeFromSmallerDescriptionLine() {
        val lines = listOf(
            OcrLine("Друзья", 64, 94f),
            OcrLine("Сериал, 10 сезонов", 30, 88f),
            OcrLine("1,2 млн просмотров", 24, 90f)
        )
        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(MediaKind.SERIES, suggestion.kind)
        assertEquals("Друзья", suggestion.title)
    }

    @Test
    fun recognizesEnglishMovieScreenshot() {
        val lines = listOf(
            OcrLine("Dune: Part Two - Official Trailer", 54, 93f),
            OcrLine("Movie", 28, 88f),
            OcrLine("1.2M views", 22, 90f),
            OcrLine("Share", 24, 90f)
        )
        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(MediaKind.MOVIE, suggestion.kind)
        assertEquals("Фильмы", suggestion.objectName)
        assertTrue(suggestion.title.contains("Dune"))
    }

    @Test
    fun regularScreenshotWithoutMediaKeywordsGetsNoSuggestion() {
        val lines = listOf(
            OcrLine("Настройки", 60, 94f),
            OcrLine("Wi-Fi", 36, 92f),
            OcrLine("Подключено", 26, 90f),
            OcrLine("Батарея", 30, 90f),
            OcrLine("Поделиться", 24, 90f)
        )
        assertNull(ScreenshotTextAnalyzer.analyze(lines))
    }

    @Test
    fun lowConfidenceNoiseIsIgnored() {
        val lines = listOf(
            OcrLine("ФИЛЬМ КИНО ТРЕЙЛЕР", 70, 12f),
            OcrLine("Сериал «Тихий Дон»", 56, 90f),
            OcrLine("1 сезон", 30, 88f)
        )
        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(MediaKind.SERIES, suggestion.kind)
        assertEquals("Тихий Дон", suggestion.title)
    }

    @Test
    fun emptyInputGetsNoSuggestion() {
        assertNull(ScreenshotTextAnalyzer.analyze(emptyList()))
    }

    @Test
    fun detectKindPrefersSeriesWhenBothSignalsPresent() {
        assertEquals(MediaKind.SERIES, ScreenshotTextAnalyzer.detectKind("Сериал X — трейлер 1 сезона"))
        assertEquals(MediaKind.MOVIE, ScreenshotTextAnalyzer.detectKind("Новый фильм 2026 — трейлер"))
        assertNull(ScreenshotTextAnalyzer.detectKind("Просто текст"))
    }

    @Test
    fun strayQuotesAreRemovedFromJoinedTitle() {
        val lines = listOf(
            OcrLine("Фильм «Дюна: Часть вторая»", 56, 93f),
            OcrLine("Официальный трейлер»", 50, 90f),
            OcrLine("12 тыс. просмотров", 24, 90f)
        )
        val suggestion = ScreenshotTextAnalyzer.analyze(lines)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(MediaKind.MOVIE, suggestion.kind)
        assertFalse(suggestion.title.contains("«"))
        assertFalse(suggestion.title.contains("»"))
        assertEquals("Дюна: Часть вторая Официальный трейлер", suggestion.title)
    }
}
