package com.fonte.data

import kotlinx.datetime.LocalDate

/**
 * Les rapports de la ligne de commande (`tools/fonte`) : ce que l'app sait, calculé
 * par le même code que les écrans (phase, variantes, remplacements, supersets, jour
 * proposé), en lignes courtes à lire dans un terminal plutôt que sur des captures.
 * Rien ici n'écrit dans la base.
 */
object CliReport {
    /** Les commandes, avec leur argument éventuel. */
    val COMMANDS = listOf("resume", "seance", "historique [jours]", "forces", "programme", "corps")

    fun run(command: String, arg: String? = null): String = when (command) {
        "resume" -> summary()
        "seance" -> session()
        "historique" -> history(arg?.toIntOrNull()?.coerceIn(1, 365) ?: 21)
        "forces" -> strength()
        "programme" -> Repo.activeProgram()?.let { Repo.programText(it) } ?: "Aucun programme actif.\n"
        "corps" -> body()
        else -> "Commande inconnue : $command. Commandes : ${COMMANDS.joinToString(", ")}\n"
    }

    // ------------------------------------------------------------------ séance du jour

    /** La séance du jour telle que l'écran la montre, ligne par ligne, avec son contexte. */
    fun session(): String = buildString {
        val today = today()
        appendLine("Séance du ${today.formatFr("EEEE d MMMM yyyy")}")
        val sessionId = Repo.sessionFor()
        val sets = sessionId?.let { Repo.sessionSets(it) }.orEmpty()
        val program = Repo.activeProgram()
        if (program == null) {
            appendLine("Aucun programme actif.")
            appendTodaySets(sets)
            return@buildString
        }
        val dayId = sessionId?.let { Repo.sessionProgramDayId(it) }
        val day = Repo.plannedDay(program, dayId)
        if (day == null) {
            appendLine("${program.name} : aucun jour à proposer.")
            appendTodaySets(sets)
            return@buildString
        }
        val cycle = Repo.cycleIndex(program)
        val phase = Repo.phaseFor(program)
        appendLine(
            listOfNotNull(
                program.name, day.title,
                if (program.periodized) "cycle ${cycle + 1} (${phase.label})" else null,
                day.durationLabel
            ).joinToString(" · ")
        )
        val done = day.doneIn(sets)
        appendLine(
            "Avancement : $done/${day.setCount} séries · " +
                if (dayId == null) "jour proposé par l'app (pas encore commencé)" else "jour en cours"
        )
        contextLines(program, day).forEach { appendLine(it) }

        appendLine()
        val bodyweightIds = Repo.bodyweightExerciseIds()
        day.items.forEachIndexed { i, item ->
            val weight = Repo.proposedWeight(item, sets, bodyweightIds)
            appendLine("${i + 1}. ${item.exerciseName} — ${item.prescriptionLabel}")
            appendLine(
                "   charge proposée : ${weight?.let { fmtLoad(it) } ?: "à trouver"} · fait ${item.doneIn(sets)}/${item.effectiveSets}" +
                    tags(item, day).joinToString("") { " · $it" }
            )
            item.strength?.let { appendLine("   référence : ${it.valueLabel} — ${it.originLabel}, ${shortDay(localDateOf(it.at))}") }
            val history = Repo.exerciseHistory(item.exerciseId, sessionId ?: -1)
            if (history.isNotEmpty()) {
                appendLine("   dernières : " + history.joinToString(" | ") { "${shortDay(parseDay(it.day))} ${it.summary}" })
            }
        }
        appendTodaySets(sets)
        Repo.nextSet()?.let { appendLine("Série suivante : ${it.label}" + if (it.loggable) "" else " (à saisir dans l'app)") }

        val reasons = Repo.sessionReasons(program, day, hasWarmup = true)
        if (reasons.isNotEmpty()) {
            appendLine()
            appendLine("Pourquoi cette séance :")
            reasons.forEach { appendLine("- [${it.principleId}] ${it.text}") }
        }
    }

