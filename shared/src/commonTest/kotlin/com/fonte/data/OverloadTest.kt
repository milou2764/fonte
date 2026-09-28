package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OverloadTest {
    private fun check(before: Double?, after: Double?, best: SetEntry?, threshold: Double? = before?.let { it * 1.025 }) =
        OverloadCheck(
            exerciseId = 1, exerciseName = "Squat", before = before, after = after, threshold = threshold,
            best = best, bestEstimate = best?.let { epley(it.weight, it.repsToFailure) }, bestLoad = best?.weight
        )

    @Test
    fun `reps needed to reach a threshold at a given load`() {
        // 100 × 1,025 = 102,5 : à 80 kg, Epley l'atteint à 9 reps (104), pas à 8 (101,3).
        assertEquals(9, Overload.repsToReach(80.0, 102.5))
        assertEquals(1, Overload.repsToReach(110.0, 102.5))
        // Au-delà de 12 reps, la charge est trop légère pour compter.
        assertNull(Overload.repsToReach(50.0, 102.5))
    }

    @Test
    fun `the threshold is 2,5 percent above the estimate, or the recorded 1RM if higher`() {
        assertEquals(102.5, Overload.threshold(100.0, null)!!, 1e-9)
        assertEquals(110.0, Overload.threshold(100.0, 110.0))
        assertNull(Overload.threshold(null, null))
    }

    @Test
    fun `the best set counts its margin and ignores sets beyond 12 reps`() {
        val heavy = set(1, 1, 5, 100.0).copy(rir = 2) // Epley sur 7 : 123,3
        val light = set(2, 1, 15, 60.0)
        val plain = set(3, 1, 6, 100.0) // Epley sur 6 : 120
        assertEquals(1, Overload.bestSet(listOf(light, plain, heavy)) { it.weight }?.id)
        assertNull(Overload.bestSet(listOf(light)) { it.weight })
    }

    @Test
    fun `status says raised, missed, light or first`() {
        val best = set(1, 1, 8, 80.0)
        assertEquals(OverloadCheck.Status.RELEVEE, check(100.0, 104.0, best).status)
        assertEquals(OverloadCheck.Status.MANQUEE, check(100.0, 100.0, best).status)
        assertEquals(9, check(100.0, 100.0, best).repsNeeded)
        assertEquals(OverloadCheck.Status.LEGERE, check(100.0, 100.0, null).status)
        assertEquals(OverloadCheck.Status.PREMIERE, check(null, 101.3, best).status)
    }
}
