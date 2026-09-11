package com.fonte.data

/**
 * Tableau de Prilepin : pour une intensité donnée (en % du 1RM), combien de
 * répétitions par série, et combien au total dans la séance, pour progresser sans
 * s'écraser. Établi sur les haltérophiles soviétiques, il reste la référence la plus
 * simple pour juger une prescription de force.
 *
 * | % 1RM   | reps / série | total optimal | fourchette |
 * | 55–69   | 3–6          | 24            | 18–30      |
 * | 70–79   | 3–6          | 18            | 12–24      |
 * | 80–89   | 2–4          | 15            | 10–20      |
 * | 90 et + | 1–2          | 7             | 4–10       |
 */
enum class PrilepinZone(
    val label: String,
    val minPercent: Double,
    /** Borne haute exclue ; la dernière zone n'a pas de plafond. */
    val maxPercent: Double,
    val repsMin: Int,
    val repsMax: Int,
    val optimalTotal: Int,
    val totalMin: Int,
    val totalMax: Int
) {
    LEGER("léger", 55.0, 70.0, 3, 6, 24, 18, 30),
    MOYEN("moyen", 70.0, 80.0, 3, 6, 18, 12, 24),
    LOURD("lourd", 80.0, 90.0, 2, 4, 15, 10, 20),
    MAXIMAL("maximal", 90.0, Double.MAX_VALUE, 1, 2, 7, 4, 10);

    /** « 80–89 % » ou « 90 % et plus ». */
    val rangeLabel: String
        get() = if (maxPercent == Double.MAX_VALUE) "${fmtWeight(minPercent)} % et plus"
        else "${fmtWeight(minPercent)}–${fmtWeight(maxPercent - 1)} %"

    val repsLabel: String get() = "$repsMin à $repsMax reps par série"
    val totalLabel: String get() = "$optimalTotal reps au total (de $totalMin à $totalMax)"
}

enum class PrilepinStatus {
    /** Dans la zone, au plus près du total optimal. */
    OPTIMAL,
    /** Dans les fourchettes, sans être au total optimal. */
    OK,
    REPS_TROP_HAUT,
    REPS_TROP_BAS,
    TOTAL_TROP_BAS,
    TOTAL_TROP_HAUT
}

/** Une prescription « séries × répétitions ». */
data class Prescription(val sets: Int, val reps: Int) {
    val total: Int get() = sets * reps
    val label: String get() = "$sets × $reps"
}

data class PrilepinVerdict(
    val zone: PrilepinZone,
    val percent: Double,
    val sets: Int,
    val reps: Int,
    val status: PrilepinStatus
) {
    val total: Int get() = sets * reps
    val good: Boolean get() = status == PrilepinStatus.OPTIMAL || status == PrilepinStatus.OK

    /** Une ligne, telle qu'elle se lit sous une prescription de programme. */
    val label: String
        get() = when (status) {
            PrilepinStatus.OPTIMAL -> "Prilepin · $total reps à ${fmtWeight(percent)} %, optimal"
            PrilepinStatus.OK -> "Prilepin · $total reps à ${fmtWeight(percent)} %, dans la zone (${zone.totalMin}–${zone.totalMax})"
            PrilepinStatus.REPS_TROP_HAUT -> "Prilepin · $reps reps par série, trop pour ${fmtWeight(percent)} % (max ${zone.repsMax})"
            PrilepinStatus.REPS_TROP_BAS -> "Prilepin · $reps rep par série, peu pour ${fmtWeight(percent)} % (min ${zone.repsMin})"
            PrilepinStatus.TOTAL_TROP_BAS -> "Prilepin · $total reps au total, peu pour ${fmtWeight(percent)} % (min ${zone.totalMin})"
            PrilepinStatus.TOTAL_TROP_HAUT -> "Prilepin · $total reps au total, trop pour ${fmtWeight(percent)} % (max ${zone.totalMax})"
        }

    /** Le conseil qui va avec, ou null quand il n'y a rien à corriger. */
    val advice: String?
        get() {
            if (good) return null
            val best = Prilepin.suggestions(percent).take(2).joinToString(" ou ") { it.label }
            return "À ${fmtWeight(percent)} % (zone ${zone.label}), Prilepin conseille ${zone.repsLabel} " +
                "et ${zone.totalLabel}. Par exemple $best."
        }
}

