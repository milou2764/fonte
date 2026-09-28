package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaperTest {
    private val today = LocalDate(2026, 10, 1)

    private fun planned(id: Long, day: LocalDate) = PlannedAttempt(id, id, "Exo $id", 20, 0.0, day)

    @Test
    fun `the taper covers the seven days before the attempt, the day itself included`() {
        assertTrue(Taper.applies(0))
        assertTrue(Taper.applies(7))
        assertFalse(Taper.applies(8))
        assertFalse(Taper.applies(-1))
        assertEquals(3, Taper.daysLeft(today, LocalDate(2026, 10, 4)))
    }

    @Test
    fun `the nearest attempt inside the window governs, a far one does nothing`() {
        val far = planned(1, today.plusDays(12))
        val near = planned(2, today.plusDays(5))
        val nearer = planned(3, today.plusDays(2))
        assertNull(Taper.governing(today, listOf(far)))
        assertEquals(3, Taper.governing(today, listOf(far, near, nearer))?.id)
    }

    @Test
    fun `loaded lines keep half their sets rounded up, accessories half rounded down`() {
        assertEquals(3, Taper.sets(5, loaded = true))
        assertEquals(2, Taper.sets(4, loaded = true))
        assertEquals(1, Taper.sets(3, loaded = false))
        assertEquals(1, Taper.sets(1, loaded = false))
    }

    @Test
    fun `a tapered line keeps its load and loses its max set`() {
        val main = item(sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0))
            .copy(amrap = true).inPhase(Phase.AFFUTAGE)
        assertEquals(3, main.effectiveSets)
        assertEquals(3, main.effectiveReps)
        assertEquals(85.0, main.effectivePercent)
        assertFalse(main.effectiveAmrap)

        val accessory = item(sets = 3, reps = 8).inPhase(Phase.AFFUTAGE)
        assertEquals(1, accessory.effectiveSets)

        val fixed = item(sets = 4, reps = 5, weight = 60.0).inPhase(Phase.AFFUTAGE)
        assertEquals(2, fixed.effectiveSets)
        assertEquals(60.0, fixed.effectiveWeight)
    }

    @Test
    fun `remedies are tapered too, as accessories`() {
        val remedy = item(sets = 4, reps = 5, weight = 0.0).copy(remedy = "blocage|1").inPhase(Phase.AFFUTAGE)
        assertEquals(2, remedy.effectiveSets)
        val untapered = remedy.inPhase(Phase.VOLUME)
        assertEquals(4, untapered.effectiveSets)
    }
}
