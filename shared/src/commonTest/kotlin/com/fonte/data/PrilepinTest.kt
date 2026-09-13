package com.fonte.data

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class PrilepinTest {

    @Test
    fun `zones follow the table boundaries`() {
        assertNull(Prilepin.zone(50.0))
        assertEquals(PrilepinZone.LEGER, Prilepin.zone(55.0))
        assertEquals(PrilepinZone.LEGER, Prilepin.zone(69.9))
        assertEquals(PrilepinZone.MOYEN, Prilepin.zone(70.0))
        assertEquals(PrilepinZone.LOURD, Prilepin.zone(80.0))
        assertEquals(PrilepinZone.LOURD, Prilepin.zone(85.0))
        assertEquals(PrilepinZone.MAXIMAL, Prilepin.zone(90.0))
        assertEquals(PrilepinZone.MAXIMAL, Prilepin.zone(105.0))
    }

    @Test
    fun `5 x 3 at 85 percent is optimal`() {
        val verdict = Prilepin.assess(85.0, 5, 3)!!
        assertEquals(PrilepinStatus.OPTIMAL, verdict.status)
        assertTrue(verdict.good)
        assertNull(verdict.advice)
        assertEquals("Prilepin · 15 reps à 85 %, optimal", verdict.label)
    }

    @Test
    fun `within the range but away from the optimum is only ok`() {
        val verdict = Prilepin.assess(85.0, 3, 4)!!   // 12 reps, fourchette 10–20, optimum 15
        assertEquals(PrilepinStatus.OK, verdict.status)
        assertTrue(verdict.good)
    }

    @Test
    fun `too many reps per set is flagged before anything else`() {
        val verdict = Prilepin.assess(85.0, 3, 8)!!   // 8 reps à 85 % : max 4
        assertEquals(PrilepinStatus.REPS_TROP_HAUT, verdict.status)
        assertFalse(verdict.good)
        assertTrue(verdict.advice!!.contains("2 à 4 reps par série"))
        assertTrue(verdict.advice!!.contains("5 × 3"))
    }

    @Test
    fun `too few reps per set at a light intensity`() {
        assertEquals(PrilepinStatus.REPS_TROP_BAS, Prilepin.assess(60.0, 5, 2)!!.status)
    }

    @Test
    fun `total volume out of range`() {
        assertEquals(PrilepinStatus.TOTAL_TROP_BAS, Prilepin.assess(75.0, 2, 4)!!.status)   // 8 < 12
        assertEquals(PrilepinStatus.TOTAL_TROP_HAUT, Prilepin.assess(75.0, 8, 6)!!.status)  // 48 > 24
        assertEquals(PrilepinStatus.TOTAL_TROP_HAUT, Prilepin.assess(95.0, 6, 2)!!.status)  // 12 > 10
    }

    @Test
    fun `below the table there is no verdict`() {
        assertNull(Prilepin.assess(50.0, 3, 10))
    }

    @Test
    fun `suggestions sit on the optimal total, fewest sets first`() {
        assertEquals(listOf("5 × 3", "4 × 4", "7 × 2"), Prilepin.suggestions(85.0).map { it.label })
        assertEquals("3 × 6", Prilepin.suggestions(75.0).first().label)   // 18 reps
        assertEquals(7, Prilepin.suggestions(92.0).first().total)
        assertEquals(emptyList<Prescription>(), Prilepin.suggestions(40.0))
    }

    @Test
    fun `the low suggestion sits at the bottom of the zone`() {
        assertEquals(10, Prilepin.lowSuggestion(85.0)!!.total)     // 5 × 2
        assertEquals(12, Prilepin.lowSuggestion(75.0)!!.total)     // 4 × 3 ou 3 × 4 : 12 reps
        assertNull(Prilepin.lowSuggestion(40.0))
    }

    @Test
    fun `every suggestion respects its zone`() {
        for (percent in listOf(55.0, 65.0, 72.0, 80.0, 88.0, 90.0, 100.0)) {
            val zone = Prilepin.zone(percent)!!
            for (s in Prilepin.suggestions(percent, count = 10)) {
                assertTrue(s.reps in zone.repsMin..zone.repsMax)
                assertTrue(s.total in zone.totalMin..zone.totalMax)
            }
        }
    }

    @Test
    fun `a program item gives its intensity from a percent or from a fixed weight`() {
        assertEquals(85.0, Prilepin.percentOf(item(percent = 85.0))!!, 0.0)
        // 80 kg pour une référence de 100 kg → 80 %.
        assertEquals(80.0, Prilepin.percentOf(item(weight = 80.0, strength = strength(1, 100.0)))!!, 0.0)
        assertNull(Prilepin.percentOf(item(weight = 80.0)))
        assertNull(Prilepin.percentOf(item()))
    }

    @Test
    fun `assessing a program item`() {
        val line = item(sets = 5, reps = 8, percent = 85.0)
        assertEquals(PrilepinStatus.REPS_TROP_HAUT, Prilepin.assess(line)!!.status)
        assertNull(Prilepin.assess(item()))
    }

    @Test
    fun `the force template is optimal in each zone`() {
        assertEquals(3, Prilepin.FORCE_TEMPLATE.size)
        for (day in Prilepin.FORCE_TEMPLATE) {
            val verdict = Prilepin.assess(day.percent, day.prescription.sets, day.prescription.reps)!!
            assertEquals(PrilepinStatus.OPTIMAL, verdict.status, day.name)
            assertTrue(day.restSeconds >= 60, day.name)
        }
        // Plus c'est lourd, plus on récupère.
        val rests = Prilepin.FORCE_TEMPLATE.associate { it.name to it.restSeconds }
        assertTrue(rests["Lourd"]!! > rests["Moyen"]!! && rests["Moyen"]!! > rests["Léger"]!!)
    }

    @Test
    fun `zone labels`() {
        assertEquals("80–89 %", PrilepinZone.LOURD.rangeLabel)
        assertEquals("90 % et plus", PrilepinZone.MAXIMAL.rangeLabel)
        assertEquals("2 à 4 reps par série", PrilepinZone.LOURD.repsLabel)
        assertEquals("15 reps au total (de 10 à 20)", PrilepinZone.LOURD.totalLabel)
    }

    // ------------------------------------------------------------ planification

    private fun ex(id: Long, name: String, muscle: Muscle?) = Prilepin.PlanExercise(id, name, muscle)
    private val squat = ex(1, "Squat", Muscle.QUADRICEPS)
    private val bench = ex(2, "Développé couché", Muscle.PECTORAUX)
    private val deadlift = ex(3, "Soulevé de terre", Muscle.DOS)
    private val ohp = ex(4, "Développé militaire", Muscle.EPAULES)

    @Test
    fun `the deadlift counts as lower body even though it is tagged back`() {
        assertTrue(Prilepin.isLowerBody(deadlift))
        assertTrue(Prilepin.isLowerBody(squat))
        assertFalse(Prilepin.isLowerBody(bench))
    }

    @Test
    fun `the four big lifts split into lower and upper body`() {
        val (a, b) = Prilepin.splitGroups(listOf(squat, bench, deadlift, ohp))
        assertEquals("Bas du corps", a.first)
        assertEquals(listOf(squat, deadlift), a.second)
        assertEquals("Haut du corps", b.first)
        assertEquals(listOf(bench, ohp), b.second)
    }

    @Test
    fun `a plan never puts the same exercise on two consecutive days`() {
        val plan = Prilepin.plan(listOf(squat, bench, deadlift, ohp))
        assertEquals(6, plan.days.size)
        assertNull(plan.warning)
        plan.days.zipWithNext().forEach { (today, tomorrow) ->
            val overlap = today.exercises.map { it.id }.intersect(tomorrow.exercises.map { it.id }.toSet())
            assertTrue(overlap.isEmpty(), "${today.name} → ${tomorrow.name}")
        }
        // Chaque exercice passe par les trois zones, une fois chacune.
        for (e in listOf(squat, bench, deadlift, ohp)) {
            val percents = plan.days.filter { e in it.exercises }.map { it.percent }
            assertEquals(listOf(85.0, 65.0, 75.0), percents)
        }
        assertEquals("Bas du corps · lourd", plan.days[0].name)
        assertEquals("Haut du corps · lourd", plan.days[1].name)
        assertEquals("Bas du corps · léger", plan.days[2].name)
    }

    @Test
    fun `upper body only is still split by muscle`() {
        val curl = ex(5, "Curl barre", Muscle.BICEPS)
        val plan = Prilepin.plan(listOf(bench, ohp, curl))
        assertEquals(6, plan.days.size)
        assertNull(plan.warning)
        assertEquals(listOf(bench, curl), plan.days[0].exercises)   // Groupe A : pectoraux + biceps
        assertEquals(listOf(ohp), plan.days[1].exercises)           // Groupe B : épaules
        assertEquals("Groupe A · lourd", plan.days[0].name)
    }

    @Test
    fun `a single muscle cannot be alternated and says so`() {
        val incline = ex(6, "Développé incliné", Muscle.PECTORAUX)
        val plan = Prilepin.plan(listOf(bench, incline))
        assertEquals(3, plan.days.size)
        assertTrue(plan.warning!!.contains("pectoraux"))
        assertEquals(listOf(bench, incline), plan.days[0].exercises)
    }

    @Test
    fun `an empty selection gives an empty plan`() {
        assertEquals(0, Prilepin.plan(emptyList()).days.size)
    }
}
