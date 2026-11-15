package com.fonte.data

import com.fonte.i18n.S

/**
 * La série qui vient, telle que la notification de séance la montre : de quoi la
 * faire sans ouvrir l'app, et l'enregistrer d'un appui quand rien n'est à choisir.
 */
data class NextSet(
    val item: ProgramItem,
    /** La charge proposée ; null quand elle reste à trouver. */
    val weight: Double?,
    /** Numéro de la série, à partir de 1. */
    val index: Int,
    val atMax: Boolean
) {
    val total: Int get() = item.effectiveSets

    /** La dernière série prévue de l'exercice : la fin de récup l'annonce par un autre signal. */
    val isLast: Boolean get() = index >= total

    /** Une série au max ou sans charge connue se saisit dans l'app : il y a un nombre à choisir. */
    val loggable: Boolean get() = weight != null && !atMax

    /** « Développé couché · 82,5 kg × 3 · série 3/5 » */
    val label: String
        get() = listOf(
            item.exerciseName,
            (weight?.let { fmtLoad(it) } ?: S.t("charge_a_trouver")) + " × " +
                (if (atMax) S.t("au_max") else item.effectiveReps.toString() + if (item.timed) " s" else ""),
            S.f("serie_n_sur", index, total)
        ).joinToString(" · ")
}

object SessionFlow {
    /**
     * La prochaine série du jour : la première ligne pas finie, dans l'ordre, sauf
     * dans un superset où l'on passe à l'autre ligne quand elle est en retard. Null
     * quand tout est fait. [weightFor] donne la charge proposée d'une ligne.
     */
    fun next(day: ProgramDay, sets: List<SetEntry>, weightFor: (ProgramItem) -> Double?): NextSet? {
        val first = day.items.firstOrNull { it.doneIn(sets) < it.effectiveSets } ?: return null
        val other = Supersets.partnerOf(first, day)
        val item = if (other != null && other.doneIn(sets) < other.effectiveSets && other.doneIn(sets) < first.doneIn(sets)) other else first
        val done = item.doneIn(sets)
        return NextSet(
            item = item,
            weight = weightFor(item),
            index = done + 1,
            atMax = item.effectiveAmrap && done >= item.effectiveSets - 1
        )
    }
}
