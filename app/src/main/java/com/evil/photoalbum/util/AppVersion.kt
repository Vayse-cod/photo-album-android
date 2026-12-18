package com.evil.photoalbum.util

/** Сравнение версий вида "1.2", "v1.2.1" без внешних библиотек. */
object AppVersion {
    fun normalize(tag: String?): String =
        tag.orEmpty().trim().removePrefix("v").removePrefix("V")

    fun parts(version: String?): List<Int> =
        Regex("\\d+").findAll(version.orEmpty()).map { it.value.toIntOrNull() ?: 0 }.toList()

    fun isNewer(remote: String?, current: String?): Boolean {
        val remoteParts = parts(normalize(remote))
        val currentParts = parts(normalize(current))
        if (remoteParts.isEmpty()) return false
        val size = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until size) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}
