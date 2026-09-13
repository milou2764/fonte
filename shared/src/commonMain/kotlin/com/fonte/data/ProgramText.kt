package com.fonte.data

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
        phase: Phase? = null
    ): String = buildString {
        appendLine(program.name)
        // Compté sur les lignes telles qu'elles seront faites dans la phase en cours,
        // les mêmes que celles listées plus bas.
        val phasedDays = program.days.map { it.inPhase(phase ?: Phase.FORCE) }
        val filled = phasedDays.filter { it.items.isNotEmpty() }
        val average = if (filled.isEmpty()) 0 else filled.sumOf { it.estimatedMinutes } / filled.size
        appendLine(
            "${program.days.size} ${if (program.days.size > 1) "jours" else "jour"} · " +
                "${phasedDays.sumOf { it.setCount }} séries par cycle · " +
                (if (average > 0) "${Duration.label(average)} par séance · " else "") +
                "exporté depuis Fonte le ${today.formatFr("dd/MM/yyyy")}"
        )

        // Seuls les objectifs des exercices du programme : ce qu'il vise, pas tout le reste.
        val inProgram = program.days.flatMap { it.items }.map { it.exerciseId }.toSet()
        val relevant = goals.filter { it.exerciseId in inProgram }

        appendLine()
        appendLine("OBJECTIFS")
        val pending = relevant.filter { !it.reached }
        if (relevant.isEmpty()) appendLine("- Aucun objectif sur les exercices de ce programme")
        val byExercise = outlooks.associateBy { it.exerciseId }
        pending.forEach { goal ->
            val date = goal.targetDate?.let { ", pour le ${it.formatFr("dd/MM/yyyy")}" } ?: ""
            val outlook = byExercise[goal.exerciseId]?.let { " — ${it.label}" } ?: ""
            appendLine("- ${goal.exerciseName} : ${goal.targetLabel}$date$outlook")
        }
        relevant.filter { it.reached }.forEach { goal ->
            appendLine("- ${goal.exerciseName} : ${goal.targetLabel} — atteint")
        }

        appendLine()
        appendLine("PERFORMANCES ACTUELLES")
        appendLine("- Poids de corps : " + (bodyWeight?.let { "${fmtWeight(it)} kg" } ?: "non renseigné"))
        program.days.flatMap { it.items }
            .distinctBy { it.exerciseId }
            .forEach { item ->
                val ref = refs[item.exerciseId]
                appendLine(
                    "- ${item.exerciseName} : " +
                        if (ref == null) "aucune série chargée enregistrée"
                        else "${ref.kindLabel} ${fmtWeight(ref.weight)} kg (${ref.originLabel})"
                )
            }

        appendLine()
        appendLine("PROGRESSION")
        if (program.periodized && cycle != null && phase != null) {
            appendLine("- Programme périodisé · cycle ${cycle + 1} en cours, phase ${phase.label} (${phase.detail}).")
        }
        Coach.PROGRESSION_RULES.forEach { appendLine("- $it") }
        appendLine("- ${Coach.PRILEPIN_CAVEAT}")

        appendLine()
        append(program.toText(phase ?: Phase.FORCE).lines().drop(2).joinToString("\n").trimStart('\n'))
    }.trimEnd()
}