    /** Ce qui module le jour : reprise, jour reposé, affûtage, décharge sautée, retests, remèdes. */
    private fun contextLines(program: Program, day: ProgramDay): List<String> = buildList {
        Repo.comeback()?.let {
            add("Reprise : ${it.gapDays} j d'arrêt, séance ${it.index}/${it.total} à ${it.percent} % des charges")
        }
        Repo.restedPick(program)?.takeIf { it.day.id == day.id }?.let {
            add(
                if (it.normal.id == it.day.id) "Reposé : ${it.gapDays} j sans séance, et c'est déjà le jour lourd"
                else "Reposé : ${it.gapDays} j sans séance, jour lourd proposé à la place de ${it.normal.title}"
            )
        }
        Repo.taperAttempt()?.let {
            add("Affûtage : tentative ${it.exerciseName} ${it.label} le ${shortDay(it.day)}")
        }
        Repo.skippedDeload(program)?.let {
            add("Décharge sautée : ${it.sessions} séances sur les ${Deload.WINDOW_DAYS} derniers jours pour ${it.expected} prévues")
        }
        Repo.retestCandidates(program).takeIf { it.isNotEmpty() }?.let { ids ->
            add("À retester après la décharge : " + ids.joinToString(", ") { Repo.exerciseName(it) })
        }
        Repo.expiredRemedies(program).takeIf { it.isNotEmpty() }?.let { items ->
            add("Remèdes arrivés à terme : " + items.joinToString(", ") { it.exerciseName })
        }
    }

    /** Ce que la ligne a de particulier aujourd'hui. */
    private fun tags(item: ProgramItem, day: ProgramDay): List<String> = listOfNotNull(
        item.superset?.let { s -> "superset $s avec ${Supersets.partnerOf(item, day)?.exerciseName}" },
        item.swappedFrom?.let { "remplace $it (aujourd'hui)" },
        item.rotatedFrom?.let { "variante de $it" },
        item.fillsMuscle?.let { m -> "pour les ${m.label.lowercase()}, à la place de ${item.fillsFor}" },
        item.boostedFor?.let { "+1 série car $it stagne" },
        item.remedy?.let { "remède" },
        "bonus : s'il reste du temps, hors avancement".takeIf { item.bonus }
    )

    private fun StringBuilder.appendTodaySets(sets: List<SetEntry>) {
        if (sets.isEmpty()) return
        appendLine()
        appendLine("Séries faites aujourd'hui :")
        byExercise(sets).forEach { (name, line) -> appendLine("- $name : $line") }
    }

    // ------------------------------------------------------------------ historique

    /** Les séances des [days] derniers jours, exercice par exercice : charge × reps @ marge. */
    fun history(days: Int): String = buildString {
        val today = today()
        val from = today.minusDays(days.toLong()).toString()
        appendLine("Séances des $days derniers jours")
        var count = 0
        Repo.activeDays(from, today.toString()).forEach { day ->
            Repo.sessionsOfDay(day).forEach { sessionId ->
                val sets = Repo.sessionSets(sessionId)
                if (sets.isEmpty()) return@forEach
                count++
                appendLine()
                appendLine("${shortDay(parseDay(day))} · ${Repo.sessionProgramLabel(sessionId) ?: "hors programme"} · ${sets.size} séries")
                byExercise(sets).forEach { (name, line) -> appendLine("  $name : $line") }
            }
        }
        if (count == 0) appendLine("Aucune séance.")
    }

    // ------------------------------------------------------------------ forces et objectifs

    /** Référence de force des mouvements suivis (programme et objectifs), et chemin vers chaque objectif. */
    fun strength(): String = buildString {
        val goals = Repo.goals()
        val outlooks = Repo.outlooks().associateBy { it.exerciseId }
        val inProgram = Repo.activeProgram()?.days.orEmpty().flatMap { it.items }
            .filter { it.loadKind == LoadKind.POURCENT }.map { it.exerciseId }
        val ids = (inProgram + goals.map { it.exerciseId }).distinct()
        appendLine("Forces de référence et objectifs")
        Repo.latestWeight()?.let { appendLine("Poids de corps : ${fmtWeight(it.weight)} kg (${shortDay(parseDay(it.day))})") }
        ids.forEach { id ->
            appendLine()
            val ref = Repo.strengthRef(id)
            appendLine(
                "${Repo.exerciseName(id)} : " +
                    (ref?.let { "${it.valueLabel} — ${it.originLabel}, ${shortDay(localDateOf(it.at))}" } ?: "pas de référence")
            )
            goals.firstOrNull { it.exerciseId == id }?.let { goal ->
                appendLine(
                    "  objectif ${goal.targetLabel}" +
                        (goal.targetDate?.let { " pour le ${shortDay(it)}" } ?: "") +
                        if (goal.reached) " — atteint" else ""
                )
                outlooks[id]?.let { appendLine("  ${it.label}") }
            }
        }
    }

    // ------------------------------------------------------------------ corps, nutrition, créatine

