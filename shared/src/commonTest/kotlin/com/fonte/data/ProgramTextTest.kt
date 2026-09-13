package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ProgramTextTest {
    @Test
    fun `a program exports as readable text, one line per prescription`() {
        val squat = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0))
            .copy(exerciseName = "Squat", restSeconds = 180, amrap = true)
        val dips = item(exerciseId = 2, sets = 3, reps = 10).copy(exerciseName = "Dips")
        val program = Program(
            id = 1, name = "Force · Prilepin", active = true, createdAt = 0,
            days = listOf(
                ProgramDay(1, 1, 1, "Bas du corps · lourd", listOf(squat)),
                ProgramDay(2, 1, 2, null, listOf(dips)),
                ProgramDay(3, 1, 3, "Repos", emptyList())
            )
        )
        val expected = """
            Force · Prilepin
            3 jours · 8 séries par cycle · exporté depuis Fonte

            Jour 1 · Bas du corps · lourd
            - Squat : 5 × 3 · 85 % du 1RM ≈ 85 kg · récup 3 min · dernière au max

            Jour 2
            - Dips : 3 × 10 · poids du corps

            Jour 3 · Repos
            - (aucun exercice)
        """.trimIndent()
        assertEquals(expected, program.toText())
    }
}
