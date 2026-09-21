package com.fonte.data

import com.fonte.i18n.S

import kotlinx.datetime.LocalDate

/**
 * Produit le résumé texte d'une période. Le texte est destiné à être collé dans une
 * IA pour analyse : d'abord le contexte (profil, objectifs), puis les moyennes de la
 * période, puis le détail jour par jour. Volontairement dense, sans tableaux ni
 * mise en forme qui n'apportent rien à la lecture par un modèle.
 */
object Report {

    private const val DayFmt = "dd/MM/yyyy"
    private const val ShortDayFmt = "dd/MM"
    private const val WeekdayFmt = "EEEE"

    fun build(from: LocalDate, to: LocalDate): String {
        val sb = StringBuilder()
        val dayCount = (to.toEpochDay() - from.toEpochDay() + 1).toInt().coerceAtLeast(1)

        sb.appendLine(S.t("suivi_musculation_alimentation_application_fonte"))
        sb.appendLine(S.f("periode_jours", from.formatFr(DayFmt), to.formatFr(DayFmt), dayCount))
        sb.appendLine()

        appendProfile(sb, from, to)
        val days = collectDays(from, to)
        appendSummary(sb, days, dayCount)
        appendMuscles(sb, from, to)
        appendOneRm(sb)
        appendGoals(sb)
        appendPrAttempts(sb, from, to)
        appendProgram(sb)
        appendDetail(sb, days)

        return sb.toString().trimEnd()
    }

    // ------------------------------------------------------------------ profil

    private fun appendProfile(sb: StringBuilder, from: LocalDate, to: LocalDate) {
        val profile = Repo.profile()
        sb.appendLine(S.t("profil_2"))
        val born = when (profile.sex) {
            Sex.HOMME -> S.t("ne_le")
            Sex.FEMME -> S.t("nee_le")
            else -> S.t("naissance_le")
        }
        sb.appendLine(
            S.t("age") + (profile.age?.let { S.f("ans", it) } ?: S.t("non_renseigne")) +
                (profile.birthDate?.let { " ($born ${it.formatFr(DayFmt)})" } ?: "")
        )
        sb.appendLine(S.t("sexe_2") + (profile.sex?.label ?: S.t("non_renseigne")))
        sb.appendLine(
            S.t("objectif_calories_2") +
                (profile.calorieGoal?.let { S.f("kcal_jour_3", num(it.toDouble())) } ?: S.t("non_renseigne"))
        )
        sb.appendLine(
            S.t("objectif_proteines_2") +
                (profile.proteinGoal?.let { S.f("g_jour_2", num(it)) } ?: S.t("non_renseigne"))
        )
        sb.appendLine(
            S.t("objectif_lipides_2") + (profile.fatGoal?.let { S.f("g_jour_2", num(it)) } ?: S.t("non_renseigne")) +
                S.t("glucides_2") + (profile.carbsGoal?.let { S.f("g_jour_2", num(it)) } ?: S.t("non_renseigne"))
        )

        val weights = Repo.weightsBetween(from.toString(), to.toString())
        val current = weights.lastOrNull() ?: Repo.latestWeight()
        if (current == null) {
            sb.appendLine(S.t("poids_aucune_pesee_enregistree"))
        } else {
            val first = weights.firstOrNull()
            val trend = if (first != null && weights.size > 1) {
                val delta = current.weight - first.weight
                S.f("kg_sur_la_periode_pesees", signed(delta), weights.size)
            } else {
                ""
            }
            sb.appendLine(S.f("poids_kg_le", num(current.weight), LocalDate.parse(current.day).formatFr(ShortDayFmt), trend))
        }

        Repo.vamevalTests(limit = 1).firstOrNull()?.let { test ->
            sb.appendLine(
                S.f("vma_km_h_vameval_palier", num(test.speed), num(test.stage)) +
                    S.f("teste_le", LocalDate.parse(test.day).formatFr(ShortDayFmt))
            )
        }
        sb.appendLine()
    }

    // ------------------------------------------------------------------ données

