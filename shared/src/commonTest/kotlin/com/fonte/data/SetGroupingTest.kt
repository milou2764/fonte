package com.fonte.data

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class SetGroupingTest {

    // ---------------------------------------------------------------- SetEntry

    @Test
    fun `set label reads weight times reps, or bodyweight`() {
        assertEquals("80 kg × 5", set(1, 1, 5, 80.0).label)
        assertEquals("62,5 kg × 8", set(1, 1, 8, 62.5).label)
        assertEquals("poids du corps × 12", set(1, 1, 12, 0.0).label)
    }

    @Test
    fun `exercise last set label mirrors the set label`() {
        assertEquals("80 kg × 5", Exercise(1, "Squat", lastWeight = 80.0, lastReps = 5).lastSetLabel)
        assertEquals("poids du corps × 10", Exercise(1, "Dips", lastWeight = 0.0, lastReps = 10).lastSetLabel)
        assertNull(Exercise(1, "Squat").lastSetLabel)
    }

    // ------------------------------------------------------------- Repo.group

    @Test
    fun `group merges consecutive identical sets`() {
        val sets = listOf(
            set(1, 1, 5, 80.0),
            set(2, 1, 5, 80.0),
            set(3, 1, 5, 80.0)
        )
        val groups = Repo.group(sets)
        assertEquals(1, groups.size)
        assertEquals(3, groups[0].count)
        assertEquals(listOf(1L, 2L, 3L), groups[0].setIds)
    }

    @Test
    fun `group splits when reps, weight, rest or exercise change`() {
        val sets = listOf(
            set(1, 1, 5, 80.0),
            set(2, 1, 4, 80.0),          // reps change
            set(3, 1, 4, 82.5),          // weight change
            set(4, 1, 4, 82.5, rest = 90), // rest change
            set(5, 2, 4, 82.5, rest = 90)  // exercise change
        )
        assertEquals(5, Repo.group(sets).size)
    }

    @Test
    fun `group does not merge identical sets separated by another exercise`() {
        val sets = listOf(
            set(1, 1, 5, 80.0),
            set(2, 2, 10, 20.0),
            set(3, 1, 5, 80.0)
        )
        val groups = Repo.group(sets)
        assertEquals(3, groups.size)
        assertEquals(listOf(1L, 2L, 1L), groups.map { it.exerciseId })
    }

    @Test
    fun `group of nothing is empty`() {
        assertEquals(emptyList<SetGroup>(), Repo.group(emptyList()))
    }

    // ---------------------------------------------------- Repo.groupByExercise

    @Test
    fun `groupByExercise gathers a superset back per exercise and per weight`() {
        val sets = listOf(
            set(1, 1, 5, 80.0),
            set(2, 2, 10, 20.0),
            set(3, 1, 5, 80.0),
            set(4, 2, 10, 20.0),
            set(5, 1, 3, 90.0)
        )
        val byExercise = Repo.groupByExercise(sets)

        assertEquals(listOf(1L, 2L), byExercise.map { it.exerciseId })

        val first = byExercise[0]
        assertEquals(3, first.setCount)
        assertEquals(listOf(80.0, 90.0), first.charges.map { it.weight })
        assertEquals(listOf(1L, 3L), first.charges[0].setIds)
        assertEquals(2 * 5 * 80.0 + 3 * 90.0, first.volumeKg, 0.0)

        val second = byExercise[1]
        assertEquals(1, second.charges.size)
        assertEquals(2, second.charges[0].count)
    }

    @Test
    fun `groupByExercise keeps the order in which exercises were first done`() {
        val sets = listOf(set(1, 3, 5, 50.0), set(2, 1, 5, 50.0), set(3, 2, 5, 50.0))
        assertEquals(listOf(3L, 1L, 2L), Repo.groupByExercise(sets).map { it.exerciseId })
    }

    // ------------------------------------------------------------- ChargeGroup

    @Test
    fun `charge load label shows kilos or bodyweight`() {
        assertEquals("80 kg", ChargeGroup(1, 80.0, listOf(set(1, 1, 5, 80.0))).loadLabel.plain())
        assertEquals("poids du corps", ChargeGroup(1, 0.0, listOf(set(1, 1, 5, 0.0))).loadLabel.plain())
    }

    @Test
    fun `charge reps label handles one set, equal sets and varying sets`() {
        val single = ChargeGroup(1, 80.0, listOf(set(1, 1, 5, 80.0)))
        assertEquals("5 reps", single.repsLabel.plain())

        val oneRep = ChargeGroup(1, 80.0, listOf(set(1, 1, 1, 80.0)))
        assertEquals("1 rep", oneRep.repsLabel.plain())

        val equal = ChargeGroup(1, 80.0, (1..6).map { set(it.toLong(), 1, 3, 80.0) })
        assertEquals("6 × 3 = 18 reps", equal.repsLabel.plain())

        val varying = ChargeGroup(1, 80.0, listOf(5, 5, 4).mapIndexed { i, r -> set(i.toLong(), 1, r, 80.0) })
        assertEquals("5+5+4 = 14 reps", varying.repsLabel.plain())
    }

    @Test
    fun `charge rest label only exists when every set rested the same`() {
        val same = ChargeGroup(1, 80.0, listOf(set(1, 1, 5, 80.0, rest = 120), set(2, 1, 5, 80.0, rest = 120)))
        assertEquals("récup 2 min", same.restLabel?.plain())

        val mixed = ChargeGroup(1, 80.0, listOf(set(1, 1, 5, 80.0, rest = 120), set(2, 1, 5, 80.0, rest = 90)))
        assertNull(mixed.restLabel)
    }

    @Test
    fun `charge totals add reps and volume`() {
        val group = ChargeGroup(1, 80.0, listOf(set(1, 1, 5, 80.0), set(2, 1, 4, 80.0)))
        assertEquals(9, group.totalReps)
        assertEquals(720.0, group.volumeKg, 0.0)
    }

    @Test
    fun `charge intensity reads the load against the reference, body included for bodyweight lifts`() {
        val squat = ChargeGroup(1, 85.0, listOf(set(1, 1, 3, 85.0)))
        assertEquals("83 % du 1RM estimé", squat.intensityLabel(strength(1, 102.0, measured = false))!!.plain())
        assertEquals("85 % du 1RM", squat.intensityLabel(strength(1, 100.0))!!.plain())
        assertNull(squat.intensityLabel(null))
        // Tractions : 25 kg de lest + 86 kg de corps = 111 sur 120 de référence système.
        val pull = ChargeGroup(2, 25.0, listOf(set(2, 2, 3, 25.0)))
        val ref = StrengthRef(2, "Tractions", 120.0, measured = false, fromSet = null, at = 0, bodyWeight = 86.0)
        assertEquals("93 % du 1RM estimé", pull.intensityLabel(ref)!!.plain())
        assertEquals("72 % du 1RM estimé", ChargeGroup(2, 0.0, listOf(set(3, 2, 8, 0.0))).intensityLabel(ref)!!.plain())
    }
}
