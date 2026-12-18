package com.evil.photoalbum.util

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueViewModeTest {

    @Test
    fun unknownOrNullFallsBackToList() {
        assertEquals(QueueViewMode.LIST, QueueViewMode.fromKey(null))
        assertEquals(QueueViewMode.LIST, QueueViewMode.fromKey("unknown"))
    }

    @Test
    fun keysRoundTrip() {
        QueueViewMode.entries.forEach { mode ->
            assertEquals(mode, QueueViewMode.fromKey(mode.key))
        }
    }

    @Test
    fun keysAndLabelsAreUnique() {
        assertEquals(QueueViewMode.entries.size, QueueViewMode.entries.map { it.key }.toSet().size)
        assertEquals(QueueViewMode.entries.size, QueueViewMode.entries.map { it.label }.toSet().size)
    }
}
