package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemedyTest {
    private val pullUps = Exercise(1, "Tractions", muscle = Muscle.DOS, equipment = Equipment.CORPS, key = Catalogue.PULL_UPS)
    private val row = Exercise(2, "Rowing barre", muscle = Muscle.DOS, equipment = Equipment.BARRE, key = Catalogue.BARBELL_ROW)
    // Curl barre : même famille que les tractions, mais pas un de leurs compléments directs.
    private val curl = Exercise(3, "Curl barre", muscle = Muscle.BICEPS, equipment = Equipment.BARRE, key = Catalogue.BARBELL_CURL)
    private val crunch = Exercise(4, "Crunch", muscle = Muscle.ABDOS, equipment = Equipment.CORPS, key = Catalogue.CRUNCH)
    private val bench = Exercise(5, "Développé couché", muscle = Muscle.PECTORAUX, equipment = Equipment.BARRE, key = Catalogue.BENCH_PRESS)
    private val hang = Exercise(6, "Suspension", muscle = Muscle.DOS, equipment = Equipment.CORPS, key = Catalogue.DEAD_HANG)
    private val dbRow = Exercise(7, "Rowing haltère", muscle = Muscle.DOS, equipment = Equipment.HALTERES, key = Catalogue.DUMBBELL_ROW)
    private val all = listOf(pullUps, row, curl, crunch, bench, hang, dbRow).associateBy { it.id }
    private val byKey: (String) -> Long? = { key -> all.values.firstOrNull { it.key == key }?.id }

    private fun item(id: Long, dayId: Long, ex: Exercise, sets: Int = 3, reps: Int = 8, percent: Double? = null, pos: Int = id.toInt()) =
        ProgramItem(id, dayId, ex.id, ex.name, ex.key, pos, sets, reps, percent, if (percent == null) null else null)

    private fun program(): Program {
        val heavy = ProgramDay(10, 1, 1, "Pull lourd", listOf(item(1, 10, pullUps, 5, 3, 85.0), item(2, 10, row, pos = 2)))
        val light = ProgramDay(11, 1, 2, "Pull léger", listOf(item(3, 11, pullUps, 3, 8, 70.0, pos = 1), item(4, 11, crunch, pos = 2), item(5, 11, curl, pos = 3)))
        val push = ProgramDay(12, 1, 3, "Push", listOf(item(6, 12, bench, 5, 3, 85.0)))
        return Program(1, "Test", true, 0, listOf(heavy, light, push))
    }

    @Test
    fun `grip failure on pull-ups replaces the least relevant line of the light pull day`() {
        val p = Remedy.propose(program(), pullUps, FailureType.PREHENSION, 12, 0.0, all, byKey)
        assertNotNull(p)
        assertEquals(2, p.changes.size)
        // Le jour léger est le seul jour pull non lourd : les deux lignes y vont.
        assertTrue(p.changes.all { it.day.id == 11L })
        // La suspension remplace le crunch (autre muscle, pertinence 1), pas les tractions.
        val first = p.changes[0]
        assertEquals(hang.id, first.exerciseId)
        assertEquals(crunch.id, first.replaced?.exerciseId)
        // Le rowing haltère remplace ensuite le curl (même famille, pertinence 3).
        val second = p.changes[1]
        assertEquals(dbRow.id, second.exerciseId)
        assertEquals(curl.id, second.replaced?.exerciseId)
    }

    @Test
    fun `direct complements and the target itself are never replaced`() {
        val light = ProgramDay(11, 1, 2, "Pull léger", listOf(item(3, 11, pullUps, 3, 8, 70.0, pos = 1), item(2, 11, row, pos = 2)))
        val prog = Program(1, "Test", true, 0, listOf(light))
        val p = Remedy.propose(prog, pullUps, FailureType.PREHENSION, 12, 0.0, all, byKey)
        assertNotNull(p)
        // Rowing barre est un complément direct des tractions : on ajoute, on ne remplace pas.
        assertTrue(p.changes.all { it.replaced == null })
    }

    @Test
    fun `a reps record scales the sub-maximal target line, a load record scales the load`() {
        val reps = Remedy.lines(FailureType.MUSCLE_PRINCIPAL, Warmup.Family.PULL, 12, 0.0, repsRecord = true)
        assertTrue(reps[0].onTarget)
        assertEquals(7, reps[0].reps)      // 60 % de 12, arrondi
        assertNull(reps[0].weight)
        val load = Remedy.lines(FailureType.MUSCLE_PRINCIPAL, Warmup.Family.PUSH, 3, 100.0, repsRecord = false)
        assertEquals(75.0, load[0].weight)
        assertEquals(5, load[0].reps)
    }

    @Test
    fun `no remedy for a beaten record, an external cause, or pain`() {
        assertNull(Remedy.propose(program(), pullUps, FailureType.AUCUN, 12, 0.0, all, byKey))
        assertNull(Remedy.propose(program(), pullUps, FailureType.EXTERIEUR, 12, 0.0, all, byKey))
        assertNull(Remedy.propose(program(), pullUps, FailureType.DOULEUR, 12, 0.0, all, byKey))
    }

    @Test
    fun `heavy days are used only when the family has no other day`() {
        val heavyOnly = Program(1, "Test", true, 0, listOf(program().days.first()))
        val p = Remedy.propose(heavyOnly, pullUps, FailureType.BLOCAGE, 12, 0.0, all, byKey)
        // Les exercices remèdes du blocage ne sont pas au catalogue de ce test : rien à proposer.
        assertNull(p)
        val p2 = Remedy.propose(heavyOnly, pullUps, FailureType.PREHENSION, 12, 0.0, all, byKey)
        assertNotNull(p2)
        assertEquals(10L, p2.changes.first().day.id)
    }
}

class RemedyForeignTest {
    private val pullUps = Exercise(1, "Tractions", muscle = Muscle.DOS, equipment = Equipment.CORPS, key = Catalogue.PULL_UPS)
    private val squat = Exercise(2, "Squat", muscle = Muscle.QUADRICEPS, equipment = Equipment.BARRE, key = Catalogue.SQUAT)
    private val hang = Exercise(6, "Suspension", muscle = Muscle.DOS, equipment = Equipment.CORPS, key = Catalogue.DEAD_HANG)
    private val dbRow = Exercise(7, "Rowing haltère", muscle = Muscle.DOS, equipment = Equipment.HALTERES, key = Catalogue.DUMBBELL_ROW)
    private val all = listOf(pullUps, squat, hang, dbRow).associateBy { it.id }

    @Test
    fun `without a day of the family, remedies are added to the shortest non-heavy days`() {
        val heavy = ProgramDay(10, 1, 1, "Legs lourd", listOf(ProgramItem(1, 10, 2, "Squat", Catalogue.SQUAT, 1, 5, 3, 85.0, null)))
        val light = ProgramDay(11, 1, 2, "Legs léger", listOf(ProgramItem(2, 11, 2, "Squat", Catalogue.SQUAT, 1, 3, 6, 65.0, null)))
        val prog = Program(1, "Test", true, 0, listOf(heavy, light))
        val p = Remedy.propose(prog, pullUps, FailureType.PREHENSION, 12, 0.0, all) { key -> all.values.firstOrNull { it.key == key }?.id }
        assertNotNull(p)
        assertTrue(p.changes.all { it.day.id == 11L && it.replaced == null })
        assertEquals(listOf(hang.id, dbRow.id), p.changes.map { it.exerciseId })
    }
}
