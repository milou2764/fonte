package com.fonte.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Produit le résumé texte d'une période. Le texte est destiné à être collé dans une
 * IA pour analyse : d'abord le contexte (profil, objectifs), puis les moyennes de la
 * période, puis le détail jour par jour. Volontairement dense, sans tableaux ni
 * mise en forme qui n'apportent rien à la lecture par un modèle.
 */
object Report {

    private val DayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val ShortDayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", Locale.FRENCH)
    private val WeekdayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.FRENCH)

    fun build(from: LocalDate, to: LocalDate): String {
        val sb = StringBuilder()
        val dayCount = (to.toEpochDay() - from.toEpochDay() + 1).toInt().coerceAtLeast(1)

        sb.appendLine("SUIVI MUSCULATION & ALIMENTATION (application Fonte)")
        sb.appendLine("Période : ${from.format(DayFmt)} → ${to.format(DayFmt)} ($dayCount jours)")
        sb.appendLine()

        appendProfile(sb, from, to)
        val days = collectDays(from, to)
        appendSummary(sb, days, dayCount)
        appendMuscles(sb, from, to)
        appendOneRm(sb)
        appendGoals(sb)
        appendProgram(sb)
        appendDetail(sb, days)

        return sb.toString().trimEnd()
    }

    // ------------------------------------------------------------------ profil

    private fun appendProfile(sb: StringBuilder, from: LocalDate, to: LocalDate) {
        val profile = Repo.profile()
        sb.appendLine("PROFIL")
        val born = when (profile.sex) {
            Sex.HOMME -> "né le"
            Sex.FEMME -> "née le"
            else -> "naissance le"
        }
        sb.appendLine(
            "- Âge : " + (profile.age?.let { "$it ans" } ?: "non renseigné") +
                (profile.birthDate?.let { " ($born ${it.format(DayFmt)})" } ?: "")
        )
        sb.appendLine("- Sexe : " + (profile.sex?.label ?: "non renseigné"))
        sb.appendLine(
            "- Objectif calories : " +
                (profile.calorieGoal?.let { "${num(it.toDouble())} kcal/jour" } ?: "non renseigné")
        )
        sb.appendLine(
            "- Objectif protéines : " +
                (profile.proteinGoal?.let { "${num(it)} g/jour" } ?: "non renseigné")
        )
        sb.appendLine(
            "- Objectif lipides : " + (profile.fatGoal?.let { "${num(it)} g/jour" } ?: "non renseigné") +
                ", glucides : " + (profile.carbsGoal?.let { "${num(it)} g/jour" } ?: "non renseigné")
        )

        val weights = Repo.weightsBetween(from.toString(), to.toString())
        val current = weights.lastOrNull() ?: Repo.latestWeight()
        if (current == null) {
            sb.appendLine("- Poids : aucune pesée enregistrée")
        } else {
            val first = weights.firstOrNull()
            val trend = if (first != null && weights.size > 1) {
                val delta = current.weight - first.weight
                " (${signed(delta)} kg sur la période, ${weights.size} pesées)"
            } else {
                ""
            }
            sb.appendLine("- Poids : ${num(current.weight)} kg le ${LocalDate.parse(current.day).format(ShortDayFmt)}$trend")
        }

        Repo.vamevalTests(limit = 1).firstOrNull()?.let { test ->
            sb.appendLine(
                "- VMA : ${num(test.speed)} km/h (VAMEVAL palier ${num(test.stage)}, " +
                    "testé le ${LocalDate.parse(test.day).format(ShortDayFmt)})"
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
        sb.appendLine("VOLUME PAR GROUPE MUSCULAIRE")
        for (part in split) {
            val share = Math.round(part.volumeKg / total * 100)
            sb.appendLine("- ${part.label} : ${num(part.volumeKg)} kg ($share %, ${part.setCount} séries)")
        }
        sb.appendLine()
    }

    private fun appendSummary(sb: StringBuilder, days: List<DayData>, dayCount: Int) {
        val trainingDays = days.filter { it.hasSession }
        val eatingDays = days.filter { it.hasMeals }

        sb.appendLine("RÉSUMÉ DE LA PÉRIODE")
        if (trainingDays.isEmpty()) {
            sb.appendLine("- Séances : aucune")
        } else {
            val totalSets = trainingDays.sumOf { it.setCount }
            sb.appendLine(
                "- Séances : ${trainingDays.size} sur $dayCount jours " +
                    "(${num(totalSets.toDouble() / trainingDays.size)} séries par séance en moyenne)"
            )
            sb.appendLine("- Séries au total : $totalSets")
            sb.appendLine("- Volume total : ${num(trainingDays.sumOf { it.volume })} kg (séries × reps × masse)")
        }

        val profile = Repo.profile()
        if (eatingDays.isEmpty()) {
            sb.appendLine("- Alimentation : aucun plat enregistré")
        } else {
            val avgCal = eatingDays.sumOf { it.calories } / eatingDays.size
            val avgProt = eatingDays.sumOf { it.protein } / eatingDays.size
            sb.appendLine(
                "- Calories : ${num(avgCal)} kcal/jour en moyenne sur ${eatingDays.size} jours renseignés" +
                    goalGap(avgCal, profile.calorieGoal?.toDouble(), "kcal")
            )
            sb.appendLine(
                "- Protéines : ${num(avgProt)} g/jour en moyenne" +
                    goalGap(avgProt, profile.proteinGoal, "g") +
                    proteinPerKg(avgProt)
            )
            val avgFat = eatingDays.sumOf { it.fat } / eatingDays.size
            val avgCarbs = eatingDays.sumOf { it.carbs } / eatingDays.size
            val incomplete = eatingDays.count { !it.macrosComplete }
            sb.appendLine(
                "- Lipides : ${num(avgFat)} g/jour en moyenne" + goalGap(avgFat, profile.fatGoal, "g")
            )
            sb.appendLine(
                "- Glucides : ${num(avgCarbs)} g/jour en moyenne" + goalGap(avgCarbs, profile.carbsGoal, "g") +
                    if (incomplete > 0) " (valeurs partielles : $incomplete jours ont des plats sans lipides/glucides)"
                    else ""
            )
            val missing = dayCount - eatingDays.size
            if (missing > 0) {
                val list = days.filter { !it.hasMeals }.joinToString(", ") { it.date.format(ShortDayFmt) }
                sb.appendLine("- Jours sans donnée alimentaire : $missing ($list)")
            }
        }
        sb.appendLine()
    }

    private fun goalGap(actual: Double, goal: Double?, unit: String): String {
        if (goal == null || goal <= 0) return ""
        val delta = actual - goal
        return " — objectif ${num(goal)} $unit, écart ${signed(delta)} $unit"
    }

    private fun proteinPerKg(avgProtein: Double): String {
        val weight = Repo.latestWeight()?.weight ?: return ""
        if (weight <= 0) return ""
        return " (${num(avgProtein / weight)} g/kg de poids de corps)"
    }

    // --------------------------------------------------------------------- 1RM

    private fun appendOneRm(sb: StringBuilder) {
        val exerciseIds = Repo.exercisesWithOneRm()
        val estimated = Repo.estimatedOnlyStrength()
        if (exerciseIds.isEmpty() && estimated.isEmpty()) return

        sb.appendLine("FORCE MAXIMALE (1RM)")
        for (id in exerciseIds) {
            val history = Repo.oneRmHistory(id, limit = 2)
            val latest = history.firstOrNull() ?: continue
            val previous = history.getOrNull(1)
            val kind = if (latest.estimated) "estimé" else "testé"
            val line = StringBuilder(
                "- ${latest.exerciseName} : ${num(latest.weight)} kg " +
                    "($kind le ${LocalDate.parse(latest.day).format(ShortDayFmt)})"
            )
            if (previous != null) {
                val delta = latest.weight - previous.weight
                line.append(
                    " — précédent ${num(previous.weight)} kg " +
                        "le ${LocalDate.parse(previous.day).format(ShortDayFmt)}, ${signed(delta)} kg"
                )
            }
            sb.appendLine(line)
        }

        // Les exercices jamais testés ont quand même une force lisible dans les séries :
        // l'omettre priverait l'analyse de la moitié du tableau.
        for (ref in estimated) {
            sb.appendLine(
                "- ${ref.exerciseName} : ${num(ref.weight)} kg (${ref.originLabel}" +
                    (ref.fromSet?.let { " le ${dayOf(it)}" } ?: "") + ")"
            )
        }
        sb.appendLine()
    }

    // ------------------------------------------------------------- objectifs

    /**
     * Les objectifs disent où l'usager veut aller : sans eux, une IA qui lit le
     * rapport ne peut commenter que le chemin parcouru, pas la direction prise.
     */
    private fun appendGoals(sb: StringBuilder) {
        val goals = Repo.goals()
        val vameval = Repo.vamevalGoal()
        if (goals.isEmpty() && vameval == null) return

        sb.appendLine("OBJECTIFS")
        for (goal in goals) {
            val state = goal.achievedBy?.let { "atteint le ${dayOf(it)} (${it.label})" }
                ?: goal.bestSet?.let {
                    "en cours, ${Math.round(goal.progress * 100)} % " +
                        "(meilleure série ${it.label} le ${dayOf(it)})"
                }
                ?: "en cours, aucune série enregistrée sur cet exercice"
            val since = goal.record?.let { r ->
                val what = if (r.equalled) "la dernière tentative" else "le record"
                when (r.sessionsSince) {
                    0 -> if (r.equalled) ", record égalé à la dernière séance"
                    else ", record établi à la dernière séance"
                    1 -> ", 1 séance depuis $what " +
                        "(${LocalDate.parse(r.lastAttemptDay).format(ShortDayFmt)})"
                    else -> ", ${r.sessionsSince} séances depuis $what " +
                        "(${LocalDate.parse(r.lastAttemptDay).format(ShortDayFmt)})"
                }
            } ?: ""
            sb.appendLine("- ${goal.exerciseName} : ${goal.targetLabel} — $state$since")
        }

        if (vameval != null) {
            val state = vameval.achievedBy?.let {
                "atteint le ${LocalDate.parse(it.day).format(ShortDayFmt)} au palier ${num(it.stage)}"
            } ?: vameval.best?.let {
                "en cours, ${Math.round(vameval.progress * 100)} % " +
                    "(meilleur palier ${num(it.stage)} le ${LocalDate.parse(it.day).format(ShortDayFmt)})"
            } ?: "en cours, aucun test enregistré"
            sb.appendLine("- VAMEVAL : ${vameval.targetLabel} — $state")
        }
        sb.appendLine()
    }

    private fun dayOf(set: SetEntry): String = LocalDate.parse(set.day).format(ShortDayFmt)

    // ------------------------------------------------------------- programme

    /**
     * Le programme prescrit, en regard de ce qui a été fait. C'est ce qui permet de
     * juger l'écart entre le plan et la réalité, pas seulement le volume brut.
     */
    private fun appendProgram(sb: StringBuilder) {
        val program = Repo.activeProgram() ?: return
        sb.appendLine("PROGRAMME SUIVI : ${program.name}")
        for (day in program.days) {
            sb.appendLine("- ${day.title}")
            if (day.items.isEmpty()) {
                sb.appendLine("    (aucun exercice)")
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
        sb.appendLine("DÉTAIL PAR JOUR")
        val filled = days.filter { !it.isEmpty }
        if (filled.isEmpty()) {
            sb.appendLine("Aucune donnée sur la période.")
            return
        }

        for (day in filled) {
            sb.appendLine()
            sb.appendLine(
                "${day.date.format(ShortDayFmt)} " +
                    "(${day.date.format(WeekdayFmt).replaceFirstChar { it.uppercase() }})"
            )

            if (day.hasSession) {
                val plan = day.programLabel?.let { " · $it" } ?: ""
                sb.appendLine("  Séance — ${day.setCount} séries, volume ${num(day.volume)} kg$plan")
                for (group in day.setGroups) {
                    val mass = if (group.weight == 0.0) "poids du corps" else "${num(group.weight)} kg"
                    sb.appendLine(
                        "    ${group.exerciseName} : ${group.count}×${group.reps} @ $mass, " +
                            "récup ${fmtRest(group.restSeconds)}"
                    )
                }
            } else {
                sb.appendLine("  Pas de séance")
            }

            if (day.hasMeals) {
                sb.appendLine(
                    "  Alimentation — ${num(day.calories)} kcal, ${num(day.protein)} g de protéines, " +
                        "${num(day.fat)} g de lipides, ${num(day.carbs)} g de glucides" +
                        if (day.macrosComplete) "" else " (lipides/glucides partiels)"
                )
                for (entry in day.meals) {
                    sb.appendLine(
                        "    ${entry.name}, ${entry.amountLabel} : " +
                            "${num(entry.totalCalories)} kcal, ${num(entry.totalProtein)} g prot." +
                            (entry.totalFat?.let { ", ${num(it)} g lip." } ?: "") +
                            (entry.totalCarbs?.let { ", ${num(it)} g gluc." } ?: "")
                    )
                }
            } else {
                sb.appendLine("  Alimentation non renseignée")
            }

            day.weight?.let { sb.appendLine("  Poids : ${num(it)} kg") }
        }
    }

    // ----------------------------------------------------------------- formats

    /** Nombre à la française : espace pour les milliers, virgule décimale, 1 décimale max. */
    private fun num(value: Double): String {
        val rounded = Math.round(value * 10.0) / 10.0
        val text = if (rounded == rounded.toLong().toDouble()) {
            String.format(Locale.FRANCE, "%,d", rounded.toLong())
        } else {
            String.format(Locale.FRANCE, "%,.1f", rounded)
        }
        // Locale.FRANCE separe les milliers par une espace insecable : on la remplace
        // par une espace ordinaire, plus sure dans un texte copie-colle.
        return text.replace('\u00A0', ' ').replace('\u202F', ' ')
    }

    private fun signed(value: Double): String {
        val rounded = Math.round(value * 10.0) / 10.0
        return if (rounded > 0) "+${num(rounded)}" else num(rounded)
    }
}