    /** Pesées, nutrition de la semaine et créatine : ce qui règle la prise de masse. */
    fun body(): String = buildString {
        val today = today()
        val profile = Repo.profile()
        appendLine("Poids")
        val weights = Repo.weightHistory(8)
        if (weights.isEmpty()) appendLine("  aucune pesée")
        weights.sortedBy { it.measuredAt }.forEach { appendLine("  ${shortDay(parseDay(it.day))} : ${fmtWeight(it.weight)} kg") }
        weights.maxByOrNull { it.measuredAt }?.let {
            appendLine("  dernière pesée il y a ${daysBetween(parseDay(it.day), today)} j")
        }
        Repo.goalWeightArrival()?.let { appendLine("  objectif : ${it.label}") }
        Repo.checkin()?.let { appendLine("  bilan : ${it.message}") }

        appendLine()
        appendLine("Nutrition, 7 derniers jours (cible ${profile.calorieGoal ?: "—"} kcal, ${profile.proteinGoal?.let { fmtWeight(it) } ?: "—"} g de protéines)")
        Repo.nutritionWeek().forEach { d ->
            appendLine(
                "  ${shortDay(parseDay(d.day))} : " +
                    if (d.calories == 0 && d.protein == 0.0) "rien de noté" else "${d.calories} kcal, ${fmtWeight(d.protein)} g prot."
            )
        }

        appendLine()
        if (!profile.creatine) appendLine("Créatine : suivi désactivé")
        else {
            val taken = Repo.creatineDays()
            val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
            appendLine(
                "Créatine sur 7 j (aujourd'hui à droite) : [" + week.joinToString("") { if (it in taken) "✓" else "-" } +
                    "] — ${Creatine.streak(taken, today)} j d'affilée, rappel à ${profile.creatineHour} h"
            )
        }
    }

    // ------------------------------------------------------------------ résumé

    /** L'état général en quelques lignes : la séance du jour, les dernières, le volume, le suivi. */
    fun summary(): String = buildString {
        val today = today()
        appendLine("Fonte · ${today.formatFr("EEEE d MMMM yyyy")}")
        val program = Repo.activeProgram()
        val summary = Repo.todaySummary()
        appendLine("Aujourd'hui : ${summary.title} · ${summary.detail} · ${summary.progress}")
        program?.let { p -> Repo.plannedDay(p, Repo.sessionFor()?.let { Repo.sessionProgramDayId(it) }) }?.let { day ->
            contextLines(program, day).forEach { appendLine("  $it") }
        }

        appendLine()
        appendLine("Dernières séances :")
        val sessions = Repo.activeDays(today.minusDays(30).toString(), today.toString()).reversed()
            .flatMap { day -> Repo.sessionsOfDay(day).map { day to it } }
            .mapNotNull { (day, id) -> Repo.sessionSets(id).size.takeIf { it > 0 }?.let { Triple(day, id, it) } }
            .take(6)
        if (sessions.isEmpty()) appendLine("  aucune sur 30 jours")
        sessions.forEach { (day, id, n) ->
            appendLine("  ${shortDay(parseDay(day))} · ${Repo.sessionProgramLabel(id) ?: "hors programme"} · $n séries")
        }

        val volume = Repo.hardSetsByMuscle(today.minusDays(7).toString(), today.toString())
        if (volume.isNotEmpty()) {
            appendLine()
            appendLine("Séries difficiles sur 7 j : " + volume.joinToString(", ") { "${it.muscle.label.lowercase()} ${it.sets}" })
        }

        appendLine()
        val lastWeigh = Repo.latestWeight()
        appendLine(
            "Suivi : " + listOf(
                lastWeigh?.let { "dernière pesée il y a ${daysBetween(parseDay(it.day), today)} j (${fmtWeight(it.weight)} kg)" } ?: "aucune pesée",
                "${Repo.nutritionWeek().count { it.calories > 0 }}/7 j de repas notés",
                if (Repo.profile().creatine) "créatine ${Creatine.streak(Repo.creatineDays(), today)} j d'affilée" else null
            ).filterNotNull().joinToString(" · ")
        )
    }

    // ------------------------------------------------------------------ outils

    /** Les séries regroupées par exercice, dans l'ordre où ils ont été abordés : « 85×3 85×3 85×4@1 ». */
    private fun byExercise(sets: List<SetEntry>): List<Pair<String, String>> =
        sets.sortedWith(compareBy({ it.performedAt }, { it.id }))
            .groupBy { it.exerciseId }
            .values.map { list ->
                list.first().exerciseName to list.joinToString(" ") { s ->
                    "${fmtWeight(s.weight)}×${s.reps}" + (s.rir?.let { "@$it" } ?: "")
                }
            }

    private fun shortDay(day: LocalDate): String = day.formatFr("EEE d MMM")

    private fun parseDay(iso: String): LocalDate = LocalDate.parse(iso)
}

