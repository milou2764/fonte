package com.fonte.data

import com.fonte.i18n.Fr
import com.fonte.i18n.S

/**
 * Les cinq mouvements sur lesquels le parcours record est précis : critères d'une
 * rep valable, causes d'échec décrites pour ce mouvement, échauffement et remèdes
 * propres. Pour les autres exercices, le parcours reste générique par famille.
 */
object Lifts {

    val KEY_LIFTS: List<String> = listOf(
        Catalogue.PULL_UPS, Catalogue.BENCH_PRESS, Catalogue.SQUAT, Catalogue.DEADLIFT, Catalogue.PUSH_UPS
    )

    fun isKeyLift(key: String?): Boolean = key != null && key in KEY_LIFTS

    /** Les critères d'une rep valable, tels qu'ils s'affichent avant l'essai. */
    fun criteria(key: String?): List<String> {
        val lift = key?.takeIf { isKeyLift(it) } ?: "generic"
        return (1..6).mapNotNull { i -> S.t("crit_${lift}_$i").takeIf { Fr.strings.containsKey("crit_${lift}_$i") } }
    }

    /** Le détail d'une cause d'échec, écrit pour le mouvement quand on le connaît. */
    fun failureDetail(type: FailureType, key: String?): String {
        val specific = "echec_${type.key}_${key}_detail"
        return if (key != null && Fr.strings.containsKey(specific)) S.t(specific) else type.detail
    }

    /** La dernière marche des séries d'approche d'un record de charge, en fraction de la cible. */
    fun approachTop(key: String?): Double = if (key == Catalogue.DEADLIFT) 0.85 else 0.9
}
