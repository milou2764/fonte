package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

/**
 * Une reprise après une pause : combien de jours sans séance, où l'on en est, et à
 * quelle part des charges habituelles se fait la séance du jour.
 */
data class Comeback(
    /** Jours entre la dernière séance avant la pause et la première qui la suit. */
    val gapDays: Int,
    /** Séances de reprise déjà faites avant aujourd'hui (0 = la première). */
    val done: Int,
    /** Séances de reprise en tout, avant de revenir aux charges habituelles. */
    val total: Int
) {
    /** Part des charges habituelles pour la séance du jour, de [Reversibility.startFactor] à 100 %. */
    val factor: Double get() {
        val start = Reversibility.startFactor(gapDays)
        return start + (1.0 - start) * done / total
    }

    /** « 90 » : la part des charges, en pourcentage entier. */
    val percent: Int get() = (factor * 100).roundToInt()

    /** Numéro de la séance du jour dans la reprise, à partir de 1. */
    val index: Int get() = done + 1
}

/**
 * La réversibilité : ce qui n'est plus entraîné se perd. La force tient assez bien
 * deux à trois semaines, puis baisse (Mujika et Padilla 2000 ; Bosquet et al. 2013) ;
 * elle revient en revanche plus vite qu'elle ne s'est construite (Staron et al. 1991).
 * Après une pause, on reprend donc plus léger, et on remonte en quelques séances
 * plutôt que de retrouver d'un coup des charges que le corps ne porte plus.
 */
object Reversibility {
    /** En dessous de deux semaines sans séance, rien ne se perd qui vaille une reprise. */
    const val MIN_GAP_DAYS = 14

    /** Séances de reprise : 2 après 2 à 4 semaines, 3 jusqu'à 8, 4 au-delà. */
    fun sessions(gapDays: Int): Int = when {
        gapDays < MIN_GAP_DAYS -> 0
        gapDays < 28 -> 2
        gapDays < 56 -> 3
        else -> 4
    }

    /** Part des charges de la première séance de reprise : 90 %, 80 %, puis 70 %. */
    fun startFactor(gapDays: Int): Double = when {
        gapDays < 28 -> 0.9
        gapDays < 56 -> 0.8
        else -> 0.7
    }

    /**
     * La reprise en cours aujourd'hui, d'après les jours entraînés avant aujourd'hui.
     * La pause qui compte est la dernière d'au moins [MIN_GAP_DAYS] jours, y compris
     * celle qui s'achève aujourd'hui ; les jours entraînés depuis sont les séances de
     * reprise déjà faites. Sans aucun jour passé, c'est un début, pas une reprise.
     */
    fun comeback(pastDays: List<LocalDate>, today: LocalDate): Comeback? {
        val past = pastDays.filter { it < today }.distinct().sorted()
        if (past.isEmpty()) return null
        val seq = past + today
        val k = (seq.size - 1 downTo 1).firstOrNull { daysBetween(seq[it - 1], seq[it]) >= MIN_GAP_DAYS } ?: return null
        val gap = daysBetween(seq[k - 1], seq[k]).toInt()
        val done = seq.size - 1 - k
        val total = sessions(gap)
        return if (done < total) Comeback(gap, done, total) else null
    }
}
