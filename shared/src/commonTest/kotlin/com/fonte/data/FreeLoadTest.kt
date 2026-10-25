package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FreeLoadTest {
    @Test
    fun `a free line suggests the load that leaves about two reps in reserve`() {
        // 3 × 8 avec une référence de 100 kg : 10 reps à l'échec, 100 / (1 + 10/30) = 75 kg.
        val line = item(sets = 3, reps = 8, strength = strength(1, 100.0))
        assertEquals(75.0, line.suggestedFreeLoad)
        assertTrue(line.loadLabel.startsWith("≈"), line.loadLabel)
    }

    @Test
    fun `the suggestion is lighter in deload and comeback`() {
        val line = item(sets = 3, reps = 8, strength = strength(1, 100.0))
        assertEquals(67.5, line.inPhase(Phase.DECHARGE).suggestedFreeLoad)   // 75 × 0,9
        assertEquals(60.0, line.inPhase(Phase.REPRISE, 0.8).suggestedFreeLoad)
    }

    @Test
    fun `on a bodyweight lift it is the added load, or the body alone`() {
        // Tractions : 110 kg corps compris, 80 kg de corps. 8 reps → 82,5 kg soit ≈ +2,5 kg de lest.
        val ref = strength(1, 110.0).copy(bodyWeight = 80.0)
        assertEquals(2.5, item(sets = 3, reps = 8, strength = ref).suggestedFreeLoad)
        // Plus de reps : le corps seul suffit.
        assertEquals(0.0, item(sets = 3, reps = 10, strength = ref).suggestedFreeLoad)
    }

    @Test
    fun `no suggestion without a reference, on a fixed load, or on a timed hold`() {
        assertNull(item(sets = 3, reps = 8).suggestedFreeLoad)
        assertNull(item(sets = 3, reps = 8, weight = 60.0, strength = strength(1, 100.0)).suggestedFreeLoad)
        val hang = item(sets = 3, reps = 30, strength = strength(1, 100.0)).copy(exerciseKey = Catalogue.DEAD_HANG)
        assertNull(hang.suggestedFreeLoad)
    }
}
