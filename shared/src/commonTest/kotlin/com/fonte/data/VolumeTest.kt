package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VolumeTest {
    @Test
    fun `weekly hard sets fall in four zones around 10 to 20`() {
        assertEquals(VolumeZone.TRES_BAS, VolumeLandmarks.zone(4))
        assertEquals(VolumeZone.BAS, VolumeLandmarks.zone(9))
        assertEquals(VolumeZone.UTILE, VolumeLandmarks.zone(10))
        assertEquals(VolumeZone.UTILE, VolumeLandmarks.zone(20))
        assertEquals(VolumeZone.HAUT, VolumeLandmarks.zone(21))
    }

    @Test
    fun `a set counts as hard unless logged with four or more in reserve`() {
        assertTrue(VolumeLandmarks.isHard(set(1, 1, 8, 60.0)))
        assertTrue(VolumeLandmarks.isHard(set(1, 1, 8, 60.0).copy(rir = 3)))
        assertFalse(VolumeLandmarks.isHard(set(1, 1, 8, 60.0).copy(rir = 4)))
    }

    @Test
    fun `the session reason places the day's most loaded muscle in the week`() {
        val squat = item(exerciseId = 1, sets = 5, reps = 5)
        val curl = item(exerciseId = 2, sets = 3, reps = 10)
        val day = ProgramDay(1, 1, 1, null, listOf(squat, curl))
        val reasons = SessionReasons.build(
            day = day, program = Program(1, "P", true, 0, listOf(day)), cycle = 0, phase = Phase.FORCE,
            taper = null, taperDaysLeft = null, goalIds = emptySet(), hasWarmup = false, nameOf = { "" },
            weekSets = mapOf(Muscle.QUADRICEPS to 8),
            muscleOf = { if (it == 1L) Muscle.QUADRICEPS else Muscle.BICEPS }
        )
        val text = reasons.first { it.principleId == "volume" }.text
        // 8 dans la semaine + 5 aujourd'hui = 13 : dans la zone utile.
        assertTrue("13" in text && Muscle.QUADRICEPS.label in text, text)
        assertTrue(VolumeZone.UTILE.label in text, text)
    }
}
