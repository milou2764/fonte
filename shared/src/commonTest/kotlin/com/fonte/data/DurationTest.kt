package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DurationTest {
    @Test
    fun `a set lasts reps times three seconds plus setup`() {
        assertEquals(24, Duration.setSeconds(item(sets = 5, reps = 3)))      // 9 + 15
        assertEquals(45, Duration.setSeconds(item(sets = 3, reps = 10)))     // 30 + 15
    }

    @Test
    fun `a line adds the prescribed rests between sets, default 90 s`() {
        val line = item(sets = 5, reps = 3).copy(restSeconds = 180)
        assertEquals(5 * 24 + 4 * 180, Duration.itemSeconds(line))           // 840 s
        assertEquals(3 * 45 + 2 * 90, Duration.itemSeconds(item(sets = 3, reps = 10)))
        assertEquals(0, Duration.itemSeconds(item(sets = 0, reps = 5)))
    }

    @Test
    fun `a day adds warm-up and transitions, an empty day is zero`() {
        val heavy = item(exerciseId = 1, sets = 5, reps = 3).copy(restSeconds = 180)
        val assist = item(exerciseId = 2, sets = 3, reps = 10).copy(restSeconds = 90)
        // 600 + 840 + 315 + 120 = 1875 s → 31 min
        assertEquals(31, Duration.minutes(listOf(heavy, assist)))
        assertEquals(0, Duration.minutes(emptyList()))
        val day = ProgramDay(1, 1, 1, null, listOf(heavy, assist))
        assertEquals("~31 min", day.durationLabel)
    }

    @Test
    fun `phases change the estimate with the reshaped sets`() {
        val line = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0).copy(restSeconds = 180)
        val force = Duration.minutes(listOf(line))
        val deload = Duration.minutes(listOf(line.inPhase(Phase.DECHARGE)))   // 3 séries au lieu de 5
        assertEquals(24, force)
        assertEquals(17, deload)
        assertTrue(Duration.minutes(listOf(line.inPhase(Phase.VOLUME))) > force)   // une série de plus
    }

    @Test
    fun `labels read in minutes or hours`() {
        assertEquals("—", Duration.label(0))
        assertEquals("~45 min", Duration.label(45))
        assertEquals("~1 h", Duration.label(60))
        assertEquals("~1 h 05", Duration.label(65))
    }
}
