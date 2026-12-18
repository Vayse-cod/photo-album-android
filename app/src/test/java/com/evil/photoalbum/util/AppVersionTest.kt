package com.evil.photoalbum.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun newerPatchIsDetected() {
        assertTrue(AppVersion.isNewer("v1.2", "1.1"))
        assertTrue(AppVersion.isNewer("1.1.1", "1.1"))
        assertTrue(AppVersion.isNewer("V2.0", "1.9.9"))
    }

    @Test
    fun numericComparisonNotLexicographic() {
        assertTrue(AppVersion.isNewer("1.10", "1.9"))
        assertFalse(AppVersion.isNewer("1.9", "1.10"))
    }

    @Test
    fun sameOrOlderIsNotNewer() {
        assertFalse(AppVersion.isNewer("v1.2", "1.2"))
        assertFalse(AppVersion.isNewer("1.2.0", "1.2"))
        assertFalse(AppVersion.isNewer("1.0", "1.2"))
    }

    @Test
    fun garbageRemoteIsIgnored() {
        assertFalse(AppVersion.isNewer(null, "1.2"))
        assertFalse(AppVersion.isNewer("", "1.2"))
        assertFalse(AppVersion.isNewer("release", "1.2"))
    }

    @Test
    fun normalizeStripsPrefix() {
        assertEquals("1.2.3", AppVersion.normalize(" v1.2.3 "))
        assertEquals("2.0", AppVersion.normalize("V2.0"))
    }
}
