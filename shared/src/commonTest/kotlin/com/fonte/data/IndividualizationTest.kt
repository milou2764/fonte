package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IndividualizationTest {
    private val squat = item(exerciseId = 1, sets = 5, reps = 4, percent = 85.0).copy(exerciseName = "Squat")
    private val lunges = item(exerciseId = 2, sets = 3, reps = 8)
    private val remedy = item(exerciseId = 3, sets = 3, reps = 5).copy(remedy = "blocage|1")
    private val day = ProgramDay(1, 1, 1, null, listOf(squat, lunges, remedy))

    @Test
    fun `a reference that did not rise 2,5 percent has stalled`() {
        assertTrue(Individualization.stalled(100.0, 102.0))
        assertFalse(Individualization.stalled(100.0, 103.0))
        assertFalse(Individualization.stalled(null, 103.0))
    }

    @Test
    fun `a stalled lift gives its day's accessories one more set, not the lift nor remedies`() {
        val boosted = Individualization.boost(day, setOf(1), Phase.FORCE)
        assertEquals(5, boosted.items[0].sets)
        assertEquals(4, boosted.items[1].sets)
        assertEquals("Squat", boosted.items[1].boostedFor)
        assertEquals(3, boosted.items[2].sets)
        assertNull(Individualization.boost(day, emptySet(), Phase.FORCE).items[1].boostedFor)
    }

    @Test
    fun `no extra volume in a lightened session`() {
        assertEquals(3, Individualization.boost(day, setOf(1), Phase.DECHARGE).items[1].sets)
        assertEquals(3, Individualization.boost(day, setOf(1), Phase.AFFUTAGE).items[1].sets)
    }
}
