package com.fonte.data

import kotlin.math.roundToInt

/**
 * Les répétitions en réserve (RIR) : combien on aurait encore pu en faire à la fin
 * d'une série. L'échelle de Zourdos et al. (2016) les relie au RPE (RPE 8 = 2 en
 * réserve) ; Helms et al. (2016) en font un outil de réglage de la charge au jour
 * le jour. On les note de 0 à 4, « 4 » voulant dire « 4 ou plus » : au-delà, les
 * estimations deviennent trop imprécises pour servir.
 */
object Rir {
    const val MAX = 4
    val CHOICES: IntRange = 0..MAX

    /** La marge visée sur les compléments et les remèdes : ni l'échec, ni une promenade. */
    val ACCESSORY: IntRange = 1..3

    /** La marge visée pour suggérer une charge libre : le milieu de [ACCESSORY]. */
    const val FREE_TARGET = 2

    /** La série au max se fait « en gardant 1 à 2 en réserve » : c'est la consigne du programme. */
    val AMRAP: IntRange = 1..2

    /** Répétitions possibles à l'échec à [percent] % du 1RM : Epley à l'envers. */
    fun repsAtPercent(percent: Double): Double = 30.0 * (100.0 / percent - 1)

    /**
     * La marge qu'une ligne devrait laisser si la référence de force est juste. En %
     * du 1RM, c'est ce qu'Epley laisse après les reps prescrites, à une rep près :
     * 4 reps à 85 % en laissent environ 1. Hors %, la fourchette des compléments.
     */
    fun expected(item: ProgramItem, amrapSet: Boolean = false): IntRange {
        if (amrapSet) return AMRAP
        val percent = item.effectivePercent
        if (item.isRemedy || item.loadKind != LoadKind.POURCENT || percent == null || percent <= 0) return ACCESSORY
        val margin = (repsAtPercent(percent) - item.effectiveReps).roundToInt()
        val low = (margin - 1).coerceIn(0, MAX)
        val high = (margin + 1).coerceIn(low, MAX)
        return low..high
    }

    enum class Advice { MONTER, GARDER, BAISSER }

    /** Plus de marge qu'attendu : la charge est trop légère ; moins : trop lourde. */
    fun advice(logged: Int, expected: IntRange): Advice = when {
        logged > expected.last -> Advice.MONTER
        logged < expected.first -> Advice.BAISSER
        else -> Advice.GARDER
    }

    /** « 1 à 2 », ou « 4 et plus » quand la fourchette touche le haut de l'échelle. */
    fun rangeLabel(range: IntRange): String = when {
        range.first == range.last && range.last == MAX -> "$MAX+"
        range.first == range.last -> "${range.first}"
        else -> "${range.first}–${if (range.last == MAX) "$MAX+" else range.last}"
    }

    fun label(rir: Int): String = if (rir >= MAX) "$MAX+" else "$rir"
}
