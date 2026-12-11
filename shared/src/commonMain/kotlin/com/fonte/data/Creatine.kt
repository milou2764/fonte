package com.fonte.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * La créatine : 3 à 5 g par jour, tous les jours, séance ou pas. C'est le complément
 * le mieux étayé pour la force et la masse (Kreider et al. 2017, position de l'ISSN) ;
 * son effet vient de la saturation des réserves, donc de la régularité, pas de
 * l'heure de la prise. D'où un simple suivi du jour, et un rappel le soir s'il manque.
 */
object Creatine {
    const val DEFAULT_HOUR = 20

    /**
     * Le prochain rappel : aujourd'hui à [hour] si la prise manque et que l'heure n'est
     * pas passée, sinon demain à [hour] (demain, on ne sait pas encore).
     */
    fun nextReminder(now: LocalDateTime, hour: Int, takenToday: Boolean): LocalDateTime {
        val today = LocalDateTime(now.date, LocalTime(hour, 0))
        return if (!takenToday && now < today) today
        else LocalDateTime(now.date.plus(1, DateTimeUnit.DAY), LocalTime(hour, 0))
    }

    /** Les jours de prise d'affilée jusqu'à aujourd'hui (ou hier, si aujourd'hui manque encore). */
    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in days) today else today.minus(1, DateTimeUnit.DAY)
        var n = 0
        while (day in days) {
            n++
            day = day.minus(1, DateTimeUnit.DAY)
        }
        return n
    }
}
