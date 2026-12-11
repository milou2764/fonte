package com.fonte.data

import com.fonte.i18n.S

/**
 * Une ligne de remède : soit un exercice du catalogue, soit l'exercice du record
 * lui-même à une dose sous-maximale. [reps] vaut des secondes pour les tenues.
 */
data class RemedyLine(
    val exerciseKey: String?,
    val onTarget: Boolean,
    val sets: Int,
    val reps: Int,
    val weight: Double?,
    val restSeconds: Int
)

/** Ce que le remède changerait dans un jour du programme : une ligne remplacée, ou ajoutée. */
data class RemedyChange(
    val day: ProgramDay,
    val replaced: ProgramItem?,
    val line: RemedyLine,
    val exerciseId: Long,
    val exerciseName: String
)

data class RemedyProposal(
    val failure: FailureType,
    val targetExerciseId: Long,
    val targetName: String,
    val changes: List<RemedyChange>,
    /** Pourquoi ces lignes-là, en une phrase. */
    val why: String
)

/**
 * Après une tentative de record manquée, ce qu'il faut mettre dans le programme
 * pour la prochaine. Tout vise la performance sur l'exercice du record : les
 * remèdes prennent la place des compléments les moins utiles à ce record, sur les
 * jours de sa famille qui ne sont pas lourds. Deux lignes au plus, trois cycles.
 */
object Remedy {

    const val CYCLES = 3
    private const val HEAVY_PERCENT = 85.0

    /** Les causes pour lesquelles un remède existe. */
    fun applies(failure: FailureType?): Boolean = failure != null && failure !in setOf(
        FailureType.AUCUN, FailureType.EXTERIEUR, FailureType.DOULEUR
    )

