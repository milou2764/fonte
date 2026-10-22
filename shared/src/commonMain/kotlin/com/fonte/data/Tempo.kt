package com.fonte.data

import com.fonte.i18n.S

/**
 * Le tempo et l'attention prescrits sur une ligne. Sur un mouvement visé, penser au
 * geste (focus externe) aide la performance : une consigne d'action par mouvement,
 * descente contrôlée et montée explosive. Sur un complément, penser au muscle qui
 * travaille (focus interne) aide un peu la prise de muscle (Schoenfeld et al. 2018),
 * avec une descente lente. Les tenues chronométrées n'ont pas de tempo.
 */
object Tempo {
    /** La consigne d'action, par mouvement visé du catalogue. */
    private val CUES: Map<String, String> = mapOf(
        Catalogue.SQUAT to "cue_squat",
        Catalogue.PAUSED_SQUAT to "cue_squat",
        Catalogue.BENCH_PRESS to "cue_bench",
        Catalogue.PAUSED_BENCH_PRESS to "cue_bench",
        Catalogue.DEADLIFT to "cue_deadlift",
        Catalogue.PAUSED_DEADLIFT to "cue_deadlift",
        Catalogue.PULL_UPS to "cue_pull_up",
        Catalogue.OVERHEAD_PRESS to "cue_overhead",
        Catalogue.BARBELL_ROW to "cue_row",
        Catalogue.PUSH_UPS to "cue_push_up"
    )

    /** La ligne à afficher sous la prescription, ou null pour une tenue chronométrée. */
    fun cue(item: ProgramItem): String? {
        if (item.timed) return null
        return if (item.loadKind == LoadKind.POURCENT || item.amrap) {
            val cue = item.exerciseKey?.let { CUES[it] }?.let { S.t(it) } ?: S.t("cue_generique")
            S.f("tempo_principal", cue)
        } else S.t("tempo_complement")
    }
}