    private class DayData(
        val date: LocalDate,
        val setGroups: List<SetGroup>,
        val meals: List<MealEntry>,
        val weight: Double?,
        /** Jour de programme suivi ce jour-là, s'il y en a un. */
        val programLabel: String? = null
    ) {
        val setCount get() = setGroups.sumOf { it.count }
        val volume get() = setGroups.sumOf { it.count * it.reps * it.weight }
        val calories get() = meals.sumOf { it.totalCalories }
        val protein get() = meals.sumOf { it.totalProtein }
        val fat get() = meals.sumOf { it.totalFat ?: 0.0 }
        val carbs get() = meals.sumOf { it.totalCarbs ?: 0.0 }
        /** Vrai si tous les plats du jour renseignent lipides et glucides. */
        val macrosComplete get() = meals.all { it.fat != null && it.carbs != null }
        val hasSession get() = setGroups.isNotEmpty()
        val hasMeals get() = meals.isNotEmpty()
        val isEmpty get() = !hasSession && !hasMeals && weight == null
    }

    private fun collectDays(from: LocalDate, to: LocalDate): List<DayData> {
        val weights = Repo.weightsBetween(from.toString(), to.toString())
            .groupBy { it.day }
            .mapValues { (_, list) -> list.last().weight }

        val out = mutableListOf<DayData>()
        var date = from
        while (!date.isAfter(to)) {
            val key = date.toString()
            val sessions = Repo.sessionsOfDay(key)
            val groups = sessions.flatMap { Repo.groupedSets(it) }
            val program = sessions.firstNotNullOfOrNull { Repo.sessionProgramLabel(it) }
            out += DayData(date, groups, Repo.mealEntries(key), weights[key], program)
            date = date.plusDays(1)
        }
        return out
    }

    // ------------------------------------------------------------------ résumé

    /** Répartition du volume par groupe musculaire : ce que la période a travaillé. */
    private fun appendMuscles(sb: StringBuilder, from: LocalDate, to: LocalDate) {
        val split = Repo.volumeByMuscle(from.toString(), to.toString())
        val total = split.sumOf { it.volumeKg }
        if (split.isEmpty() || total <= 0) return
        sb.appendLine(S.t("volume_par_groupe_musculaire"))
        for (part in split) {
            val share = Math.round(part.volumeKg / total * 100)
            sb.appendLine(S.f("kg_series", part.label, num(part.volumeKg), share, part.setCount))
        }
        sb.appendLine()
    }

    private fun appendSummary(sb: StringBuilder, days: List<DayData>, dayCount: Int) {
        val trainingDays = days.filter { it.hasSession }
        val eatingDays = days.filter { it.hasMeals }

        sb.appendLine(S.t("resume_de_la_periode"))
        if (trainingDays.isEmpty()) {
            sb.appendLine(S.t("seances_aucune"))
        } else {
            val totalSets = trainingDays.sumOf { it.setCount }
            sb.appendLine(
                S.f("seances_sur_jours", trainingDays.size, dayCount) +
                    S.f("series_par_seance_en_moyenne", num(totalSets.toDouble() / trainingDays.size))
            )
            sb.appendLine(S.f("series_au_total", totalSets))
            sb.appendLine(S.f("volume_total_kg_series_reps_masse", num(trainingDays.sumOf { it.volume })))
        }

        val profile = Repo.profile()
        if (eatingDays.isEmpty()) {
            sb.appendLine(S.t("alimentation_aucun_plat_enregistre"))
        } else {
            val avgCal = eatingDays.sumOf { it.calories } / eatingDays.size
            val avgProt = eatingDays.sumOf { it.protein } / eatingDays.size
            sb.appendLine(
                S.f("calories_kcal_jour_en_moyenne_sur", num(avgCal), eatingDays.size) +
                    goalGap(avgCal, profile.calorieGoal?.toDouble(), "kcal")
            )
            sb.appendLine(
                S.f("proteines_g_jour_en_moyenne", num(avgProt)) +
                    goalGap(avgProt, profile.proteinGoal, "g") +
                    proteinPerKg(avgProt)
            )
            val avgFat = eatingDays.sumOf { it.fat } / eatingDays.size
            val avgCarbs = eatingDays.sumOf { it.carbs } / eatingDays.size
            val incomplete = eatingDays.count { !it.macrosComplete }
            sb.appendLine(
                S.f("lipides_g_jour_en_moyenne", num(avgFat)) + goalGap(avgFat, profile.fatGoal, "g")
            )
            sb.appendLine(
                S.f("glucides_g_jour_en_moyenne", num(avgCarbs)) + goalGap(avgCarbs, profile.carbsGoal, "g") +
                    if (incomplete > 0) S.f("valeurs_partielles_jours_ont_des_plats", incomplete)
                    else ""
            )
            val missing = dayCount - eatingDays.size
            if (missing > 0) {
                val list = days.filter { !it.hasMeals }.joinToString(", ") { it.date.formatFr(ShortDayFmt) }
                sb.appendLine(S.f("jours_sans_donnee_alimentaire", missing, list))
            }
        }
        sb.appendLine()
    }

