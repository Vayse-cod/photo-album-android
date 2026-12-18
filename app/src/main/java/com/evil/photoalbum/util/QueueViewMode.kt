package com.evil.photoalbum.util

/** Режим отображения очереди «Разобрать». */
enum class QueueViewMode(val key: String, val label: String) {
    LIST("list", "Список"),
    GRID("grid", "Плитка"),
    TABLE("table", "Таблица");

    companion object {
        fun fromKey(key: String?): QueueViewMode =
            entries.firstOrNull { it.key == key } ?: LIST
    }
}
