package com.fonte.data

import com.fonte.i18n.S

/**
 * Ce qui a fait échouer une tentative de record, ou l'a arrêtée. La liste se veut
 * complète : chaque arrêt doit pouvoir s'y ranger, quel que soit l'exercice.
 */
enum class FailureType(val key: String) {
    /** Arrêt volontaire, avec de la marge : le record est passé sans aller au bout. */
    AUCUN("aucun"),
    /** Le muscle visé par l'exercice s'épuise : les dernières reps ralentissent. */
    MUSCLE_PRINCIPAL("muscle_principal"),
    /** Un muscle secondaire lâche avant le principal : bras, épaules, lombaires, gainage. */
    MAILLON_FAIBLE("maillon_faible"),
    /** Les mains s'ouvrent, la barre glisse. */
    PREHENSION("prehension"),
    /** Arrêt net à un angle précis, sans ralentissement avant. */
    BLOCAGE("blocage"),
    /** La rep n'est plus complète, en haut ou en bas. */
    AMPLITUDE("amplitude"),
    /** Élan, balancement, cambrure, rebond : la rep ne vaut plus. */
    TECHNIQUE("technique"),
    /** Respiration bloquée, rythme cardiaque, pause qui devient un repos. */
    SOUFFLE("souffle"),
    /** La commande ne suit plus : hésitation, départ raté, peur. */
    NERVEUX("nerveux"),
    /** Douleur ou gêne : arrêt de sécurité. */
    DOULEUR("douleur"),
    /** Matériel, interruption, échauffement insuffisant. */
    EXTERIEUR("exterieur");

    val label: String get() = S.t("echec_$key")
    val detail: String get() = S.t("echec_${key}_detail")

    companion object {
        fun fromKey(key: String?): FailureType? = entries.firstOrNull { it.key == key }
    }
}

enum class AttemptOutcome { BATTU, EGALE, MANQUE }

/** Un record proposé d'un appui : d'où il vient, et ce qu'il faut dépasser. */
data class PrCandidate(
    val exerciseId: Long,
    val exerciseName: String,
    val reps: Int,
    val weight: Double,
    val source: Source
) {
    enum class Source { OBJECTIF, TENTATIVE, SERIE }

    val label: String get() = PrAttempt.setLabel(weight, reps)
    val sourceLabel: String
        get() = when (source) {
            Source.OBJECTIF -> S.t("d_apres_ton_objectif")
            Source.TENTATIVE -> S.t("d_apres_ta_derniere_tentative")
            Source.SERIE -> S.t("d_apres_ta_meilleure_serie_2")
        }
}

/** Une tentative de record : ce qu'on visait, ce qu'on a fait, ce qui a arrêté. */
data class PrAttempt(
    val id: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val day: String,
    val performedAt: Long,
    val targetReps: Int,
    val targetWeight: Double,
    val resultReps: Int,
    val resultWeight: Double,
    val failure: FailureType?,
    val note: String? = null
) {
    val outcome: AttemptOutcome get() = outcomeOf(targetReps, targetWeight, resultReps, resultWeight)

    val targetLabel: String get() = setLabel(targetWeight, targetReps)
    val resultLabel: String get() = setLabel(resultWeight, resultReps)

    companion object {
        /** Battu si la série fait au moins autant à au moins aussi lourd, et plus sur l'un des deux. */
        fun outcomeOf(targetReps: Int, targetWeight: Double, resultReps: Int, resultWeight: Double): AttemptOutcome = when {
            resultWeight < targetWeight || resultReps < targetReps -> AttemptOutcome.MANQUE
            resultReps > targetReps || resultWeight > targetWeight -> AttemptOutcome.BATTU
            else -> AttemptOutcome.EGALE
        }

        fun setLabel(weight: Double, reps: Int): String = "${fmtLoad(weight)} × $reps"
    }
}

val AttemptOutcome.label: String
    get() = when (this) {
        AttemptOutcome.BATTU -> S.t("record_battu")
        AttemptOutcome.EGALE -> S.t("record_egale")
        AttemptOutcome.MANQUE -> S.t("record_manque")
    }