object Prilepin {

    /** Zone du tableau pour cette intensité, ou null sous 55 % (hors tableau). */
    fun zone(percent: Double): PrilepinZone? =
        PrilepinZone.entries.firstOrNull { percent >= it.minPercent && percent < it.maxPercent }

    /** Juge une prescription ; null si l'intensité est sous le tableau. */
    fun assess(percent: Double, sets: Int, reps: Int): PrilepinVerdict? {
        val zone = zone(percent) ?: return null
        val total = sets * reps
        val status = when {
            reps > zone.repsMax -> PrilepinStatus.REPS_TROP_HAUT
            reps < zone.repsMin -> PrilepinStatus.REPS_TROP_BAS
            total < zone.totalMin -> PrilepinStatus.TOTAL_TROP_BAS
            total > zone.totalMax -> PrilepinStatus.TOTAL_TROP_HAUT
            Math.abs(total - zone.optimalTotal) <= OPTIMAL_TOLERANCE -> PrilepinStatus.OPTIMAL
            else -> PrilepinStatus.OK
        }
        return PrilepinVerdict(zone, percent, sets, reps, status)
    }

    /**
     * Intensité d'une ligne de programme : le pourcentage prescrit, ou celui que
     * représente la masse fixe par rapport à la force de référence. Null pour une
     * charge libre ou sans référence — on ne juge pas ce qu'on ne peut pas mesurer.
     */
    fun percentOf(item: ProgramItem): Double? = when (item.loadKind) {
        LoadKind.POURCENT -> item.percentOneRm
        LoadKind.MASSE -> item.strength?.takeIf { it.weight > 0 }?.let { ref ->
            Math.round(item.weight!! / ref.weight * 1000) / 10.0
        }
        LoadKind.LIBRE -> null
    }

    fun assess(item: ProgramItem): PrilepinVerdict? =
        percentOf(item)?.let { assess(it, item.sets, item.reps) }

    /**
     * Prescriptions « séries × reps » dans la zone, les plus proches du total optimal
     * en tête, à séries égales la plus courte d'abord.
     */
    fun suggestions(percent: Double, count: Int = 3): List<Prescription> {
        val zone = zone(percent) ?: return emptyList()
        return (2..MAX_SETS).flatMap { sets -> (zone.repsMin..zone.repsMax).map { reps -> Prescription(sets, reps) } }
            .filter { it.total in zone.totalMin..zone.totalMax }
            .sortedWith(compareBy({ Math.abs(it.total - zone.optimalTotal) }, { it.sets }))
            .take(count)
    }

    /** Un jour du programme type : son nom, son intensité, sa prescription et sa récup. */
    data class TemplateDay(
        val name: String,
        val percent: Double,
        val prescription: Prescription,
        /** Plus la charge est lourde, plus il faut de temps pour la reproduire. */
        val restSeconds: Int
    )

    /**
     * Programme force en trois jours, lourd / léger / moyen : chaque jour prend la
     * prescription optimale de sa zone. Le jour léger suit le lourd pour récupérer,
     * le moyen ferme la semaine.
     */
    val FORCE_TEMPLATE: List<TemplateDay> = listOf(
        TemplateDay("Lourd", 85.0, suggestions(85.0).first(), restSeconds = 180),
        TemplateDay("Léger", 65.0, suggestions(65.0).first(), restSeconds = 90),
        TemplateDay("Moyen", 75.0, suggestions(75.0).first(), restSeconds = 120)
    )

    /** Les mouvements de force classiques, proposés d'office dans le programme type. */
    val BIG_LIFTS = listOf("Squat", "Développé couché", "Soulevé de terre", "Développé militaire")

    private const val OPTIMAL_TOLERANCE = 2
    private const val MAX_SETS = 8
}
