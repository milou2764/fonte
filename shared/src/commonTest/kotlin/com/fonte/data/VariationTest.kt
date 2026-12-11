package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VariationTest {
    private val row = item(exerciseId = 2, sets = 3, reps = 8).copy(exerciseName = "Rowing barre")
    private val main = item(exerciseId = 1, sets = 5, reps = 4, percent = 85.0)
    private val day = ProgramDay(1, 1, 1, null, listOf(main, row))
    private val alts = listOf(Exercise(10, "Rowing haltère"), Exercise(11, "Tirage horizontal"))

    private fun rotate(cycle: Int, goals: Set<Long> = emptySet()) =
        Variation.rotate(day, cycle, goals, { _, _ -> alts }, { null })

    @Test
    fun `variants change every two cycles and the original comes back`() {
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 0), (0..6).map { Variation.variantIndex(it, 2) })
        assertEquals(0, Variation.variantIndex(5, 0))
    }

    @Test
    fun `an accessory rotates, the main lift never does`() {
        val rotated = rotate(cycle = 2)
        assertEquals(1, rotated.items[0].exerciseId)
        assertEquals(10, rotated.items[1].exerciseId)
        assertEquals("Rowing barre", rotated.items[1].rotatedFrom)
        assertNull(rotate(cycle = 0).items[1].rotatedFrom)
    }

    @Test
    fun `a goal or a remedy stays as it is`() {
        assertEquals(2, rotate(cycle = 2, goals = setOf(2)).items[1].exerciseId)
        val remedyDay = day.copy(items = listOf(row.copy(remedy = "blocage|1")))
        assertEquals(2, Variation.rotate(remedyDay, 2, emptySet(), { _, _ -> alts }, { null }).items[0].exerciseId)
    }

    @Test
    fun `a variant stays in the same movement family`() {
        assertEquals(listOf(Catalogue.DUMBBELL_ROW, Catalogue.SEATED_ROW), Variation.siblings(Catalogue.BARBELL_ROW))
        assertEquals(emptyList(), Variation.siblings(Catalogue.SHRUG))
        assertEquals(emptyList(), Variation.siblings(null))
    }

    private fun lift(id: Long, key: String) = item(exerciseId = id, sets = 3, reps = 8).copy(exerciseKey = key)

    // Le jour Push · lourd de l'usager : couché en %, couché avec pause, prise serrée, triceps poulie.
    private val bench = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0).copy(exerciseKey = Catalogue.BENCH_PRESS)
    private val paused = lift(36, Catalogue.PAUSED_BENCH_PRESS)
    private val closeGrip = lift(37, Catalogue.CLOSE_GRIP_BENCH_PRESS)
    private val skull = lift(38, Catalogue.SKULL_CRUSHER)
    private val pushdown = lift(24, Catalogue.TRICEPS_PUSHDOWN)
    private val raise = lift(26, Catalogue.LATERAL_RAISE)
    private val muscles = mapOf(
        1L to Muscle.PECTORAUX, 36L to Muscle.PECTORAUX, 37L to Muscle.TRICEPS, 38L to Muscle.TRICEPS,
        24L to Muscle.TRICEPS, 26L to Muscle.EPAULES, 3L to Muscle.EPAULES
    )
    private val press = Exercise(3, "Développé militaire", muscle = Muscle.EPAULES, key = Catalogue.OVERHEAD_PRESS)

    private fun balance(
        vararg items: ProgramItem, goals: Set<Long> = emptySet(), pick: Exercise? = press,
        split: Prilepin.Split = Prilepin.Split.PUSH
    ) = Variation.balance(
        ProgramDay(1, 1, 1, null, items.toList()), goals, muscles::get, { split },
        { muscle, taken -> pick?.takeIf { it.muscle == muscle && it.id !in taken } }, { null }
    ).items

    private fun List<ProgramItem>.ids() = map { it.exerciseId }
    private fun List<ProgramItem>.bonus() = filter { it.bonus }.map { it.exerciseId }

    @Test
    fun `a missing muscle takes the place of the second variant, the first becomes a bonus`() {
        // Pas d'épaules : la prise serrée (seconde variante du couché) cède sa place au militaire,
        // et le couché avec pause, dont les pectoraux sont déjà travaillés, passe en bonus à la fin.
        val items = balance(bench, paused, closeGrip, pushdown)
        assertEquals(listOf(1L, 3L, 24L, 36L), items.ids())
        assertEquals(listOf(36L), items.bonus())
        assertEquals(closeGrip.exerciseName, items[1].fillsFor)
        assertEquals(Muscle.EPAULES, items[1].fillsMuscle)
        assertEquals(3, items[1].sets)                                   // la prescription reste
    }

    @Test
    fun `with every muscle covered, both variants stay as bonuses`() {
        val items = balance(bench, paused, closeGrip, pushdown, raise)
        assertEquals(listOf(1L, 24L, 26L, 36L, 37L), items.ids())
        assertEquals(listOf(36L, 37L), items.bonus())
        // Les bonus ne comptent ni dans les séries à faire ni dans la durée.
        val day = ProgramDay(1, 1, 1, null, items)
        assertEquals(5 + 3 + 3, day.setCount)
        assertTrue(day.estimatedMinutes < ProgramDay(1, 1, 1, null, items.map { it.copy(bonus = false) }).estimatedMinutes)
    }

    @Test
    fun `without a second variant, the last duplicate gives way`() {
        // Barre au front et triceps poulie : deux fois les triceps, la seconde laisse la place aux épaules.
        assertEquals(listOf(1L, 38L, 3L, 36L), balance(bench, paused, skull, pushdown).ids())
        // Un objectif ne cède jamais sa place : c'est l'autre doublon des triceps qui part, pas le couché avec pause.
        assertEquals(listOf(1L, 3L, 24L, 36L), balance(bench, paused, skull, pushdown, goals = setOf(24L)).ids())
        // Rien à proposer pour le muscle : seul le bonus bouge.
        assertEquals(listOf(1L, 38L, 24L, 36L), balance(bench, paused, skull, pushdown, pick = null).ids())
    }

    @Test
    fun `a variant that alone works its muscle is not a bonus`() {
        // Le jour legs : le roumain est le seul travail des ischios (le soulevé de terre compte pour le dos).
        val deadlift = item(exerciseId = 13, sets = 5, reps = 2, percent = 85.0).copy(exerciseKey = Catalogue.DEADLIFT)
        val squat = lift(14, Catalogue.SQUAT)
        val rdl = lift(35, Catalogue.ROMANIAN_DEADLIFT)
        val legExt = lift(17, Catalogue.LEG_EXTENSION)
        val legs = mapOf(13L to Muscle.DOS, 14L to Muscle.QUADRICEPS, 35L to Muscle.ISCHIOS, 17L to Muscle.QUADRICEPS)
        val items = Variation.balance(
            ProgramDay(1, 1, 1, null, listOf(deadlift, squat, rdl, legExt)), emptySet(), legs::get,
            { Prilepin.Split.LEGS }, { _, _ -> null }, { null }
        ).items
        assertEquals(listOf(13L, 14L, 35L, 17L), items.ids())
        assertTrue(items.none { it.bonus })
    }
}
