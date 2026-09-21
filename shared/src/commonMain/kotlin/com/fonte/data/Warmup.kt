package com.fonte.data

import com.fonte.i18n.S

/** Une phase de l'échauffement : un titre, sa durée, et ses étapes à cocher. */
data class WarmupPhase(val title: String, val minutes: Int, val steps: List<String>, val note: String? = null)

/**
 * L'échauffement d'une tentative de record : préparer les articulations qui vont
 * souffrir, réveiller le geste exact, et arriver à la barre frais. Les séries
 * d'approche se calculent depuis le record visé, et ne doivent pas l'entamer.
 */
object Warmup {

    /** La famille de mouvement, qui décide de la mobilité et de l'activation. */
    enum class Family { PULL, PUSH, LEGS, OTHER }

    fun familyOf(key: String?, muscle: Muscle?): Family = when {
        key == Catalogue.DEADLIFT || key == Catalogue.ROMANIAN_DEADLIFT || key == Catalogue.HIP_THRUST -> Family.LEGS
        muscle == Muscle.QUADRICEPS || muscle == Muscle.ISCHIOS || muscle == Muscle.FESSIERS || muscle == Muscle.MOLLETS -> Family.LEGS
        muscle == Muscle.DOS || muscle == Muscle.BICEPS -> Family.PULL
        muscle == Muscle.PECTORAUX || muscle == Muscle.EPAULES || muscle == Muscle.TRICEPS -> Family.PUSH
        else -> Family.OTHER
    }

    /**
     * Le plan : pour un des cinq mouvements de référence ([Lifts.KEY_LIFTS]), la
     * mobilité, l'activation et l'avant-essai lui sont propres ; sinon ils viennent
     * de la famille.
     */
    fun plan(family: Family, bodyweight: Boolean, targetReps: Int, targetWeight: Double, key: String? = null): List<WarmupPhase> {
        val f = family.name.lowercase()
        val lift = key?.takeIf { Lifts.isKeyLift(it) && it != Catalogue.PULL_UPS }
        val mob = lift?.let { l -> (1..4).map { S.t("ech_mobilite_${l}_$it") } } ?: (1..4).map { S.t("ech_mobilite_${f}_$it") }
        val act = lift?.let { l -> (1..2).map { S.t("ech_activation_${l}_$it") } } ?: (1..2).map { S.t("ech_activation_${f}_$it") }
        val before = lift?.let { l -> (1..3).map { S.t("ech_avant_${l}_$it") } } ?: (1..3).map { S.t("ech_avant_$it") }
        return listOf(
            WarmupPhase(S.t("ech_temperature"), 5, listOf(S.t("ech_temperature_1"))),
            WarmupPhase(S.t("ech_mobilite"), 4, mob),
            WarmupPhase(S.t("ech_activation"), 3, act),
            approach(bodyweight, targetReps, targetWeight, key).let { WarmupPhase(S.t("ech_approche"), 8, it.dropLast(1), it.last()) },
            WarmupPhase(S.t("ech_avant_l_essai"), 4, before)
        )
    }

    /**
     * Séries d'approche, dans l'exécution exacte du record.
     * Record de répétitions (poids du corps ou peu de lest, cible ≥ 6 reps) : trois
     * séries courtes, jamais plus d'un tiers de la cible chacune, moins de la moitié
     * au total. Record de charge : une montée à 40, 60, 75 puis 90 % de la charge
     * visée, le nombre de reps qui décroît.
     */
    fun approach(bodyweight: Boolean, targetReps: Int, targetWeight: Double, key: String? = null): List<String> {
        val repsRecord = targetReps >= 6 && (bodyweight || targetWeight <= 0.0)
        if (repsRecord) {
            val cap = maxOf(2, targetReps / 3)
            val first = minOf(3, cap)
            val second = minOf(5, cap)
            val third = 2
            return listOf(
                S.f("ech_approche_reps_1", first),
                S.f("ech_approche_reps_2", second),
                S.f("ech_approche_reps_3", third),
                S.f("ech_approche_total", first + second + third, targetReps)
            )
        }
        val top = Lifts.approachTop(key)
        val steps = listOf(0.4 to 5, 0.6 to 3, 0.75 to 2, top to 1)
        val note = if (key == Catalogue.DEADLIFT) S.t("ech_approche_charge_dl") + " " + S.t("ech_approche_charge_repos") else S.t("ech_approche_charge_repos")
        return steps.map { (pct, reps) ->
            val load = plateRound(targetWeight * pct)
            S.f("ech_approche_charge", fmtLoad(load), reps, Math.round(pct * 100))
        } + note
    }