    private fun goalGap(actual: Double, goal: Double?, unit: String): String {
        if (goal == null || goal <= 0) return ""
        val delta = actual - goal
        return S.f("objectif_ecart", num(goal), unit, signed(delta), unit)
    }

    private fun proteinPerKg(avgProtein: Double): String {
        val weight = Repo.latestWeight()?.weight ?: return ""
        if (weight <= 0) return ""
        return S.f("g_kg_de_poids_de_corps", num(avgProtein / weight))
    }

    // --------------------------------------------------------------------- 1RM

    private fun appendOneRm(sb: StringBuilder) {
        val exerciseIds = Repo.exercisesWithOneRm()
        val estimated = Repo.estimatedOnlyStrength()
        if (exerciseIds.isEmpty() && estimated.isEmpty()) return

        sb.appendLine(S.t("force_maximale_1rm_2"))
        for (id in exerciseIds) {
            val history = Repo.oneRmHistory(id, limit = 2)
            val latest = history.firstOrNull() ?: continue
            val previous = history.getOrNull(1)
            val kind = if (latest.estimated) S.t("estime") else S.t("teste")
            val line = StringBuilder(
                S.f("kg_10", latest.exerciseName, num(latest.weight)) +
                    S.f("le_4", kind, LocalDate.parse(latest.day).formatFr(ShortDayFmt))
            )
            if (previous != null) {
                val delta = latest.weight - previous.weight
                line.append(
                    S.f("precedent_kg_2", num(previous.weight)) +
                        S.f("le_kg", LocalDate.parse(previous.day).formatFr(ShortDayFmt), signed(delta))
                )
            }
            sb.appendLine(line)
        }

        // Les exercices jamais testés ont quand même une force lisible dans les séries :
        // l'omettre priverait l'analyse de la moitié du tableau.
        for (ref in estimated) {
            sb.appendLine(
                S.f("kg_11", ref.exerciseName, num(ref.weight), ref.originLabel) +
                    (ref.fromSet?.let { S.f("le_5", dayOf(it)) } ?: "") + ")"
            )
        }
        sb.appendLine()
    }

    // ------------------------------------------------------------- objectifs

    /**
     * Les objectifs disent où l'usager veut aller : sans eux, une IA qui lit le
     * rapport ne peut commenter que le chemin parcouru, pas la direction prise.
     */
    private fun appendPrAttempts(sb: StringBuilder, from: LocalDate, to: LocalDate) {
        val attempts = Repo.prAttemptsBetween(from.toString(), to.toString())
        if (attempts.isEmpty()) return
        sb.appendLine(S.t("tentatives_de_record"))
        for (a in attempts) {
            val cause = a.failure?.let { " · ${it.label.lowercase()}" } ?: ""
            sb.appendLine("- ${LocalDate.parse(a.day).formatFr(ShortDayFmt)} · ${a.exerciseName} : ${S.f("vise_fait", a.targetLabel, a.resultLabel)} — ${a.outcome.label.lowercase()}$cause")
        }
        sb.appendLine()
    }

    private fun appendGoals(sb: StringBuilder) {
        val goals = Repo.goals()
        val vameval = Repo.vamevalGoal()
        if (goals.isEmpty() && vameval == null) return

        sb.appendLine(S.t("objectifs_2"))
        for (goal in goals) {
            val state = goal.achievedBy?.let { S.f("atteint_le_2", dayOf(it), it.label) }
                ?: goal.bestSet?.let {
                    S.f("en_cours_3", Math.round(goal.progress * 100)) +
                        S.f("meilleure_serie_le_2", it.label, dayOf(it))
                }
                ?: S.t("en_cours_aucune_serie_enregistree_sur")
            val since = goal.record?.let { r ->
                val what = if (r.equalled) S.t("la_derniere_tentative") else S.t("le_record")
                when (r.sessionsSince) {
                    0 -> if (r.equalled) S.t("record_egale_a_la_derniere_seance")
                    else S.t("record_etabli_a_la_derniere_seance")
                    1 -> S.f("1_seance_depuis", what) +
                        "(${LocalDate.parse(r.lastAttemptDay).formatFr(ShortDayFmt)})"
                    else -> S.f("seances_depuis", r.sessionsSince, what) +
                        "(${LocalDate.parse(r.lastAttemptDay).formatFr(ShortDayFmt)})"
                }
            } ?: ""
            sb.appendLine("- ${goal.exerciseName} : ${goal.targetLabel} — $state$since")
        }

        if (vameval != null) {
            val state = vameval.achievedBy?.let {
                S.f("atteint_le_au_palier_2", LocalDate.parse(it.day).formatFr(ShortDayFmt), num(it.stage))
            } ?: vameval.best?.let {
                S.f("en_cours_3", Math.round(vameval.progress * 100)) +
                    S.f("meilleur_palier_le_2", num(it.stage), LocalDate.parse(it.day).formatFr(ShortDayFmt))
            } ?: S.t("en_cours_aucun_test_enregistre")
            sb.appendLine(S.f("vameval_2", vameval.targetLabel, state))
        }
        sb.appendLine()
    }

