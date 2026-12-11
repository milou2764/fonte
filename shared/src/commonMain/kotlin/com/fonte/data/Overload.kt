package com.fonte.data

/**
 * Le bilan de la surcharge progressive pour un mouvement de la séance : la référence
 * de force avant et après, et, si elle n'a pas bougé, ce qu'il aurait fallu. Toutes
 * les masses sont des charges système (corps compris sur un exercice au poids du
 * corps), comme la référence elle-même.
 */
data class OverloadCheck(
    val exerciseId: Long,
    val exerciseName: String,
    /** La référence avant la séance ; null si le mouvement n'en avait pas. */
    val before: Double?,
    /** La référence après la séance. */
    val after: Double?,
    /** L'estimation qu'une série devait atteindre pour relever la référence. */
    val threshold: Double?,
    /** La meilleure série de la séance pour l'estimation, et ce qu'elle vaut. */
    val best: SetEntry?,
    val bestEstimate: Double?,
    /** La charge système de la meilleure série. */
    val bestLoad: Double?,
    /** Renseigné sur un exercice au poids du corps : les masses l'incluent. */
    val bodyWeight: Double? = null
) {
    enum class Status {
        /** Première référence du mouvement, tirée de cette séance. */
        PREMIERE,
        /** La référence a monté : les charges du programme suivent. */
        RELEVEE,
        /** Une série assez lourde, mais pas assez de répétitions. */
        MANQUEE,
        /** Aucune série assez lourde pour compter (plus de 12 reps, marge comprise). */
        LEGERE
    }

    val status: Status
        get() = when {
            before == null && after != null -> Status.PREMIERE
            before != null && after != null && after > before + 0.05 -> Status.RELEVEE
            best == null -> Status.LEGERE
            else -> Status.MANQUEE
        }

    /**
     * Répétitions à l'échec qu'il fallait, à la charge de la meilleure série, pour
     * atteindre le seuil ; null quand même 12 n'y suffisaient pas.
     */
    val repsNeeded: Int?
        get() = if (bestLoad == null || threshold == null) null else Overload.repsToReach(bestLoad, threshold)
}

object Overload {
    /** Le plus petit nombre de répétitions à l'échec dont l'estimation d'Epley atteint [target]. */
    fun repsToReach(load: Double, target: Double): Int? =
        (1..EPLEY_MAX_REPS).firstOrNull { epley(load, it) >= target }

    /**
     * La meilleure série d'un mouvement pour l'estimation : celle qu'Epley place le
     * plus haut, parmi celles qui comptent (12 répétitions au plus, marge comprise).
     */
    fun bestSet(sets: List<SetEntry>, systemLoad: (SetEntry) -> Double): SetEntry? =
        sets.filter { it.repsToFailure <= EPLEY_MAX_REPS && systemLoad(it) > 0 }
            .maxByOrNull { epley(systemLoad(it), it.repsToFailure) }

    /**
     * Le seuil à dépasser : 2,5 % au-dessus de la dernière estimation retenue, et
     * au-dessus du 1RM enregistré s'il la dépasse, puisqu'il l'emporte alors.
     */
    fun threshold(estimate: Double?, recorded: Double?): Double? = when {
        estimate == null && recorded == null -> null
        else -> maxOf((estimate ?: 0.0) * Coach.REFERENCE_RAISE_THRESHOLD, recorded ?: 0.0)
    }
}