    /**
     * L'échauffement d'une séance ordinaire, depuis le jour du programme : la famille
     * du jour décide de la mobilité et de l'activation (ou le mouvement principal,
     * s'il est un des cinq de référence), et les séries d'approche montent vers la
     * charge de travail du mouvement le plus lourd du jour, pas vers un record.
     */
    fun forDay(day: ProgramDay, exercises: Map<Long, Exercise>): List<WarmupPhase> {
        if (day.items.isEmpty()) return emptyList()
        val family = Remedy.familyOfDay(day, exercises) ?: Family.OTHER
        val main = day.items.filter { it.percentOneRm != null }.maxByOrNull { it.effectivePercent ?: 0.0 } ?: day.items.first()
        val key = main.exerciseKey
        val f = family.name.lowercase()
        val lift = key?.takeIf { Lifts.isKeyLift(it) && it != Catalogue.PULL_UPS }
        val mob = lift?.let { l -> (1..4).map { S.t("ech_mobilite_${l}_$it") } } ?: (1..4).map { S.t("ech_mobilite_${f}_$it") }
        val act = lift?.let { l -> (1..2).map { S.t("ech_activation_${l}_$it") } } ?: (1..2).map { S.t("ech_activation_${f}_$it") }
        // L'activation d'un mouvement de référence fait déjà la barre à vide.
        val approach = dayApproach(main, exercises[main.exerciseId], emptyBar = lift == null)
        return listOf(
            WarmupPhase(S.t("ech_temperature"), 5, listOf(S.t("ech_temperature_1"))),
            WarmupPhase(S.t("ech_mobilite"), 4, mob),
            WarmupPhase(S.t("ech_activation"), 3, act),
            WarmupPhase(S.f("ech_approche_sur", main.exerciseName), 2 * approach.size, approach, S.t("ech_approche_seance_note"))
        )
    }

    /**
     * Les séries d'approche d'une séance, en fractions de la charge de travail :
     * plus la ligne est lourde, plus il faut de marches. Une ligne à charge libre ou
     * au poids du corps s'approche par deux séries courtes du mouvement lui-même.
     */
    fun dayApproach(main: ProgramItem, exercise: Exercise?, emptyBar: Boolean = true): List<String> {
        val work = main.resolvedWeight
        val percent = main.effectivePercent
        if (work == null || work <= 0.0 || percent == null) {
            val reps = maxOf(3, main.effectiveReps / 2)
            val load = if (exercise?.equipment == Equipment.CORPS) S.t("poids_du_corps_2") else S.t("charge_legere")
            return listOf(S.f("ech_approche_libre", 1, reps, load), S.f("ech_approche_libre", 1, reps, load))
        }
        val steps = when {
            percent >= 80 -> listOf(0.5 to 5, 0.7 to 3, 0.85 to 1)
            percent >= 70 -> listOf(0.5 to 5, 0.75 to 3)
            else -> listOf(0.6 to 5)
        }
        val barbell = exercise?.equipment == Equipment.BARRE
        val out = mutableListOf<String>()
        if (barbell && emptyBar) out += S.t("ech_approche_barre_vide")
        for ((pct, reps) in steps) {
            val load = plateRound(work * pct)
            // Une marche plus légère que la barre à vide n'apprend rien.
            if (barbell && load <= 20.0) continue
            out += S.f("ech_approche_seance", fmtLoad(load), reps, Math.round(pct * 100))
        }
        return out
    }

    /** Ce qu'il faut éviter, en info-bulle. */
    fun avoid(): String = (1..4).joinToString("\n\n") { "· " + S.t("ech_eviter_$it") }

    fun totalMinutes(phases: List<WarmupPhase>): Int = phases.sumOf { it.minutes }
}
