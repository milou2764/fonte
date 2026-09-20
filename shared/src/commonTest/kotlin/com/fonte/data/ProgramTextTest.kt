package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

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
            3 jours · 8 séries par cycle · ~19 min par séance · exporté depuis Fonte

            Jour 1 · Bas du corps · lourd · ~24 min
            - Squat : 5 × 3 · 85 % du 1RM ≈ 85 kg · récup 3 min · dernière au max (RIR 1–2)

            Jour 2 · ~15 min
            - Dips : 3 × 10 · charge libre

            Jour 3 · Repos
            - (aucun exercice)
        """.trimIndent()
        assertEquals(expected, program.toText())
    }

    @Test
    fun `the header recalls goals with their outlook and the current strength`() {
        val squat = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0))
            .copy(exerciseName = "Squat", restSeconds = 180, amrap = true)
        val dips = item(exerciseId = 2, sets = 3, reps = 10).copy(exerciseName = "Dips")
        val program = Program(1, "Force", true, 0, listOf(ProgramDay(1, 1, 1, "Lourd", listOf(squat, dips))))
        val today = LocalDate(2026, 9, 13)
        val goal = ExerciseGoal(
            exerciseId = 1, exerciseName = "Squat", targetReps = null, targetWeight = 110.0, createdAt = 0,
            achievedBy = null, bestSet = null, targetDate = LocalDate(2026, 11, 20)
        )
        val reached = goal.copy(exerciseId = 2, exerciseName = "Dips", targetWeight = null, targetReps = 12, achievedBy = set(9, 2, 12, 0.0), targetDate = null)
        // Un objectif sur un exercice absent du programme n'a rien à faire dans son en-tête.
        val elsewhere = goal.copy(exerciseId = 7, exerciseName = "Curl barre", targetWeight = 50.0)
        val outlook = Coach.outlook(goal, 100.0, LevelEstimate(StrengthLevel.INTERMEDIAIRE, "test"), lower = true, today = today)!!
        val text = ProgramText.build(
            program = program, goals = listOf(goal, reached, elsewhere), outlooks = listOf(outlook),
            refs = mapOf(1L to strength(1, 100.0, measured = false)), bodyWeight = 79.1, today = today
        )
        val expectedHead = """
            Force
            1 jour · 8 séries par cycle · ~31 min par séance · exporté depuis Fonte le 13/09/2026

            OBJECTIFS
            - Squat : 110 kg, pour le 20/11/2026 — Réaliste · +10 kg de 1RM en 9 sem, il en faut ~8 (1,25 kg/sem au départ, intermédiaire)
            - Dips : 12 répétitions — atteint

            PERFORMANCES ACTUELLES
            - Poids de corps : 79,1 kg
            - Squat : 1RM estimé 100 kg (estimé d'après 100 kg × 8)
            - Dips : aucune série chargée enregistrée

            Jour 1 · Lourd · ~31 min
            - Squat : 5 × 3 · 85 % du 1RM ≈ 85 kg · récup 3 min · dernière au max (RIR 1–2)
            - Dips : 3 × 10 · charge libre
        """.trimIndent()
        assertTrue(text.startsWith(expectedHead.substringBefore("Jour 1 · Lourd")))
        assertTrue(text.contains("PROGRESSION"))
        assertTrue(text.contains("Prilepin"))
        assertTrue(text.endsWith(expectedHead.substringAfter("- Dips : aucune série chargée enregistrée\n\n")))
        assertTrue(!text.contains("Curl barre"))

        val noGoals = ProgramText.build(program, listOf(elsewhere), emptyList(), emptyMap(), null, today)
        assertTrue(noGoals.contains("- Aucun objectif sur les exercices de ce programme"))
    }

    @Test
    fun `the header counts sets and minutes on the phase that is exported`() {
        val squat = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0)).copy(exerciseName = "Squat", restSeconds = 180)
        val dips = item(exerciseId = 2, sets = 3, reps = 8).copy(exerciseName = "Dips")
        val program = Program(1, "Force", true, 0, listOf(ProgramDay(1, 1, 1, "Lourd", listOf(squat, dips))), periodized = true)
        val force = ProgramText.build(program, emptyList(), emptyList(), emptyMap(), null, LocalDate(2026, 9, 13), cycle = 4, phase = Phase.FORCE)
        val volume = ProgramText.build(program, emptyList(), emptyList(), emptyMap(), null, LocalDate(2026, 9, 13), cycle = 0, phase = Phase.VOLUME)
        assertTrue(force.contains("8 séries par cycle"))
        assertTrue(force.contains("- Squat : 5 × 3 ·"))
        assertTrue(volume.contains("8 séries par cycle"))          // 6 × 3 + 2 × 8
        assertTrue(volume.contains("- Squat : volume · 6 × 3 ·"))
        assertTrue(volume.contains("- Dips : volume · 2 × 8 ·"))
    }
}
