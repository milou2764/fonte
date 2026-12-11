package com.fonte.data

import com.fonte.i18n.Fr
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TempoTest {
    @Test
    fun `a target lift gets an action cue, an accessory a muscle cue`() {
        val squat = item(sets = 5, reps = 4, percent = 85.0).copy(exerciseKey = Catalogue.SQUAT)
        assertTrue(Fr.strings.getValue("cue_squat") in Tempo.cue(squat)!!)
        val curl = item(sets = 3, reps = 10).copy(exerciseKey = Catalogue.DUMBBELL_CURL)
        assertTrue(Tempo.cue(curl)!!.contains("muscle"))
    }

    @Test
    fun `a timed hold has no tempo`() {
        assertNull(Tempo.cue(item(sets = 3, reps = 30).copy(exerciseKey = Catalogue.DEAD_HANG)))
    }
}
