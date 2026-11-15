package com.fonte.data

import com.fonte.i18n.S

/** Une raison de la séance : le principe qui la justifie, dit avec les chiffres du jour. */
data class SessionReason(val principleId: String, val text: String) {
    val principle: Principle? get() = Principles.byId(principleId)
}

/**
 * « Pourquoi cette séance ? » : les principes d'entraînement à l'œuvre dans le jour
 * proposé, chacun illustré par ce que la séance en fait vraiment (la charge, la
 * phase, le remède…). Un principe n'apparaît que si le jour en porte la trace : une
 * phrase générique ne dirait rien de plus que sa fiche.
 */
object SessionReasons {
    fun build(
        /** Le jour proposé, déjà lu dans la phase en cours. */
        day: ProgramDay,
        program: Program,
        cycle: Int,
        phase: Phase,
        /** La tentative qui met la séance en affûtage, s'il y en a une. */
        taper: PlannedAttempt?,
        taperDaysLeft: Long?,
        /** La reprise en cours après une pause, s'il y en a une. */
        comeback: Comeback? = null,
        /** La décharge prévue à ce cycle, sautée après deux semaines légères. */
        skippedDeload: SkippedDeload? = null,
        /** Le jour lourd proposé après une courte pause, quand c'est celui du jour. */
        rested: RestedPick? = null,
        /** Séries difficiles des 7 jours passés par muscle, aujourd'hui exclu. */
        weekSets: Map<Muscle, Int> = emptyMap(),
        /** Le muscle principal d'un exercice. */
        muscleOf: (Long) -> Muscle? = { null },
        /** Les exercices visés par un objectif en cours. */
        goalIds: Set<Long>,
        hasWarmup: Boolean,
        nameOf: (Long) -> String
    ): List<SessionReason> = buildList {
        // Les bonus, faits seulement s'il reste du temps, ne comptent pas dans ce que la séance apporte.
        val items = day.required
        if (items.isEmpty()) return@buildList
        val goalItems = items.filter { it.exerciseId in goalIds && !it.isRemedy }

        // Spécificité : les mouvements visés par les objectifs sont dans la séance.
        if (goalItems.isNotEmpty()) {
            add(SessionReason("specificite", S.f("pq_specificite", goalItems.joinToString(", ") { it.exerciseName })))
        }

        // Réversibilité : la reprise après une pause prime sur tout le reste.
        if (phase == Phase.REPRISE && comeback != null) {
            add(SessionReason("reversibilite", S.f("pq_reprise", comeback.gapDays, comeback.index, comeback.total, comeback.percent)))
        }

        // Récupération : reposé après une courte pause, le jour lourd plutôt que l'ordre.
        if (rested != null) {
            add(
                SessionReason(
                    "recuperation",
                    if (rested.day.id == rested.normal.id) S.f("pq_repos_meme", rested.gapDays)
                    else S.f("pq_repos", rested.gapDays, rested.normal.title)
                )
            )
        }

        // Affûtage : il prime sur la phase du cycle.
        if (phase == Phase.AFFUTAGE && taper != null && taperDaysLeft != null) {
            add(SessionReason("affutage", S.f("pq_affutage", taper.exerciseName, taper.label, taperDaysLeft)))
        }

        // Surcharge progressive : une charge tirée de la référence, qui monte avec elle.
        items.firstOrNull { it.loadKind == LoadKind.POURCENT && it.resolvedWeight != null && it.strength != null }?.let { item ->
            val ref = item.strength!!
            add(
                SessionReason(
                    "surcharge",
                    S.f(
                        "pq_surcharge", item.exerciseName, fmtLoad(item.resolvedWeight!!),
                        fmtWeight(item.effectivePercent!!), fmtWeight(ref.weight) + (if (ref.systemBased) S.t("pq_corps_compris") else "")
                    ) + if (items.any { it.effectiveAmrap }) " " + S.t("pq_surcharge_max") else ""
                )
            )
        }

        // Périodisation et décharge : la phase du cycle module les lignes du jour.
        if (program.periodized && phase != Phase.AFFUTAGE) {
            val id = if (phase == Phase.DECHARGE) "decharge" else "periodisation"
            add(SessionReason(id, S.f("pq_phase", cycle + 1, phase.label, phase.detail)))
        }
        if (skippedDeload != null) {
            add(SessionReason("decharge", S.f("pq_decharge_sautee", skippedDeload.sessions, skippedDeload.expected, Deload.WINDOW_DAYS, S.p("seances", skippedDeload.sessions))))
        }

        // Fréquence : un mouvement visé revient plusieurs fois dans le cycle.
        val focus = goalItems.ifEmpty { items.filter { !it.isRemedy } }
        focus.map { item -> item to program.days.count { d -> d.items.any { it.exerciseId == item.exerciseId } } }
            .filter { it.second >= 2 }
            .maxByOrNull { it.second }
            ?.let { (item, n) -> add(SessionReason("frequence", S.f("pq_frequence", item.exerciseName, n, program.days.size))) }

        // Volume utile : le muscle le plus chargé du jour, situé dans la semaine.
        items.groupBy { muscleOf(it.exerciseId) }
            .filterKeys { it != null && it != Muscle.AUTRE }
            .mapValues { (_, lines) -> lines.sumOf { it.effectiveSets } }
            .maxByOrNull { it.value }
            ?.let { (muscle, added) ->
                val before = weekSets[muscle] ?: 0
                val total = before + added
                add(
                    SessionReason(
                        "volume",
                        S.f("pq_volume", muscle!!.label, before, added, total, VolumeLandmarks.zone(total).label,
                            VolumeLandmarks.MIN, VolumeLandmarks.MAX)
                    )
                )
            }

        // Individualisation : un mouvement visé stagne, les compléments gagnent une série.
        items.firstOrNull { it.boostedFor != null }?.let { item ->
            add(SessionReason("individualisation", S.f("pq_individualisation", item.boostedFor!!, Individualization.STALL_CYCLES)))
        }

        // Variation : un complément remplacé par une variante pour ce bloc de cycles.
        items.firstOrNull { it.rotatedFrom != null }?.let { item ->
            add(SessionReason("variation", S.f("pq_variation", item.exerciseName, item.rotatedFrom!!, Variation.CYCLES_PER_VARIANT)))
        }

        // Points faibles : les remèdes posés après une tentative manquée.
        items.filter { it.isRemedy }.forEach { item ->
            val cause = item.remedyFailure?.label?.lowercase() ?: return@forEach
            val target = item.remedyTargetId?.let(nameOf) ?: return@forEach
            add(SessionReason("points_faibles", S.f("pq_remede", item.exerciseName, cause, target)))
        }

        // Proximité de l'échec : la marge à garder sur le premier mouvement chargé.
        items.firstOrNull { it.loadKind == LoadKind.POURCENT && !it.isRemedy }?.let { item ->
            add(SessionReason("echec", S.f("pq_rir", Rir.rangeLabel(Rir.expected(item)), item.exerciseName)))
        }

        // Récupération : le repos prescrit entre les séries du premier mouvement.
        items.firstOrNull { (it.restSeconds ?: 0) > 0 }?.let { item ->
            add(SessionReason("recuperation", S.f("pq_recup", fmtRest(item.restSeconds!!), item.exerciseName)))
        }

        if (hasWarmup) add(SessionReason("echauffement", S.t("pq_echauffement")))
    }
}
