package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegularityTest {
    // Jeudi 22 octobre 2026 ; la semaine commence le lundi 19.
    private val today = LocalDate(2026, 10, 22)
    private fun d(day: Int, month: Int = 10) = LocalDate(2026, month, day)

    @Test
    fun `weeks with at least two sessions in a row`() {
        val days = listOf(d(5), d(7), d(12), d(14), d(16))
        // Semaine en cours : 0 séance, elle ne casse rien ; les deux précédentes sont tenues.
        assertEquals(2, Regularity.weeksKept(days, today))
        // Une semaine à une seule séance casse la série.
        assertEquals(1, Regularity.weeksKept(listOf(d(5), d(13), d(14)), today))
        // La semaine en cours compte dès qu'elle est tenue.
        assertEquals(3, Regularity.weeksKept(days + listOf(d(19), d(21)), today))
    }

    @Test
    fun `reminder days round-trip`() {
        assertEquals(setOf(1, 3, 5), Reminder.parseDays("1,3,5"))
        assertEquals("1,3,5", Reminder.formatDays(setOf(5, 1, 3)))
        assertNull(Reminder.formatDays(emptySet()))
        assertEquals(emptySet(), Reminder.parseDays("x,9"))
    }

    @Test
    fun `next reminder is the next chosen day at the chosen hour`() {
        val thursdayMorning = LocalDateTime(2026, 10, 22, 9, 0)
        // Jeudi (4) à 18 h : le jour même.
        assertEquals(LocalDateTime(2026, 10, 22, 18, 0), Reminder.next(thursdayMorning, setOf(4), 18))
        // Jeudi passé 18 h : la semaine suivante.
        assertEquals(LocalDateTime(2026, 10, 29, 18, 0), Reminder.next(LocalDateTime(2026, 10, 22, 19, 0), setOf(4), 18))
        // Lundi et vendredi : vendredi vient d'abord.
        assertEquals(LocalDateTime(2026, 10, 23, 18, 0), Reminder.next(thursdayMorning, setOf(1, 5), 18))
        assertNull(Reminder.next(thursdayMorning, emptySet(), 18))
    }
}