    private fun dayOf(set: SetEntry): String = LocalDate.parse(set.day).formatFr(ShortDayFmt)

    // ------------------------------------------------------------- programme

    /**
     * Le programme prescrit, en regard de ce qui a été fait. C'est ce qui permet de
     * juger l'écart entre le plan et la réalité, pas seulement le volume brut.
     */
    private fun appendProgram(sb: StringBuilder) {
        val program = Repo.activeProgram() ?: return
        sb.appendLine(S.f("programme_suivi", program.name))
        for (day in program.days) {
            sb.appendLine("- ${day.title}")
            if (day.items.isEmpty()) {
                sb.appendLine(S.t("aucun_exercice_3"))
                continue
            }
            for (item in day.items) {
                sb.appendLine("    ${item.exerciseName} : ${item.volumeLabel} · ${item.loadLabel}")
            }
        }
        sb.appendLine()
    }

    // ------------------------------------------------------------------ détail

    private fun appendDetail(sb: StringBuilder, days: List<DayData>) {
        sb.appendLine(S.t("detail_par_jour"))
        val filled = days.filter { !it.isEmpty }
        if (filled.isEmpty()) {
            sb.appendLine(S.t("aucune_donnee_sur_la_periode"))
            return
        }

        for (day in filled) {
            sb.appendLine()
            sb.appendLine(
                "${day.date.formatFr(ShortDayFmt)} " +
                    "(${day.date.formatFr(WeekdayFmt).replaceFirstChar { it.uppercase() }})"
            )

            if (day.hasSession) {
                val plan = day.programLabel?.let { " · $it" } ?: ""
                sb.appendLine(S.f("seance_series_volume_kg", day.setCount, num(day.volume), plan))
                for (group in day.setGroups) {
                    val mass = if (group.weight == 0.0) S.t("poids_du_corps_2") else "${num(group.weight)} kg"
                    sb.appendLine(
                        "    ${group.exerciseName} : ${group.count}×${group.reps} @ $mass, " +
                            S.f("recup", fmtRest(group.restSeconds))
                    )
                }
            } else {
                sb.appendLine(S.t("pas_de_seance"))
            }

            if (day.hasMeals) {
                sb.appendLine(
                    S.f("alimentation_kcal_g_de_proteines", num(day.calories), num(day.protein)) +
                        S.f("g_de_lipides_g_de_glucides", num(day.fat), num(day.carbs)) +
                        if (day.macrosComplete) "" else S.t("lipides_glucides_partiels")
                )
                for (entry in day.meals) {
                    sb.appendLine(
                        "    ${entry.name}, ${entry.amountLabel} : " +
                            S.f("kcal_g_prot", num(entry.totalCalories), num(entry.totalProtein)) +
                            (entry.totalFat?.let { S.f("g_lip_2", num(it)) } ?: "") +
                            (entry.totalCarbs?.let { S.f("g_gluc_2", num(it)) } ?: "")
                    )
                }
            } else {
                sb.appendLine(S.t("alimentation_non_renseignee"))
            }

            day.weight?.let { sb.appendLine(S.f("poids_kg", num(it))) }
        }
    }

    // ----------------------------------------------------------------- formats

    /** Nombre à la française : espace pour les milliers, virgule décimale, 1 décimale max. */
    private fun num(value: Double): String {
        val tenths = Math.round(value * 10.0)
        val whole = tenths / 10
        val decimal = Math.abs(tenths % 10)
        return fmtInt(whole) + if (decimal == 0L) "" else "${S.decimal}$decimal"
    }

    private fun signed(value: Double): String {
        val rounded = Math.round(value * 10.0) / 10.0
        return if (rounded > 0) "+${num(rounded)}" else num(rounded)
    }
}
