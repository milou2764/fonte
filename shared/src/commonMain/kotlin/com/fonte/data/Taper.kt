package com.fonte.data

import kotlinx.datetime.LocalDate

/** Une tentative de record prévue à une date : c'est elle qui déclenche l'affûtage. */
data class PlannedAttempt(
    val id: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val reps: Int,
    val weight: Double,
    val day: LocalDate
) {
    val label: String get() = PrAttempt.setLabel(weight, reps)
}

/**
 * L'affûtage avant une tentative de record : les jours qui la précèdent, on garde
 * les charges et on coupe le volume d'environ moitié. La fatigue s'efface plus vite
 * que la forme, et la performance culmine le jour J. Bosquet et al. (2007) : c'est
 * la baisse du volume (41 à 60 %), pas de l'intensité ni de la fréquence, qui fait
 * le gain ; une à deux semaines suffisent, une semaine pour la force (Travis 2020).
 */
object Taper {
    /** Jours d'affûtage avant la tentative, le jour J compris. */
    const val DAYS = 7

    /** Jours restants jusqu'à la tentative : 0 le jour J, négatif une fois passée. */
    fun daysLeft(today: LocalDate, attempt: LocalDate): Long = daysBetween(today, attempt)

    /** Vrai si [daysLeft] tombe dans la fenêtre d'affûtage. */
    fun applies(daysLeft: Long): Boolean = daysLeft in 0..DAYS

    /** La tentative qui gouverne l'affûtage : la plus proche encore à venir dans la fenêtre. */
    fun governing(today: LocalDate, planned: List<PlannedAttempt>): PlannedAttempt? =
        planned.filter { applies(daysLeft(today, it.day)) }.minByOrNull { it.day }

    /**
     * Séries d'une ligne en affûtage : la moitié arrondie au-dessus pour un mouvement
     * chargé (5 → 3, 4 → 2), la moitié arrondie en dessous pour un complément ou un
     * remède (3 → 1) : c'est eux qu'on sacrifie d'abord. Jamais moins d'une.
     */
    fun sets(sets: Int, loaded: Boolean): Int =
        maxOf(1, if (loaded) (sets + 1) / 2 else sets / 2)
}
