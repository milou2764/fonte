package com.fonte.data

import kotlinx.datetime.LocalDate

/** Après une courte pause : le jour lourd proposé à la place du jour suivant dans l'ordre. */
data class RestedPick(
    /** Jours entre la dernière séance et aujourd'hui. */
    val gapDays: Int,
    /** Le jour lourd proposé. */
    val day: ProgramDay,
    /** Le jour qui serait venu dans l'ordre du programme. */
    val normal: ProgramDay
)

/**
 * La fraîcheur après une courte pause. Quelques jours sans séance dissipent la
 * fatigue sans entamer la force : Pritchard et al. (2018) trouvent une force
 * maximale égale ou meilleure après 3,5 à 5,5 jours d'arrêt, et elle se maintient
 * deux à trois semaines (Bosquet et al. 2013). C'est le bon moment pour une séance
 * lourde plutôt que pour le jour léger qui viendrait dans l'ordre. Au-delà de
 * [Reversibility.MIN_GAP_DAYS], c'est une reprise, plus légère.
 */
object Freshness {
    /** À partir de 3 jours sans séance, la fatigue est dissipée. */
    const val MIN_GAP_DAYS = 3

    /** Les jours depuis la dernière séance s'ils tombent dans la fenêtre « reposé », sinon null. */
    fun restedGap(pastDays: List<LocalDate>, today: LocalDate): Int? {
        val last = pastDays.filter { it < today }.maxOrNull() ?: return null
        val gap = daysBetween(last, today).toInt()
        return gap.takeIf { it >= MIN_GAP_DAYS && it < Reversibility.MIN_GAP_DAYS }
    }

    /** L'intensité d'un jour : le plus haut pourcentage du 1RM qu'il prescrit, 0 sans pourcentage. */
    fun intensity(day: ProgramDay): Double = day.items.maxOfOrNull { it.percentOneRm ?: 0.0 } ?: 0.0

    /**
     * Le prochain jour lourd du programme en partant de [normal] dans l'ordre des jours :
     * un jour dont l'intensité est la plus haute du programme. [normal] lui-même s'il
     * l'est déjà ; null si le programme ne prescrit aucun pourcentage.
     */
    fun heavyDay(days: List<ProgramDay>, normal: ProgramDay): ProgramDay? {
        val top = days.maxOfOrNull(::intensity) ?: return null
        if (top <= 0) return null
        val ordered = days.sortedBy { it.position }
        val start = ordered.indexOfFirst { it.id == normal.id }.coerceAtLeast(0)
        return (ordered.indices).map { ordered[(start + it) % ordered.size] }.first { intensity(it) >= top }
    }

    /** Le choix du jour après une courte pause, ou null quand l'ordre normal convient. */
    fun pick(pastDays: List<LocalDate>, today: LocalDate, days: List<ProgramDay>, normal: ProgramDay): RestedPick? {
        val gap = restedGap(pastDays, today) ?: return null
        val heavy = heavyDay(days, normal) ?: return null
        return RestedPick(gap, heavy, normal)
    }
}
