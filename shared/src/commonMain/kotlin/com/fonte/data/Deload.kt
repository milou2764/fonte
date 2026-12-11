package com.fonte.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Une décharge prévue qui saute : les séances des deux semaines d'avant, et celles prévues. */
data class SkippedDeload(val sessions: Int, val expected: Int)

/**
 * La décharge : on coupe le volume, pas la barre. La moitié des séries, les mêmes reps,
 * une charge à peine allégée (−10 %) et pas de série au max : l'effort retombe (bien
 * plus de reps en réserve) sans perdre le geste lourd. C'est ce que décrit le consensus
 * de Bell 2023 : le volume et la proximité de l'échec baissent d'abord, la charge peu.
 * À × 0,7, un 5 × 3 à 85 % devenait 4 × 3 à 60 % : un échauffement, sans intérêt.
 *
 * Elle sert à dissiper une fatigue accumulée : elle n'a lieu que si les deux semaines
 * d'avant ont suivi le programme à plein. À un rythme plus léger (2 ou 3 séances par
 * semaine pour un programme de 4 jours), cette fatigue ne s'est pas accumulée, et la
 * décharge compte comme faite.
 */
object Deload {
    const val LOAD = 0.9

    /** La fenêtre regardée avant la décharge : deux semaines. */
    const val WINDOW_DAYS = 14

    /** Les séances prévues qu'on peut manquer sur la fenêtre sans perdre la décharge. */
    const val MISSED_ALLOWED = 1

    /** La moitié des séries, arrondie au-dessus. */
    fun sets(sets: Int): Int = maxOf(1, (sets + 1) / 2)

    /**
     * La décharge saute si, dans les [WINDOW_DAYS] jours avant [anchor] (le début du
     * cycle de décharge), plus de [MISSED_ALLOWED] des séances prévues ont manqué. Un
     * cycle du programme vaut une semaine : [programDays] séances par semaine, donc
     * deux fois plus sur la fenêtre. Null quand la décharge garde son utilité.
     */
    fun skipped(trainingDays: List<LocalDate>, anchor: LocalDate, programDays: Int): SkippedDeload? {
        if (programDays <= 0) return null
        val from = anchor.minus(WINDOW_DAYS, DateTimeUnit.DAY)
        val sessions = trainingDays.distinct().count { it >= from && it < anchor }
        val expected = programDays * WINDOW_DAYS / 7
        return if (sessions < expected - MISSED_ALLOWED) SkippedDeload(sessions, expected) else null
    }
}
