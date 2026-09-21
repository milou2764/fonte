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

    /** Ce qu'il faut éviter, en info-bulle. */
    fun avoid(): String = (1..4).joinToString("\n\n") { "· " + S.t("ech_eviter_$it") }

    fun totalMinutes(phases: List<WarmupPhase>): Int = phases.sumOf { it.minutes }
}
