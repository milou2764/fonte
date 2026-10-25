package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    @Test
    fun `one variant per lift and per day`() {
        val bench = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0).copy(exerciseKey = Catalogue.BENCH_PRESS)
        val paused = lift(36, Catalogue.PAUSED_BENCH_PRESS)
        val closeGrip = lift(37, Catalogue.CLOSE_GRIP_BENCH_PRESS)
        val pushdown = lift(24, Catalogue.TRICEPS_PUSHDOWN)
        val day = ProgramDay(1, 1, 1, null, listOf(bench, paused, closeGrip, pushdown))
        // Le couché, sa première variante, le triceps : la prise serrée saute.
        assertEquals(listOf(1L, 36L, 24L), Variation.oneVariantPerLift(day, emptySet()).items.map { it.exerciseId })
        // Un objectif reste, et c'est lui la variante du jour.
        assertEquals(listOf(1L, 37L, 24L), Variation.oneVariantPerLift(day, setOf(37)).items.map { it.exerciseId })
        // Un remède reste aussi.
        val remedy = day.copy(items = listOf(bench, paused, closeGrip.copy(remedy = "blocage|1")))
        assertEquals(listOf(1L, 37L), Variation.oneVariantPerLift(remedy, emptySet()).items.map { it.exerciseId })
    }
}
