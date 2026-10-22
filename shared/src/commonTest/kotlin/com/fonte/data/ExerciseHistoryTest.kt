package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseHistoryTest {
    private fun s(id: Long, day: String, reps: Int, weight: Double, rir: Int? = null) =
        set(id, 1, reps, weight, at = LocalDate.parse(day).toEpochDay() * 86_400_000 + 43_200_000 + id).copy(rir = rir)

    @Test
    fun `sets at the same load read as one load and its reps`() {
        val line = ExerciseHistory.line(listOf(s(1, "2026-10-17", 6, 75.0), s(2, "2026-10-17", 6, 75.0), s(3, "2026-10-17", 5, 75.0, rir = 1), s(4, "2026-10-17", 3, 80.0)))
        assertEquals("75 kg × 6, 6, 5 · 80 kg × 3", line.plain())
    }

    @Test
    fun `the last three days, most recent first`() {
        val sets = listOf("2026-10-01", "2026-10-05", "2026-10-09", "2026-10-13").mapIndexed { i, d -> s(i.toLong() + 1, d, 5, 70.0) }
        assertEquals(listOf("2026-10-13", "2026-10-09", "2026-10-05"), ExerciseHistory.summarize(sets).map { it.day })
    }
}
