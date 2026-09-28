package com.fonte.data

import com.fonte.i18n.S

import kotlinx.datetime.LocalDate

/**
 * Le programme en texte, précédé de ce qui lui donne son sens : les objectifs qu'il
 * vise et la force d'où l'on part. Collé dans une note ou donné à une IA, le
 * programme se lit alors sans rien avoir à expliquer.
 */
object ProgramText {

    fun build(
        program: Program,
        goals: List<ExerciseGoal>,
        outlooks: List<Outlook>,
        refs: Map<Long, StrengthRef>,
        bodyWeight: Double?,
        today: LocalDate = today(),
        cycle: Int? = null,
        phase: Phase? = null,
        /** En reprise, la part des charges habituelles. */
        returnFactor: Double = 1.0
    ): String = buildString {
        appendLine(program.name)
        // Compté sur les lignes telles qu'elles seront faites dans la phase en cours,
        // les mêmes que celles listées plus bas.
        val phasedDays = program.days.map { it.inPhase(phase ?: Phase.FORCE, returnFactor) }
        val filled = phasedDays.filter { it.items.isNotEmpty() }
        val average = if (filled.isEmpty()) 0 else filled.sumOf { it.estimatedMinutes } / filled.size
        appendLine(
            "${program.days.size} ${S.p("jours", program.days.size)} · " +
                S.f("series_par_cycle", phasedDays.sumOf { it.setCount }) +
                (if (average > 0) S.f("par_seance", Duration.label(average)) else "") +
                S.f("exporte_depuis_fonte_le", today.formatFr("dd/MM/yyyy"))
        )

        // Seuls les objectifs des exercices du programme : ce qu'il vise, pas tout le reste.
        val inProgram = program.days.flatMap { it.items }.map { it.exerciseId }.toSet()
        val relevant = goals.filter { it.exerciseId in inProgram }

        appendLine()
        appendLine(S.t("objectifs_2"))
        val pending = relevant.filter { !it.reached }
        if (relevant.isEmpty()) appendLine(S.t("aucun_objectif_sur_les_exercices_de"))
        val byExercise = outlooks.associateBy { it.exerciseId }
        pending.forEach { goal ->
            val date = goal.targetDate?.let { S.f("pour_le", it.formatFr("dd/MM/yyyy")) } ?: ""
            val outlook = byExercise[goal.exerciseId]?.let { " — ${it.label}" } ?: ""
            appendLine("- ${goal.exerciseName} : ${goal.targetLabel}$date$outlook")
        }
        relevant.filter { it.reached }.forEach { goal ->
            appendLine(S.f("atteint_2", goal.exerciseName, goal.targetLabel))
        }

        appendLine()
        appendLine(S.t("performances_actuelles"))
        appendLine(S.t("poids_de_corps_2") + (bodyWeight?.let { "${fmtWeight(it)} kg" } ?: S.t("non_renseigne")))
        program.days.flatMap { it.items }
            .distinctBy { it.exerciseId }
            .forEach { item ->
                val ref = refs[item.exerciseId]
                appendLine(
                    "- ${item.exerciseName} : " +
                        if (ref == null) S.t("aucune_serie_chargee_enregistree")
                        else S.f("kg_9", ref.kindLabel, fmtWeight(ref.weight), ref.originLabel)
                )
            }

        appendLine()
        appendLine(S.t("progression_2"))
        if (program.periodized && cycle != null && phase != null) {
            appendLine(S.f("programme_periodise_cycle_en_cours_phase", cycle + 1, phase.label, phase.detail))
        }
        Coach.PROGRESSION_RULES.forEach { appendLine("- $it") }
        appendLine("- ${Coach.PRILEPIN_CAVEAT}")

        appendLine()
        append(program.toText(phase ?: Phase.FORCE, returnFactor).lines().drop(2).joinToString("\n").trimStart('\n'))
    }.trimEnd()
}
