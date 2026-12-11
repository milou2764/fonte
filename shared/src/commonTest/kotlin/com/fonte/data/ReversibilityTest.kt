package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class ReversibilityTest {
    private val today = LocalDate(2026, 10, 1)
    private fun ago(days: Int) = today.minusDays(days.toLong())

    @Test
    fun `a first session ever is a start, not a comeback`() {
        assertNull(Reversibility.comeback(emptyList(), today))
    }

    @Test
    fun `under two weeks off, nothing to make up`() {
        assertNull(Reversibility.comeback(listOf(ago(20), ago(16), ago(13)), today))
    }

    @Test
    fun `three weeks off, two sessions starting at 90 percent`() {
        val c = Reversibility.comeback(listOf(ago(40), ago(21)), today)!!
        assertEquals(21, c.gapDays)
        assertEquals(0, c.done)
        assertEquals(2, c.total)
        assertEquals(90, c.percent)
    }

    @Test
    fun `loads climb back session after session, then the comeback ends`() {
        // Six semaines d'arrêt, puis deux séances de reprise déjà faites.
        val days = listOf(ago(60), ago(18), ago(10))
        val c = Reversibility.comeback(days, today)!!
        assertEquals(42, c.gapDays)
        assertEquals(2, c.done)
        assertEquals(3, c.total)
        assertEquals(93, c.percent)
        // Une séance de plus : la reprise est finie.
        assertNull(Reversibility.comeback(days + ago(5), today))
        // Deux semaines entre deux séances de reprise : c'est une nouvelle pause.
        assertEquals(14, Reversibility.comeback(listOf(ago(60), ago(18), ago(4)), today.minusDays(4))?.gapDays)
    }

    @Test
    fun `a long break starts at 70 percent over four sessions`() {
        val c = Reversibility.comeback(listOf(ago(100)), today)!!
        assertEquals(4, c.total)
        assertEquals(70, c.percent)
    }

    @Test
    fun `a comeback line is lighter in load and sets, without a max set`() {
        val main = item(sets = 5, reps = 4, percent = 85.0, strength = strength(1, 100.0))
            .copy(amrap = true).inPhase(Phase.REPRISE, 0.8)
        assertEquals(4, main.effectiveSets)
        assertEquals(68.0, main.effectivePercent)
        assertFalse(main.effectiveAmrap)
        val fixed = item(sets = 3, reps = 8, weight = 60.0).inPhase(Phase.REPRISE, 0.8)
        assertEquals(47.5, fixed.effectiveWeight)
        // Le poids du corps reste le poids du corps.
        assertEquals(0.0, item(weight = 0.0).inPhase(Phase.REPRISE, 0.8).effectiveWeight)
    }
}
