package com.fonte.data

/** Petits constructeurs pour écrire les tests sans répéter dix champs. */

fun set(
    id: Long,
    exerciseId: Long,
    reps: Int,
    weight: Double,
    rest: Int = 120,
    at: Long = id,
    name: String = "Exo $exerciseId"
): SetEntry = SetEntry(
    id = id,
    sessionId = 1,
    exerciseId = exerciseId,
    exerciseName = name,
    reps = reps,
    weight = weight,
    restSeconds = rest,
    performedAt = at
)

fun strength(exerciseId: Long, weight: Double, measured: Boolean = true): StrengthRef =
    StrengthRef(
        exerciseId = exerciseId,
        exerciseName = "Exo $exerciseId",
        weight = weight,
        measured = measured,
        fromSet = if (measured) null else set(99, exerciseId, 8, weight),
        at = 0
    )

fun item(
    exerciseId: Long = 1,
    sets: Int = 5,
    reps: Int = 4,
    percent: Double? = null,
    weight: Double? = null,
    strength: StrengthRef? = null
): ProgramItem = ProgramItem(
    id = 1,
    dayId = 1,
    exerciseId = exerciseId,
    exerciseName = "Exo $exerciseId",
    position = 1,
    sets = sets,
    reps = reps,
    percentOneRm = percent,
    weight = weight,
    strength = strength
)

/** Les libellés utilisent des espaces insécables ; on les normalise pour comparer. */
fun String.plain(): String = replace(' ', ' ')

/** Un exercice du planificateur nommé en français : la clé du catalogue s'en déduit, comme en base. */
fun plan(id: Long, name: String, muscle: Muscle?, repsGoal: Int? = null): Prilepin.PlanExercise =
    Prilepin.PlanExercise(id, name, muscle, repsGoal, key = Catalogue.keyForName(name))
