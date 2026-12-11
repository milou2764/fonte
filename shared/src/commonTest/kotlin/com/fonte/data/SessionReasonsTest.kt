package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionReasonsTest {
    private val squat = item(exerciseId = 1, sets = 5, reps = 4, percent = 85.0, strength = strength(1, 100.0))
        .copy(amrap = true, restSeconds = 180)
    private val row = item(exerciseId = 2, sets = 3, reps = 8)
    private val remedy = item(exerciseId = 3, sets = 3, reps = 5, weight = 0.0).copy(remedy = "blocage|9")

    private fun day(vararg items: ProgramItem, id: Long = 1) = ProgramDay(id, 1, id.toInt(), null, items.toList())

    private fun program(periodized: Boolean) = Program(
        1, "P", true, 0,
        days = listOf(day(squat, row), day(row, id = 2), day(squat, id = 3)),
        periodized = periodized
    )

    private fun build(
        d: ProgramDay, phase: Phase = Phase.FORCE, periodized: Boolean = true,
        taper: PlannedAttempt? = null, goals: Set<Long> = setOf(1), warmup: Boolean = true
    ) = SessionReasons.build(
        day = d.inPhase(phase), program = program(periodized), cycle = 2, phase = phase,
        taper = taper, taperDaysLeft = taper?.let { 3L }, goalIds = goals, hasWarmup = warmup,
        nameOf = { "Exo $it" }
    )

    @Test
    fun `a heavy day on a goal shows the principles it really applies`() {
        val ids = build(day(squat, row)).map { it.principleId }
        assertEquals(
            listOf("specificite", "surcharge", "periodisation", "frequence", "echec", "recuperation", "echauffement"),
            ids
        )
        // Chaque raison mène à une fiche qui existe.
        assertTrue(build(day(squat, row, remedy)).all { it.principle != null })
    }

    @Test
    fun `the load reason quotes the day's figures`() {
        val text = build(day(squat)).first { it.principleId == "surcharge" }.text.plain()
        assertTrue("85" in text && "100" in text, text)
    }

    @Test
    fun `taper replaces the cycle phase, deload is named as such`() {
        val taper = PlannedAttempt(1, 1, "Tractions", 20, 0.0, LocalDate(2026, 10, 4))
        val tapered = build(day(squat), phase = Phase.AFFUTAGE, taper = taper).map { it.principleId }
        assertTrue("affutage" in tapered)
        assertFalse("periodisation" in tapered)
        assertTrue("decharge" in build(day(squat), phase = Phase.DECHARGE).map { it.principleId })
    }

    @Test
    fun `a skipped deload says why`() {
        val reasons = SessionReasons.build(
            day = day(squat), program = program(true), cycle = 3, phase = Phase.FORCE,
            taper = null, taperDaysLeft = null, skippedDeload = SkippedDeload(3, 8),
            goalIds = setOf(1), hasWarmup = true, nameOf = { "Exo $it" }
        )
        val text = reasons.first { it.principleId == "decharge" }.text
        assertTrue("3 séances" in text && "8" in text && "14" in text, text)
    }

    @Test
    fun `a remedy names the failure and the target lift`() {
        val reason = build(day(squat, remedy)).first { it.principleId == "points_faibles" }
        assertTrue("Exo 9" in reason.text, reason.text)
    }

    @Test
    fun `nothing is claimed that the day does not do`() {
        val ids = build(day(row), periodized = false, goals = emptySet(), warmup = false).map { it.principleId }
        assertFalse("specificite" in ids)
        assertFalse("surcharge" in ids)
        assertFalse("periodisation" in ids)
        assertFalse("echauffement" in ids)
        assertTrue(build(day(), warmup = true).isEmpty())
    }
}
