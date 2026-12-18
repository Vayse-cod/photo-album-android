package com.evil.photoalbum.util

/**
 * Подсказка «куда перенести фото». Бывает двух видов:
 * - [ScreenSuggestion] — по тексту скриншота (OCR): фильм/сериал → «Посмотреть»;
 * - [SimilarSuggestion] — по визуальной схожести с фото из существующего альбома/объекта.
 */
sealed interface MoveSuggestion {
    val albumName: String
    val objectName: String?

    /** Человекочитаемое название цели: «Личное — Семья» или «Работа». */
    val targetLabel: String
        get() = labelFor(albumName, objectName)

    companion object {
        fun labelFor(albumName: String, objectName: String?): String =
            if (objectName.isNullOrBlank() || objectName.equals(albumName, ignoreCase = true)) {
                albumName
            } else {
                "$albumName — $objectName"
            }
    }
}
