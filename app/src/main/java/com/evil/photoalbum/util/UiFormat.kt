package com.evil.photoalbum.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val RU_LOCALE = Locale("ru")

fun formatDate(ms: Long): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", RU_LOCALE).format(Date(ms))

fun formatShortDate(ms: Long): String =
    SimpleDateFormat("d MMM, HH:mm", RU_LOCALE).format(Date(ms))

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes Б"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.roundToInt()} КБ"
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(RU_LOCALE, "%.1f МБ", mb)
    return String.format(RU_LOCALE, "%.2f ГБ", mb / 1024.0)
}
