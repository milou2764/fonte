package com.fonte.data

/** Une séance passée sur un exercice, résumée en une ligne : « 75 kg × 6, 6, 5 · 80 kg × 3 ». */
data class HistoryDay(val day: String, val summary: String)

/**
 * Les dernières séances sur un exercice, pour savoir où l'on en était sans quitter la
 * séance. Les séries consécutives à la même charge se regroupent : on lit la charge
 * une fois, puis les reps de chaque série.
 */
object ExerciseHistory {
    const val DAYS = 3

    fun summarize(sets: List<SetEntry>, limit: Int = DAYS): List<HistoryDay> =
        sets.groupBy { it.day }
            .toList()
            .sortedByDescending { it.first }
            .take(limit)
            .map { (day, daySets) -> HistoryDay(day, line(daySets.sortedWith(compareBy({ it.performedAt }, { it.id })))) }

    /** « 75 kg × 6, 6, 5 · 80 kg × 3 » : une charge, puis les reps de ses séries. */
    fun line(sets: List<SetEntry>): String {
        val runs = mutableListOf<MutableList<SetEntry>>()
        for (set in sets) {
            val last = runs.lastOrNull()
            if (last != null && last.last().weight == set.weight) last += set else runs += mutableListOf(set)
        }
        return runs.joinToString(" · ") { run ->
            fmtLoad(run.first().weight) + " × " + run.joinToString(", ") { it.reps.toString() }
        }
    }
}
