package com.fonte.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionTest {

    @Test
    fun `Mifflin-St Jeor for a man and a woman`() {
        // 10×80 + 6,25×180 − 5×30 + 5 = 1780
        assertEquals(1780.0, Nutrition.bmrMifflin(80.0, 180.0, 30, Sex.HOMME), 0.0)
        assertEquals(1614.0, Nutrition.bmrMifflin(80.0, 180.0, 30, Sex.FEMME), 0.0)
        // Sexe inconnu : à mi-chemin des deux constantes.
        assertEquals(1697.0, Nutrition.bmrMifflin(80.0, 180.0, 30, null), 0.0)
    }

    @Test
    fun `Katch-McArdle from lean mass`() {
        // 370 + 21,6 × 68 = 1838,8
        assertEquals(1838.8, Nutrition.bmrKatchMcArdle(80.0, 15.0), 1e-9)
    }

    @Test
    fun `training cost follows the MET formula`() {
        // 5 × 3,5 × 80 / 200 = 7 kcal/min
        assertEquals(420.0, Nutrition.trainingKcal(80.0, 60), 1e-9)
        assertEquals(0.0, Nutrition.trainingKcal(80.0, 0), 0.0)
    }

    @Test
    fun `daily delta for a percent of body weight per week`() {
        // 80 kg × −0,5 % = −0,4 kg/sem × 7700 / 7 = −440 kcal/j
        assertEquals(-440.0, Nutrition.dailyDelta(80.0, -0.5), 1e-9)
        assertEquals(220.0, Nutrition.dailyDelta(80.0, 0.25), 1e-9)
    }

    @Test
    fun `macros use more protein in a deficit and keep a fat floor`() {
        val bulk = Nutrition.macros(3000, 80.0, deficit = false)
        assertEquals(144.0, bulk.protein, 0.0)                   // 1,8 g/kg
        assertEquals(83.3, bulk.fat, 0.05)                       // 25 % de 3000 / 9
        assertEquals((3000 - 144 * 4 - 83.3 * 9) / 4, bulk.carbs, 0.2)

        val cut = Nutrition.macros(1600, 80.0, deficit = true)
        assertEquals(176.0, cut.protein, 0.0)                    // 2,2 g/kg
        assertEquals(48.0, cut.fat, 0.05)                        // plancher 0,6 g/kg > 25 %
        assertTrue(cut.carbs >= 0)
    }

    private fun estimate(
        pct: Double = 0.0,
        custom: Int? = null,
        goalWeight: Double? = null,
        bodyFat: Double? = null,
        activity: ActivityLevel = ActivityLevel.DEBOUT,
        minutes: Int = 180
    ) = Nutrition.estimate(
        weightKg = 80.0, heightCm = 180.0, age = 30, sex = Sex.HOMME, bodyFatPct = bodyFat,
        activity = activity, trainingMinutesPerWeek = minutes,
        pctPerWeek = pct, customDelta = custom, goalWeightKg = goalWeight
    )

    @Test
    fun `maintenance adds activity and training on top of the BMR`() {
        val e = estimate()
        assertEquals("Mifflin-St Jeor", e.bmrMethod)
        assertEquals(1780, e.bmr)
        assertEquals(2492, e.baseKcal)                 // × 1,4
        assertEquals(180, e.trainingKcalPerDay)        // 7 kcal/min × 180 min / 7 jours
        assertEquals(2672, e.maintenance)
        assertEquals(2672, e.target)
        assertEquals(0, e.delta)
        assertFalse(e.deficit)
        assertNull(e.weeksToGoal)
    }

    @Test
    fun `body fat switches to Katch-McArdle`() {
        assertEquals("Katch-McArdle", estimate(bodyFat = 15.0).bmrMethod)
        assertEquals(1839, estimate(bodyFat = 15.0).bmr)
    }

    @Test
    fun `a slow cut with a goal weight gives a target, macros and an arrival`() {
        val e = estimate(pct = -0.5, goalWeight = 76.0)
        assertEquals(-440, e.requestedDelta)
        assertEquals(2232, e.target)
        assertTrue(e.deficit)
        assertFalse(e.floored)
        assertEquals(-0.4, e.expectedKgPerWeek, 1e-9)
        assertEquals(10, e.weeksToGoal)                // 4 kg à 0,4 kg/sem
        assertEquals(176.0, e.macros.protein, 0.0)
        assertEquals(2.2, e.proteinPerKg, 1e-9)
    }

    @Test
    fun `a custom delta overrides the preset rate`() {
        val e = estimate(pct = -1.0, custom = -200)
        assertEquals(-200, e.requestedDelta)
        assertEquals(2472, e.target)
    }

    @Test
    fun `an extreme deficit is floored and says so`() {
        val e = estimate(custom = -2000)
        assertTrue(e.floored)
        assertEquals(2004, e.target)                   // 75 % de 2672, au-dessus du BMR 1780
        assertTrue(e.target >= e.bmr)
    }

    @Test
    fun `weeks to goal only when the goal lies in the direction of the change`() {
        assertNull(estimate(pct = -0.5, goalWeight = 85.0).weeksToGoal)   // perdre pour peser plus : non
        assertNull(estimate(pct = 0.0, goalWeight = 76.0).weeksToGoal)    // maintien : jamais
        assertEquals(20, estimate(pct = 0.25, goalWeight = 84.0).weeksToGoal)  // +0,2 kg/sem
    }

    @Test
    fun `rate presets are grouped by goal`() {
        assertEquals(3, RatePreset.forGoal(MassGoal.PERDRE).size)
        assertEquals(3, RatePreset.forGoal(MassGoal.PRENDRE).size)
        assertEquals(0, RatePreset.forGoal(MassGoal.MAINTENIR).size)
        assertTrue(RatePreset.forGoal(MassGoal.PERDRE).all { it.pctPerWeek < 0 })
        assertTrue(RatePreset.forGoal(MassGoal.PRENDRE).all { it.pctPerWeek > 0 })
    }
}
