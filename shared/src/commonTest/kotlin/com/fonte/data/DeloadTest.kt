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
        // Une séance manquée (7 sur 8) : la décharge garde son utilité.
        assertNull(Deload.skipped(busy.drop(1), LocalDate.parse("2026-10-25"), 4))
    }

    @Test
    fun `two or three sessions a week on a four-day program skip it`() {
        val anchor = LocalDate.parse("2026-10-25")
        // 3 + 3 séances : deux de moins que les 8 prévues.
        val three = days("2026-10-12", "2026-10-14", "2026-10-16", "2026-10-19", "2026-10-21", "2026-10-23")
        assertEquals(SkippedDeload(sessions = 6, expected = 8), Deload.skipped(three, anchor, 4))
        // 2 + 2 séances : la moitié, qui suffisait à garder la décharge.
        val two = days("2026-10-13", "2026-10-16", "2026-10-20", "2026-10-23")
        assertEquals(SkippedDeload(sessions = 4, expected = 8), Deload.skipped(two, anchor, 4))
    }

    @Test
    fun `a three-day program done in full keeps it`() {
        val anchor = LocalDate.parse("2026-10-25")
        val full = days("2026-10-12", "2026-10-14", "2026-10-16", "2026-10-19", "2026-10-21", "2026-10-23")
        assertNull(Deload.skipped(full, anchor, 3))
        assertNull(Deload.skipped(full.drop(1), anchor, 3))
        assertEquals(SkippedDeload(sessions = 4, expected = 6), Deload.skipped(full.drop(2), anchor, 3))
    }

    @Test
    fun `only the fortnight before the anchor counts`() {
        // Les séances du cycle de décharge lui-même, à partir de l'ancre, ne comptent pas.
        val d = days("2026-10-01", "2026-10-25", "2026-10-26", "2026-10-27", "2026-10-28")
        assertEquals(SkippedDeload(0, 8), Deload.skipped(d, LocalDate.parse("2026-10-25"), 4))
    }
}
