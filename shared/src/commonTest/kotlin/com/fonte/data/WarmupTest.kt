package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WarmupTest {
    @Test
    fun `a reps record warms up with short sets under a third of the target`() {
        val steps = Warmup.approach(bodyweight = true, targetReps = 12, targetWeight = 0.0)
        assertEquals(4, steps.size)
        assertTrue(steps[0].startsWith("3 reps"), steps[0])
        assertTrue(steps[1].startsWith("4 reps"), steps[1])   // 12 / 3 = 4, plafond de la deuxième série
        assertTrue(steps[2].startsWith("2 reps"), steps[2])
        assertTrue(steps[3].startsWith("9 reps au total, pour 12"), steps[3])
    }

    @Test
    fun `a big reps record allows the full 3 5 2 ramp`() {
        val steps = Warmup.approach(bodyweight = true, targetReps = 25, targetWeight = 0.0)
        assertTrue(steps[1].startsWith("5 reps"), steps[1])
        assertTrue(steps[3].startsWith("10 reps au total"), steps[3])
    }

    @Test
    fun `a load record ramps to 90 percent, rounded to the plates`() {
        val steps = Warmup.approach(bodyweight = false, targetReps = 3, targetWeight = 100.0)
        assertEquals(5, steps.size)
        assertTrue(steps[0].startsWith("40 kg × 5 (40 %"), steps[0])
        assertTrue(steps[3].startsWith("90 kg × 1 (90 %"), steps[3])
        // Un lest sur un exercice au poids du corps, peu de reps : c'est un record de charge.
        val weighted = Warmup.approach(bodyweight = true, targetReps = 3, targetWeight = 25.0)
        assertTrue(weighted[0].startsWith("10 kg × 5"), weighted[0])
    }

    @Test
    fun `the family drives the mobility and activation content`() {
        assertEquals(Warmup.Family.PULL, Warmup.familyOf(Catalogue.PULL_UPS, Muscle.DOS))
        assertEquals(Warmup.Family.LEGS, Warmup.familyOf(Catalogue.DEADLIFT, Muscle.DOS))
        assertEquals(Warmup.Family.PUSH, Warmup.familyOf(null, Muscle.TRICEPS))
        assertEquals(Warmup.Family.OTHER, Warmup.familyOf(null, null))
        val plan = Warmup.plan(Warmup.Family.PULL, true, 12, 0.0)
        assertEquals(5, plan.size)
        assertEquals(24, Warmup.totalMinutes(plan))
        assertTrue(plan[1].steps.any { it.contains("Suspension") })
    }
}