    /**
     * Les lignes remèdes pour une cause, une famille et un record. Un record de
     * répétitions se travaille en fractions de la cible ; un record de charge en
     * fractions de la charge.
     */
    fun lines(failure: FailureType, family: Warmup.Family, targetReps: Int, targetWeight: Double, repsRecord: Boolean, key: String? = null): List<RemedyLine> {
        fun target(fraction: Double, sets: Int, reps: Int, rest: Int = 120): RemedyLine =
            if (repsRecord) RemedyLine(null, true, sets, maxOf(3, Math.round(targetReps * fraction).toInt()), targetWeight.takeIf { it > 0 }, rest)
            else RemedyLine(null, true, sets, reps, plateRound(targetWeight * fraction), rest)
        fun ex(key: String, sets: Int, reps: Int, rest: Int = 90) = RemedyLine(key, false, sets, reps, null, rest)

        val hang = ex(Catalogue.DEAD_HANG, 3, 30, rest = 90)
        val plank = ex(Catalogue.PLANK, 3, 40, rest = 60)

        // Les mouvements de référence ont leurs remèdes propres ; le reste suit la famille.
        val specific: List<RemedyLine>? = when (key) {
            Catalogue.BENCH_PRESS -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL -> listOf(target(0.75, 5, 5), ex(Catalogue.DUMBBELL_BENCH_PRESS, 3, 10))
                FailureType.MAILLON_FAIBLE -> listOf(ex(Catalogue.CLOSE_GRIP_BENCH_PRESS, 3, 8, rest = 120), ex(Catalogue.OVERHEAD_PRESS, 3, 8, rest = 120))
                FailureType.PREHENSION -> listOf(ex(Catalogue.CLOSE_GRIP_BENCH_PRESS, 3, 8, rest = 120), hang)
                FailureType.BLOCAGE -> listOf(ex(Catalogue.PAUSED_BENCH_PRESS, 4, 3, rest = 150), ex(Catalogue.CLOSE_GRIP_BENCH_PRESS, 3, 6, rest = 120))
                FailureType.AMPLITUDE -> listOf(ex(Catalogue.PAUSED_BENCH_PRESS, 4, 4, rest = 150), ex(Catalogue.DUMBBELL_BENCH_PRESS, 3, 10))
                FailureType.TECHNIQUE -> listOf(ex(Catalogue.PAUSED_BENCH_PRESS, 3, 5, rest = 120), plank)
                FailureType.SOUFFLE -> listOf(target(0.65, 3, 8, rest = 60))
                FailureType.NERVEUX -> listOf(target(0.9, 2, 2, rest = 180))
                else -> emptyList()
            }
            Catalogue.SQUAT -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL -> listOf(target(0.75, 5, 5, rest = 150), ex(Catalogue.LEG_PRESS, 3, 10))
                FailureType.MAILLON_FAIBLE -> listOf(ex(Catalogue.ROMANIAN_DEADLIFT, 3, 8, rest = 120), plank)
                FailureType.PREHENSION -> listOf(ex(Catalogue.PAUSED_SQUAT, 3, 3, rest = 150), plank)
                FailureType.BLOCAGE -> listOf(ex(Catalogue.PAUSED_SQUAT, 4, 3, rest = 150), ex(Catalogue.LEG_PRESS, 3, 8))
                FailureType.AMPLITUDE -> listOf(ex(Catalogue.PAUSED_SQUAT, 4, 4, rest = 150), ex(Catalogue.LUNGES, 3, 8))
                FailureType.TECHNIQUE -> listOf(ex(Catalogue.PAUSED_SQUAT, 3, 5, rest = 150), ex(Catalogue.HIP_THRUST, 3, 8))
                FailureType.SOUFFLE -> listOf(target(0.65, 3, 8, rest = 60))
                FailureType.NERVEUX -> listOf(target(0.9, 2, 2, rest = 180))
                else -> emptyList()
            }
            Catalogue.DEADLIFT -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL -> listOf(target(0.7, 4, 4, rest = 150), ex(Catalogue.ROMANIAN_DEADLIFT, 3, 8, rest = 120))
                FailureType.MAILLON_FAIBLE -> listOf(ex(Catalogue.ROMANIAN_DEADLIFT, 3, 8, rest = 120), plank)
                FailureType.PREHENSION -> listOf(hang, ex(Catalogue.DUMBBELL_ROW, 3, 8))
                FailureType.BLOCAGE -> listOf(ex(Catalogue.PAUSED_DEADLIFT, 4, 3, rest = 150), ex(Catalogue.RACK_PULL, 3, 3, rest = 150))
                FailureType.AMPLITUDE -> listOf(ex(Catalogue.RACK_PULL, 3, 3, rest = 150), ex(Catalogue.HIP_THRUST, 3, 8))
                FailureType.TECHNIQUE -> listOf(ex(Catalogue.PAUSED_DEADLIFT, 3, 3, rest = 150), plank)
                FailureType.SOUFFLE -> listOf(target(0.6, 3, 5, rest = 90))
                FailureType.NERVEUX -> listOf(target(0.85, 2, 1, rest = 180))
                else -> emptyList()
            }
            Catalogue.PUSH_UPS -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL -> listOf(target(0.6, 5, 5), ex(Catalogue.DUMBBELL_BENCH_PRESS, 3, 10))
                FailureType.MAILLON_FAIBLE -> listOf(plank, ex(Catalogue.TRICEPS_PUSHDOWN, 3, 12))
                FailureType.PREHENSION -> listOf(ex(Catalogue.PAUSED_PUSH_UP, 3, 5), plank)
                FailureType.BLOCAGE -> listOf(ex(Catalogue.PAUSED_PUSH_UP, 4, 5), ex(Catalogue.CLOSE_GRIP_BENCH_PRESS, 3, 8, rest = 120))
                FailureType.AMPLITUDE -> listOf(ex(Catalogue.PAUSED_PUSH_UP, 4, 5), ex(Catalogue.DUMBBELL_BENCH_PRESS, 3, 10))
                FailureType.TECHNIQUE -> listOf(plank, ex(Catalogue.PAUSED_PUSH_UP, 3, 5))
                FailureType.SOUFFLE -> listOf(target(0.7, 3, 8, rest = 60))
                FailureType.NERVEUX -> listOf(target(0.85, 2, 2, rest = 180))
                else -> emptyList()
            }
            else -> null
        }
        if (specific != null) return specific
        return when (family) {
            Warmup.Family.PULL -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL -> listOf(target(0.6, 5, 5), ex(Catalogue.LAT_PULLDOWN, 3, 10))
                FailureType.MAILLON_FAIBLE -> listOf(ex(Catalogue.BARBELL_CURL, 3, 10), ex(Catalogue.DUMBBELL_ROW, 3, 8))
                FailureType.PREHENSION -> listOf(hang, ex(Catalogue.DUMBBELL_ROW, 3, 8))
                FailureType.BLOCAGE -> listOf(ex(Catalogue.PAUSED_PULL_UP, 4, 4, rest = 150), ex(Catalogue.NEGATIVE_PULL_UP, 3, 4, rest = 120))
                FailureType.AMPLITUDE -> listOf(ex(Catalogue.PAUSED_PULL_UP, 4, 4, rest = 150), ex(Catalogue.SEATED_ROW, 3, 10))
                FailureType.TECHNIQUE -> listOf(plank, ex(Catalogue.LEG_RAISE, 3, 10))
                FailureType.SOUFFLE -> listOf(target(0.7, 3, 8, rest = 60))
                FailureType.NERVEUX -> listOf(target(0.85, 2, 2, rest = 180))
                else -> emptyList()
            }
            Warmup.Family.PUSH -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL -> listOf(target(0.75, 5, 5), ex(Catalogue.DUMBBELL_BENCH_PRESS, 3, 10))
                FailureType.MAILLON_FAIBLE -> listOf(ex(Catalogue.CLOSE_GRIP_BENCH_PRESS, 3, 8, rest = 120), ex(Catalogue.LATERAL_RAISE, 3, 12))
                FailureType.PREHENSION -> listOf(hang, ex(Catalogue.DUMBBELL_BENCH_PRESS, 3, 8))
                FailureType.BLOCAGE -> listOf(ex(Catalogue.PAUSED_BENCH_PRESS, 4, 3, rest = 150), ex(Catalogue.CLOSE_GRIP_BENCH_PRESS, 3, 6, rest = 120))
                FailureType.AMPLITUDE -> listOf(ex(Catalogue.PAUSED_BENCH_PRESS, 4, 4, rest = 150), ex(Catalogue.DUMBBELL_BENCH_PRESS, 3, 10))
                FailureType.TECHNIQUE -> listOf(ex(Catalogue.PAUSED_BENCH_PRESS, 3, 5, rest = 120), plank)
                FailureType.SOUFFLE -> listOf(target(0.65, 3, 8, rest = 60))
                FailureType.NERVEUX -> listOf(target(0.9, 2, 2, rest = 180))
                else -> emptyList()
            }
            Warmup.Family.LEGS -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL -> listOf(target(0.75, 5, 5, rest = 150), ex(Catalogue.LEG_PRESS, 3, 10))
                FailureType.MAILLON_FAIBLE -> listOf(ex(Catalogue.ROMANIAN_DEADLIFT, 3, 8, rest = 120), plank)
                FailureType.PREHENSION -> listOf(hang, ex(Catalogue.DUMBBELL_ROW, 3, 8))
                FailureType.BLOCAGE -> listOf(target(0.75, 4, 3, rest = 150), ex(Catalogue.LEG_PRESS, 3, 8))
                FailureType.AMPLITUDE -> listOf(target(0.65, 4, 5, rest = 120), ex(Catalogue.LUNGES, 3, 8))
                FailureType.TECHNIQUE -> listOf(plank, ex(Catalogue.HIP_THRUST, 3, 8))
                FailureType.SOUFFLE -> listOf(target(0.65, 3, 8, rest = 60))
                FailureType.NERVEUX -> listOf(target(0.9, 2, 2, rest = 180))
                else -> emptyList()
            }
            Warmup.Family.OTHER -> when (failure) {
                FailureType.MUSCLE_PRINCIPAL, FailureType.BLOCAGE, FailureType.AMPLITUDE -> listOf(target(0.7, 4, 5))
                FailureType.MAILLON_FAIBLE, FailureType.TECHNIQUE -> listOf(plank)
                FailureType.PREHENSION -> listOf(hang)
                FailureType.SOUFFLE -> listOf(target(0.65, 3, 8, rest = 60))
                FailureType.NERVEUX -> listOf(target(0.9, 2, 2, rest = 180))
                else -> emptyList()
            }
        }
    }

    /** La famille d'un jour : celle de la majorité de ses lignes. */
    fun familyOfDay(day: ProgramDay, exercises: Map<Long, Exercise>): Warmup.Family? =
        day.items.map { Warmup.familyOf(it.exerciseKey, exercises[it.exerciseId]?.muscle) }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    fun isHeavy(day: ProgramDay): Boolean = day.items.any { (it.percentOneRm ?: 0.0) >= HEAVY_PERCENT }

    /**
     * Pertinence d'une ligne pour le record : l'exercice visé et les remèdes ne se
     * remplacent jamais ; ses compléments directs non plus ; le reste de la famille
     * avant les lignes d'un autre muscle.
     */
    fun relevance(item: ProgramItem, targetId: Long, targetKey: String?, family: Warmup.Family, exercises: Map<Long, Exercise>): Int = when {
        item.exerciseId == targetId -> 10
        item.isRemedy -> 8
        targetKey != null && item.exerciseKey != null && item.exerciseKey in Coach.COMPLEMENTS[targetKey].orEmpty() -> 5
        Warmup.familyOf(item.exerciseKey, exercises[item.exerciseId]?.muscle) == family -> 3
        else -> 1
    }

    /**
     * La proposition pour un programme : jusqu'à deux jours de la famille du record,
     * les non lourds d'abord ; sur chacun une ligne, qui remplace la ligne la moins
     * pertinente si elle vaut moins qu'un complément direct, sinon s'ajoute.
     */
    fun propose(
        program: Program,
        target: Exercise,
        failure: FailureType,
        targetReps: Int,
        targetWeight: Double,
        exercises: Map<Long, Exercise>,
        exerciseIdByKey: (String) -> Long?
    ): RemedyProposal? {
        if (!applies(failure)) return null
        val family = Warmup.familyOf(target.key, target.muscle)
        val repsRecord = targetReps >= 6 && (target.equipment == Equipment.CORPS || targetWeight <= 0.0)
        val lines = lines(failure, family, targetReps, targetWeight, repsRecord, target.key)
        if (lines.isEmpty()) return null

        val familyDays = program.days.filter { familyOfDay(it, exercises) == family }
        // Sans jour de la famille, les remèdes s'ajoutent aux jours non lourds les plus
        // courts : le record vaut d'y mettre dix minutes, même si le programme l'ignore.
        val foreign = familyDays.isEmpty()
        val candidates = when {
            !foreign -> (familyDays.filter { !isHeavy(it) }.ifEmpty { familyDays }).take(2)
            else -> program.days.filter { !isHeavy(it) }.ifEmpty { program.days }.sortedBy { it.estimatedMinutes }.take(2)
        }
        if (candidates.isEmpty()) return null

        val changes = mutableListOf<RemedyChange>()
        lines.forEachIndexed { index, line ->
            val day = candidates.getOrNull(index) ?: candidates.first()
            val exerciseId = if (line.onTarget) target.id else exerciseIdByKey(line.exerciseKey!!) ?: return@forEachIndexed
            val name = if (line.onTarget) target.name else exercises.values.firstOrNull { it.id == exerciseId }?.name ?: Catalogue.displayName(line.exerciseKey!!)
            // Déjà présent ce jour-là, hors ligne du record : rien à faire.
            if (!line.onTarget && day.items.any { it.exerciseId == exerciseId }) return@forEachIndexed
            val taken = changes.mapNotNull { it.replaced?.id }.toSet()
            val replaceable = if (foreign) null else day.items
                .filter { it.id !in taken }
                .map { it to relevance(it, target.id, target.key, family, exercises) }
                .filter { it.second < 5 }
                .sortedWith(compareBy({ it.second }, { -it.first.position }))
                .firstOrNull()?.first
            changes += RemedyChange(day, replaceable, line, exerciseId, name)
        }
        if (changes.isEmpty()) return null
        val why = S.t("remede_pourquoi_${failure.key}") + if (foreign) " " + S.t("remede_sans_jour_de_famille") else ""
        return RemedyProposal(failure, target.id, target.name, changes, why)
    }

    /** « Suspension à la barre (secondes) · 3 × 30 s · récup 1 min 30 » */
    fun lineLabel(change: RemedyChange): String {
        val timed = change.line.exerciseKey in Catalogue.TIMED
        val dose = if (timed) "${change.line.sets} × ${change.line.reps} s" else "${change.line.sets} × ${change.line.reps}"
        val load = change.line.weight?.let { " · ${fmtLoad(it)}" } ?: ""
        return "${change.exerciseName} · $dose$load · ${S.f("recup", fmtRest(change.line.restSeconds))}"
    }
}
