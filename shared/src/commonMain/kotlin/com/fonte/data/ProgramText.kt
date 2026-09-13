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
        today: LocalDate = today()
    ): String = buildString {
        appendLine(program.name)
        appendLine(
            "${program.days.size} ${if (program.days.size > 1) "jours" else "jour"} · " +
                "${program.days.sumOf { it.setCount }} séries par cycle · " +
                "exporté depuis Fonte le ${today.formatFr("dd/MM/yyyy")}"
        )

        appendLine()
        appendLine("OBJECTIFS")
        val pending = goals.filter { !it.reached }
        if (pending.isEmpty()) appendLine("- Aucun objectif en cours")
        val byExercise = outlooks.associateBy { it.exerciseId }
        pending.forEach { goal ->
            val date = goal.targetDate?.let { ", pour le ${it.formatFr("dd/MM/yyyy")}" } ?: ""
            val outlook = byExercise[goal.exerciseId]?.let { " — ${it.label}" } ?: ""
            appendLine("- ${goal.exerciseName} : ${goal.targetLabel}$date$outlook")
        }
        goals.filter { it.reached }.forEach { goal ->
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
        append(program.toText().lines().drop(2).joinToString("\n").trimStart('\n'))
    }.trimEnd()
}
