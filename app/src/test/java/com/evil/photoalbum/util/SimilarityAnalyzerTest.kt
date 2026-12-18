package com.evil.photoalbum.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.sqrt

class SimilarityAnalyzerTest {

    private fun ref(id: Long, album: String, obj: String?, vector: FloatArray) =
        ReferenceEmbedding(id, album, obj, vector)

    @Test
    fun cosineHandlesIdenticalOrthogonalAndOppositeVectors() {
        val a = floatArrayOf(1f, 0f, 0f)
        val b = floatArrayOf(0f, 1f, 0f)
        assertEquals(1f, SimilarityAnalyzer.cosine(a, a), 1e-6f)
        assertEquals(0f, SimilarityAnalyzer.cosine(a, b), 1e-6f)
        assertEquals(-1f, SimilarityAnalyzer.cosine(a, floatArrayOf(-2f, 0f, 0f)), 1e-6f)
        assertEquals(0f, SimilarityAnalyzer.cosine(a, FloatArray(0)), 0f)
    }

    @Test
    fun l2NormalizeProducesUnitLength() {
        val normalized = SimilarityAnalyzer.l2Normalize(floatArrayOf(3f, 4f))
        assertEquals(0.6f, normalized[0], 1e-6f)
        assertEquals(0.8f, normalized[1], 1e-6f)
        assertEquals(1f, sqrt(normalized[0] * normalized[0] + normalized[1] * normalized[1]), 1e-6f)
        assertEquals(0f, SimilarityAnalyzer.l2Normalize(floatArrayOf(0f, 0f))[0], 0f)
    }

    @Test
    fun identicalPhotoSuggestsAlbumObject() {
        val v = floatArrayOf(1f, 0f, 0f)
        val refs = listOf(ref(10L, "Личное", "Семья", v))
        val suggestion = SimilarityAnalyzer.bestMatch(v.copyOf(), refs, excludeMediaId = 5L)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals("Личное", suggestion.albumName)
        assertEquals("Семья", suggestion.objectName)
        assertEquals("Личное — Семья", suggestion.targetLabel)
        assertEquals(1f, suggestion.similarity, 1e-4f)
        assertEquals(1, suggestion.referenceCount)
        assertEquals(10L, suggestion.bestMediaId)
        assertNotNull(SimilarityAnalyzer.rankedTargets(v.copyOf(), refs).firstOrNull())
    }

    @Test
    fun albumWithoutObjectUsesAlbumNameAsTargetLabel() {
        val v = floatArrayOf(1f, 0f)
        val refs = listOf(ref(7L, "Работа", null, v))
        val suggestion = SimilarityAnalyzer.bestMatch(v, refs)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals("Работа", suggestion.targetLabel)
        assertNull(suggestion.objectName)
    }

    @Test
    fun belowThresholdReturnsNoSuggestion() {
        val refs = listOf(ref(1L, "Личное", "Семья", floatArrayOf(1f, 0f)))
        val query = floatArrayOf(0.5f, 0.8660254f) // cosine 0.5
        assertNull(SimilarityAnalyzer.bestMatch(query, refs, minSimilarity = 0.74f))
        assertNotNull(SimilarityAnalyzer.bestMatch(query, refs, minSimilarity = 0.45f))
    }

    @Test
    fun ambiguousTargetsWithinMarginReturnNoSuggestion() {
        val refs = listOf(
            ref(1L, "Личное", "Семья", floatArrayOf(1f, 0f)),
            ref(2L, "Личное", "Друзья", floatArrayOf(0.99f, 0.14106736f))
        )
        val query = floatArrayOf(1f, 0f) // sims 1.0 vs 0.99 → margin 0.01 < 0.03
        assertNull(SimilarityAnalyzer.bestMatch(query, refs, minMargin = 0.03f))
        val clear = SimilarityAnalyzer.bestMatch(query, refs, minMargin = 0.005f)
        assertNotNull(clear)
        assertEquals("Семья", clear!!.objectName)
    }

