package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoalCurveTest {
    private fun goal(reps: Int?, weight: Double?) =
        ExerciseGoal(1, "Exo", reps, weight, 0, achievedBy = null, bestSet = null)

    private fun s(id: Long, day: String, reps: Int, weight: Double) =
        set(id, 1, reps, weight).copy(performedAt = kotlinx.datetime.LocalDate.parse(day).toEpochDay() * 86_400_000 + 43_200_000)

    @Test
    fun `a reps goal follows the best reps per session at the target load or more`() {
        val sets = listOf(
            s(1, "2026-10-01", 12, 0.0), s(2, "2026-10-01", 14, 0.0),
            s(3, "2026-10-05", 15, 0.0), s(4, "2026-10-05", 20, -10.0) // assistée : ne compte pas
        )
        val curve = GoalCurves.build(goal(20, 0.0), sets) { it.weight }!!
        assertEquals(GoalMetric.REPS, curve.metric)
        assertEquals(listOf(14.0, 15.0), curve.points.map { it.value })
        assertEquals(20.0, curve.target)
    }

    @Test
    fun `a load goal follows the estimated 1RM against the goal's own 1RM`() {
        val sets = listOf(s(1, "2026-10-01", 5, 80.0), s(2, "2026-10-08", 5, 85.0))
        val curve = GoalCurves.build(goal(5, 100.0), sets) { epley(it.weight, it.repsToFailure) }!!
        assertEquals(GoalMetric.FORCE, curve.metric)
        assertEquals(listOf(93.3, 99.2), curve.points.map { it.value })
        assertEquals(116.7, curve.target)
    }

    @Test
    fun `a single session is not a curve`() {
        assertNull(GoalCurves.build(goal(5, 100.0), listOf(s(1, "2026-10-01", 5, 80.0))) { it.weight })
    }
}
