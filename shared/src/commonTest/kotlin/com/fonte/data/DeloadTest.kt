package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeloadTest {
    private fun days(vararg d: String) = d.map { LocalDate.parse(it) }

    @Test
    fun `half the sets, rounded up`() {
        assertEquals(3, Deload.sets(5))
        assertEquals(2, Deload.sets(3))
        assertEquals(1, Deload.sets(1))
    }

    @Test
    fun `a light fortnight skips the deload`() {
        // Le carnet d'octobre : 3 séances sur les 14 jours avant le 25, pour 8 prévues.
        val skipped = Deload.skipped(days("2026-10-04", "2026-10-06", "2026-10-11", "2026-10-17", "2026-10-23"), LocalDate.parse("2026-10-25"), 4)
        assertEquals(SkippedDeload(sessions = 3, expected = 8), skipped)
    }

    @Test
    fun `a full fortnight keeps it`() {
        val busy = days("2026-10-12", "2026-10-13", "2026-10-15", "2026-10-17", "2026-10-19", "2026-10-21", "2026-10-22", "2026-10-24")
        assertNull(Deload.skipped(busy, LocalDate.parse("2026-10-25"), 4))
        // Pile la moitié (4 sur 8) : la décharge garde son utilité.
        assertNull(Deload.skipped(busy.take(4), LocalDate.parse("2026-10-25"), 4))
    }

    @Test
    fun `only the fortnight before the anchor counts`() {
        // Les séances du cycle de décharge lui-même, à partir de l'ancre, ne comptent pas.
        val d = days("2026-10-01", "2026-10-25", "2026-10-26", "2026-10-27", "2026-10-28")
        assertEquals(SkippedDeload(0, 8), Deload.skipped(d, LocalDate.parse("2026-10-25"), 4))
    }
}