    @Test
    fun clearWinnerIsChosen() {
        val refs = listOf(
            ref(1L, "Личное", "Семья", floatArrayOf(1f, 0f)),
            ref(2L, "Работа", null, floatArrayOf(0.6f, 0.8f))
        )
        val suggestion = SimilarityAnalyzer.bestMatch(floatArrayOf(1f, 0f), refs)
        assertNotNull(suggestion)
        suggestion!!
        assertEquals("Семья", suggestion.objectName)
        assertEquals(1f, suggestion.similarity, 1e-4f)
    }

    @Test
    fun singleMatchingPhotoInLargeTargetIsEnough() {
        val refs = listOf(
            ref(1L, "Работа", null, floatArrayOf(1f, 0f, 0f)),
            ref(2L, "Работа", null, floatArrayOf(0f, 1f, 0f)),
            ref(3L, "Работа", null, floatArrayOf(0f, 0f, 1f))
        )
        val query = floatArrayOf(1f, 0f, 0f)
        // Максимальная близость к фото-образцу = 1.0, даже если остальные фото альбома не похожи.
        val suggestion = SimilarityAnalyzer.bestMatch(query, refs, minSimilarity = 0.74f)
        assertNotNull(suggestion)
        assertEquals(1f, suggestion!!.similarity, 1e-4f)
        assertEquals(3, suggestion.referenceCount)
        assertEquals(1L, suggestion.bestMediaId)
    }

    @Test
    fun rankedTargetsSortsByBestSimilarity() {
        val refs = listOf(
            ref(1L, "Личное", "Семья", floatArrayOf(0.6f, 0.8f)),
            ref(2L, "Работа", null, floatArrayOf(1f, 0f))
        )
        val ranked = SimilarityAnalyzer.rankedTargets(floatArrayOf(1f, 0f), refs)
        assertEquals(2, ranked.size)
        assertEquals("Работа", ranked[0].albumName)
        assertEquals(1f, ranked[0].score, 1e-4f)
        assertEquals(0.6f, ranked[1].score, 1e-4f)
    }

    @Test
    fun sameMediaIdIsExcludedFromReferences() {
        val v = floatArrayOf(1f, 0f)
        val refs = listOf(ref(5L, "Личное", "Семья", v))
        assertNull(SimilarityAnalyzer.bestMatch(v, refs, excludeMediaId = 5L))
    }

    @Test
    fun thresholdIsClampedToSupportedRangeAndRoundedToPercent() {
        assertEquals(SimilarityAnalyzer.DEFAULT_THRESHOLD, SimilarityAnalyzer.clampThreshold(Float.NaN), 0f)
        assertEquals(0.50f, SimilarityAnalyzer.clampThreshold(0.1f), 0f)
        assertEquals(0.95f, SimilarityAnalyzer.clampThreshold(1.5f), 0f)
        assertEquals(0.72f, SimilarityAnalyzer.clampThreshold(0.7201f), 0f)
        assertEquals(0.74f, SimilarityAnalyzer.clampThreshold(0.736f), 1e-6f)
        assertEquals(0.86f, SimilarityAnalyzer.clampThreshold(0.864f), 1e-6f)
    }

    @Test
    fun lowerUserThresholdAllowsMoreSuggestions() {
        val refs = listOf(ref(1L, "Личное", "Семья", floatArrayOf(1f, 0f)))
        val query = floatArrayOf(0.6f, 0.8f) // cosine 0.6
        assertNull(SimilarityAnalyzer.bestMatch(query, refs, minSimilarity = 0.72f))
        val suggestion = SimilarityAnalyzer.bestMatch(query, refs, minSimilarity = 0.55f)
        assertNotNull(suggestion)
        assertEquals("Семья", suggestion!!.objectName)
    }

    @Test
    fun emptyInputsReturnNull() {
        assertNull(SimilarityAnalyzer.bestMatch(FloatArray(0), emptyList()))
        val v = floatArrayOf(1f, 0f)
        assertNull(SimilarityAnalyzer.bestMatch(v, listOf(ref(1L, "A", null, floatArrayOf(1f, 0f, 0f)))))
    }
}
