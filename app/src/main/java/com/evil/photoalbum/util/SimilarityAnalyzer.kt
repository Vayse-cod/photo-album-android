package com.evil.photoalbum.util

import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Фото, уже лежащее в альбоме/объекте, вместе с его визуальным эмбеддингом. */
class ReferenceEmbedding(
    val mediaId: Long,
    val albumName: String,
    val objectName: String?,
    val vector: FloatArray
)

/** Подсказка по визуальной схожести: новое фото похоже на содержимое альбома/объекта. */
data class SimilarSuggestion(
    override val albumName: String,
    override val objectName: String?,
    /** Близость к самому похожему фото цели (косинус, 0..1; отрицательные значения не предлагаются). */
    val similarity: Float,
    /** Сколько фото-образцов в цели (для диагностики/логов). */
    val referenceCount: Int,
    /** ID самого похожего фото из альбома (для отладки/логов). */
    val bestMediaId: Long
) : MoveSuggestion

/**
 * Чистая логика подбора альбома по визуальной схожести (без Android API, покрывается unit-тестами).
 * Для каждой цели (альбом + объект) берётся максимальная косинусная близость к её фото-образцам
 * («новое фото похоже хотя бы на одно фото из альбома»), затем выбирается лучшая цель.
 * Подсказка выдаётся, только если:
 *  - близость не ниже [minSimilarity];
 *  - отрыв от второй по близости цели не меньше [minMargin] (иначе непонятно, какой альбом выбрать).
 */
object SimilarityAnalyzer {
    /** Порог по умолчанию и допустимый диапазон (пользователь меняет порог в настройках приложения). */
    const val DEFAULT_THRESHOLD = 0.72f
    const val MIN_THRESHOLD = 0.50f
    const val MAX_THRESHOLD = 0.95f
    const val MIN_MARGIN = 0.08f

    /** Приводит порог к диапазону [MIN_THRESHOLD]..[MAX_THRESHOLD] с шагом 0.01; NaN → значение по умолчанию. */
    fun clampThreshold(value: Float): Float {
        if (value.isNaN()) return DEFAULT_THRESHOLD
        val clamped = value.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)
        return (clamped * 100f).roundToInt() / 100f
    }

    private data class TargetKey(val albumName: String, val objectName: String?)

    /** Оценка близости к одной цели (альбом + объект). */
    data class TargetScore(
        val albumName: String,
        val objectName: String?,
        val score: Float,
        val referenceCount: Int,
        val bestMediaId: Long
    )

    fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            val x = a[i].toDouble()
            val y = b[i].toDouble()
            dot += x * y
            na += x * x
            nb += y * y
        }
        if (na == 0.0 || nb == 0.0) return 0f
        return (dot / (sqrt(na) * sqrt(nb))).toFloat()
    }

    fun l2Normalize(vector: FloatArray): FloatArray {
        var sum = 0.0
        for (v in vector) sum += v.toDouble() * v.toDouble()
        if (sum <= 0.0) return FloatArray(vector.size)
        val inv = (1.0 / sqrt(sum)).toFloat()
        return FloatArray(vector.size) { vector[it] * inv }
    }

    /** Все цели, отсортированные по убыванию близости (лучшее фото-образец в каждой цели). */
    fun rankedTargets(
        vector: FloatArray,
        references: List<ReferenceEmbedding>,
        excludeMediaId: Long? = null
    ): List<TargetScore> {
        if (vector.isEmpty() || references.isEmpty()) return emptyList()
        val perTarget = LinkedHashMap<TargetKey, MutableList<Pair<Float, Long>>>()
        for (ref in references) {
            if (excludeMediaId != null && ref.mediaId == excludeMediaId) continue
            if (ref.vector.size != vector.size) continue
            val sim = cosine(vector, ref.vector)
            val key = TargetKey(ref.albumName, ref.objectName)
            perTarget.getOrPut(key) { ArrayList() }.add(sim to ref.mediaId)
        }
        if (perTarget.isEmpty()) return emptyList()
        return perTarget.map { (key, sims) ->
            val best = sims.maxByOrNull { it.first } ?: (0f to -1L)
            TargetScore(
                albumName = key.albumName,
                objectName = key.objectName,
                score = best.first.coerceIn(-1f, 1f),
                referenceCount = sims.size,
                bestMediaId = best.second
            )
        }.sortedByDescending { it.score }
    }

    fun bestMatch(
        vector: FloatArray,
        references: List<ReferenceEmbedding>,
        excludeMediaId: Long? = null,
        minSimilarity: Float = DEFAULT_THRESHOLD,
        minMargin: Float = MIN_MARGIN
    ): SimilarSuggestion? {
        val scored = rankedTargets(vector, references, excludeMediaId)
        if (scored.isEmpty()) return null
        val best = scored.first()
        if (best.score < minSimilarity) return null
        val second = scored.getOrNull(1)
        if (second != null && best.score - second.score < minMargin) return null
        return SimilarSuggestion(
            albumName = best.albumName,
            objectName = best.objectName,
            similarity = best.score.coerceIn(0f, 1f),
            referenceCount = best.referenceCount,
            bestMediaId = best.bestMediaId
        )
    }
}
