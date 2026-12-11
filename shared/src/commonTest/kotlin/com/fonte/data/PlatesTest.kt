package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlatesTest {
    @Test
    fun `heaviest plates first, per side`() {
        // 72,5 kg : 26,25 par côté = 25 + 1,25.
        assertEquals(listOf(25.0, 1.25), Plates.perSide(72.5))
        // 102,5 kg : 41,25 par côté = 25 + 15 + 1,25.
        assertEquals(listOf(25.0, 15.0, 1.25), Plates.perSide(102.5))
        assertEquals(listOf(25.0, 2.5), Plates.perSide(75.0))
    }

    @Test
    fun `empty bar, and below the bar`() {
        assertEquals(emptyList(), Plates.perSide(20.0))
        assertNull(Plates.perSide(15.0))
    }

    @Test
    fun `label reads like the plates on the bar`() {
        assertEquals("25 + 1,25", Plates.label(listOf(25.0, 1.25)))
    }
}
