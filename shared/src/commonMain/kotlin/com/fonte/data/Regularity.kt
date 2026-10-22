package com.fonte.data

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber

/**
 * La régularité : les adaptations demandent des mois d'entraînement suivi, et une
 * habitude met en moyenne 66 jours à s'installer (Lally et al. 2010). On compte donc
 * les semaines tenues d'affilée, et on rappelle les jours choisis.
 */
object Regularity {
    /** Une semaine est tenue à partir de 2 séances : la fréquence minimale efficace. */
    const val WEEKLY_TARGET = 2

    /**
     * Les semaines tenues d'affilée jusqu'à aujourd'hui. La semaine en cours compte si
     * elle est déjà tenue ; sinon elle ne casse pas la série, qui se lit jusqu'à la
     * semaine dernière : il reste des jours pour la tenir.
     */
    fun weeksKept(trainingDays: List<LocalDate>, today: LocalDate, target: Int = WEEKLY_TARGET): Int {
        val perWeek = trainingDays.filter { it <= today }.distinct().groupingBy { it.mondayOfWeek() }.eachCount()
        var week = today.mondayOfWeek()
        var streak = if ((perWeek[week] ?: 0) >= target) 1 else 0
        week = week.minusWeeks(1)
        while ((perWeek[week] ?: 0) >= target) {
            streak++
            week = week.minusWeeks(1)
        }
        return streak
    }
}

/** Le rappel de séance : des jours de la semaine (1 = lundi … 7 = dimanche) et une heure. */
object Reminder {
    const val DEFAULT_HOUR = 18

    /** « 1,3,5 » → {1, 3, 5} ; tout ce qui n'est pas un jour valable est ignoré. */
    fun parseDays(text: String?): Set<Int> =
        text.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()

    fun formatDays(days: Set<Int>): String? = days.sorted().joinToString(",").ifEmpty { null }

    /** Le prochain rappel strictement après [now], ou null sans jour choisi. */
    fun next(now: LocalDateTime, days: Set<Int>, hour: Int): LocalDateTime? {
        if (days.isEmpty()) return null
        for (offset in 0..7) {
            val date = now.date.plusDays(offset.toLong())
            if (date.dayOfWeek.isoDayNumber !in days) continue
            val at = LocalDateTime(date, LocalTime(hour.coerceIn(0, 23), 0))
            if (at > now) return at
        }
        return null
    }

    /** Le jour de la semaine en initiale, pour les puces du profil. */
    fun dayOf(number: Int): DayOfWeek = DayOfWeek(number)
}
