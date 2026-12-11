package com.fonte.data

/** Un jour de la semaine passée : ce qui a été mangé, face aux cibles. */
data class NutritionDay(val day: String, val calories: Int, val protein: Double)

/** Où tombe un jour par rapport à la cible calorique. */
enum class KcalStatus { VIDE, DESSOUS, CIBLE, DESSUS }

/**
 * La semaine en nutrition : une journée ne dit pas grand-chose, la tendance si. On
 * juge chaque jour à ± 10 % de la cible, et on ne compte pas un jour sans rien de
 * noté dans la moyenne : il n'a pas été suivi, il n'est pas à zéro.
 */
object WeekNutrition {
    const val TOLERANCE = 0.10

    fun status(calories: Int, target: Int?): KcalStatus = when {
        calories <= 0 -> KcalStatus.VIDE
        target == null || target <= 0 -> KcalStatus.CIBLE
        calories < target * (1 - TOLERANCE) -> KcalStatus.DESSOUS
        calories > target * (1 + TOLERANCE) -> KcalStatus.DESSUS
        else -> KcalStatus.CIBLE
    }

    /** La moyenne des jours suivis, ou null si aucun ne l'a été. */
    fun average(days: List<NutritionDay>): Int? =
        days.filter { it.calories > 0 }.takeIf { it.isNotEmpty() }?.let { tracked -> tracked.sumOf { it.calories } / tracked.size }

    /** Les jours où les protéines ont atteint la cible. */
    fun proteinDays(days: List<NutritionDay>, target: Double?): Int =
        if (target == null || target <= 0) 0 else days.count { it.protein >= target }
}
