package com.fonte.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StrengthMathTest {

    @Test
    fun `epley estimates the one rep max from a multi rep set`() {
        assertEquals(93.3, epley(80.0, 5), 0.0)
        assertEquals(133.3, epley(100.0, 10), 0.0)
    }

    @Test
    fun `epley keeps a single rep at its lifted weight`() {
        assertEquals(110.0, epley(110.0, 1), 0.0)
        assertEquals(110.0, epley(110.0, 0), 0.0)
    }

    @Test
    fun `epley rounds to one decimal`() {
        // 70 × (1 + 3/30) = 77.0 exactly ; 70 × (1 + 7/30) = 86.333…
        assertEquals(77.0, epley(70.0, 3), 0.0)
        assertEquals(86.3, epley(70.0, 7), 0.0)
    }

    @Test
    fun `plateRound snaps to the nearest 2 point 5 kg`() {
        assertEquals(77.5, plateRound(78.6), 0.0)
        assertEquals(80.0, plateRound(79.0), 0.0)
        assertEquals(80.0, plateRound(80.0), 0.0)
        assertEquals(0.0, plateRound(0.0), 0.0)
    }

    @Test
    fun `plateRound rounds halves up`() {
        assertEquals(82.5, plateRound(81.25), 0.0)
    }

    @Test
    fun `vamevalSpeed starts at 8 km per h and climbs half a km per stage`() {
        assertEquals(VAMEVAL_FIRST_SPEED, vamevalSpeed(1.0), 0.0)
        assertEquals(8.5, vamevalSpeed(2.0), 0.0)
        assertEquals(14.0, vamevalSpeed(13.0), 0.0)
        assertEquals(13.75, vamevalSpeed(12.5), 0.0)
    }
}
