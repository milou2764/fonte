package com.fonte.data

import com.fonte.ui.ChartPoint

/** Ce que suit la courbe d'un objectif. */
enum class GoalMetric {
    /** Les meilleures répétitions d'une séance, à la charge visée ou plus. */
    REPS,
    /** Le 1RM estimé d'une séance, marge comprise. */
    FORCE
}

/** La courbe d'un objectif : un point par séance, et la ligne à atteindre. */
data class GoalCurve(val metric: GoalMetric, val points: List<ChartPoint>, val target: Double)

/**
 * La progression vers un objectif, séance après séance. Un objectif en répétitions
 * (« poids du corps × 20 », « 12 répétitions ») se suit en répétitions : la meilleure
 * série de chaque séance à la charge visée ou plus. Un objectif en charge
 * (« 100 kg × 5 », « 220 kg ») se suit en 1RM estimé, comparé à celui que
 * représente l'objectif : c'est la seule mesure qui relie une série de 8 à 80 kg
 * et un objectif de 100 kg × 5.
 */
object GoalCurves {
    fun metricOf(goal: ExerciseGoal): GoalMetric =
        if (goal.targetReps != null && (goal.targetWeight == null || goal.targetWeight <= 0.0)) GoalMetric.REPS
        else GoalMetric.FORCE

    /**
     * [estimate] : le 1RM estimé d'une série, exprimé comme la charge (le lest au poids
     * du corps), celui de toute l'app. Null sans au moins deux séances à tracer.
     */
    fun build(goal: ExerciseGoal, sets: List<SetEntry>, estimate: (SetEntry) -> Double): GoalCurve? {
        val metric = metricOf(goal)
        val byDay = sets.groupBy { it.day }
        val points = when (metric) {
            GoalMetric.REPS -> {
                val minWeight = goal.targetWeight ?: Double.NEGATIVE_INFINITY
                byDay.mapNotNull { (day, daySets) ->
                    daySets.filter { it.weight >= minWeight }.maxOfOrNull { it.reps }?.let { ChartPoint(day, it.toDouble()) }
                }
            }
            GoalMetric.FORCE -> byDay.mapNotNull { (day, daySets) ->
                daySets.filter { it.repsToFailure <= EPLEY_MAX_REPS }.maxOfOrNull(estimate)?.let { ChartPoint(day, it) }
            }
        }.sortedBy { it.day }
        if (points.size < 2) return null
        val target = when (metric) {
            GoalMetric.REPS -> goal.targetReps!!.toDouble()
            GoalMetric.FORCE -> estimate(
                SetEntry(0, 0, goal.exerciseId, goal.exerciseName, goal.targetReps ?: 1, goal.targetWeight ?: 0.0, 0, 0)
            )
        }
        return GoalCurve(metric, points, target)
    }
}
