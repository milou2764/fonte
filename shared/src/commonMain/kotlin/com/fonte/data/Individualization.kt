package com.fonte.data

/**
 * L'individualisation : à programme égal, les gains varient beaucoup d'une personne à
 * l'autre (Hubal et al. 2005). Plutôt que de supposer la bonne dose, on regarde la
 * réponse : un mouvement visé dont la référence n'a pas monté en deux cycles a besoin
 * de plus ; on ajoute alors une série aux compléments des jours où il est travaillé.
 * Les mouvements visés eux-mêmes gardent leur dose de Prilepin.
 */
object Individualization {
    /** Cycles sans hausse de la référence avant d'ajouter du volume. */
    const val STALL_CYCLES = 2

    /** Vrai si la référence n'a pas monté d'au moins 2,5 % entre [then] et [now]. */
    fun stalled(then: Double?, now: Double?): Boolean =
        then != null && now != null && now < then * Coach.REFERENCE_RAISE_THRESHOLD

    /**
     * Le jour avec une série de plus sur chaque complément quand un de ses mouvements
     * visés stagne. Rien en affûtage, en reprise ni en décharge : ces séances sont
     * allégées exprès.
     */
    fun boost(day: ProgramDay, stalledIds: Set<Long>, phase: Phase): ProgramDay {
        if (phase == Phase.AFFUTAGE || phase == Phase.REPRISE || phase == Phase.DECHARGE) return day
        val stalledLift = day.items.firstOrNull { it.exerciseId in stalledIds && it.loadKind == LoadKind.POURCENT } ?: return day
        return day.copy(items = day.items.map {
            if (it.loadKind == LoadKind.LIBRE && !it.isRemedy) it.copy(sets = it.sets + 1, boostedFor = stalledLift.exerciseName) else it
        })
    }
}
