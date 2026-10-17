package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FreshnessTest {
    private val today = LocalDate(2026, 10, 17)
    private fun ago(days: Int) = today.minusDays(days.toLong())

    private fun day(id: Long, position: Int, percent: Double?) =
        ProgramDay(id, 1, position, null, listOf(item(sets = 3, reps = 5, percent = percent)))

    // Pull lourd, Push lourd, Legs lourd, Push moyen : la vague du programme sur le téléphone.
    private val pullHeavy = day(1, 1, 85.0)
    private val pushHeavy = day(2, 2, 85.0)
    private val legsHeavy = day(3, 3, 85.0)
    private val pushMedium = day(4, 4, 77.5)
    private val days = listOf(pullHeavy, pushHeavy, legsHeavy, pushMedium)

    @Test
    fun `rested between 3 and 13 days, not before, not in a comeback`() {
        assertNull(Freshness.restedGap(listOf(ago(2)), today))
        assertEquals(3, Freshness.restedGap(listOf(ago(10), ago(3)), today))
        assertEquals(13, Freshness.restedGap(listOf(ago(13)), today))
        assertNull(Freshness.restedGap(listOf(ago(14)), today))
        assertNull(Freshness.restedGap(emptyList(), today))
    }

    @Test
    fun `the medium day gives way to the next heavy day in order`() {
        assertEquals(pullHeavy.id, Freshness.heavyDay(days, pushMedium)?.id)
        // Un jour déjà lourd reste celui proposé.
        assertEquals(legsHeavy.id, Freshness.heavyDay(days, legsHeavy)?.id)
    }

    @Test
    fun `the pick keeps the usual day for comparison`() {
        val pick = Freshness.pick(listOf(ago(6)), today, days, pushMedium)!!
        assertEquals(6, pick.gapDays)
        assertEquals(pullHeavy.id, pick.day.id)
        assertEquals(pushMedium.id, pick.normal.id)
        assertNull(Freshness.pick(listOf(ago(1)), today, days, pushMedium))
    }

    @Test
    fun `no percentages, no heavy day to pick`() {
        val free = listOf(day(1, 1, null), day(2, 2, null))
        assertNull(Freshness.heavyDay(free, free[0]))
    }
}
