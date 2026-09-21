package com.fonte.data

import kotlinx.datetime.LocalDate

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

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

class ObservationTest {
    private val d0 = LocalDate(2026, 9, 1)
    private fun day(i: Int) = d0.plusDays(i.toLong())

    @Test
    fun `trend needs three weigh-ins over at least a week`() {
        assertNull(Nutrition.trendKgPerDay(listOf(day(0) to 80.0, day(10) to 79.0)))
        assertNull(Nutrition.trendKgPerDay(listOf(day(0) to 80.0, day(2) to 79.8, day(4) to 79.6)))
        // −1 kg en 10 jours, en ligne droite.
        val slope = Nutrition.trendKgPerDay(listOf(day(0) to 80.0, day(5) to 79.5, day(10) to 79.0))!!
        assertEquals(-0.1, slope, 1e-9)
    }

    @Test
    fun `observed maintenance is intake corrected by the weight trend`() {
        // 21 jours à 2 200 kcal, poids qui baisse de 0,3 kg/sem → on dépense ~2 530.
        val intake = (0 until 21).associate { day(it) to 2200.0 }
        val weights = (0 until 21 step 3).map { day(it) to 80.0 - 0.3 / 7 * it }
        val o = Nutrition.observe(intake, weights, d0, day(20))!!
        assertEquals(21, o.loggedDays)
        assertEquals(2200, o.avgIntake)
        assertEquals(-0.3, o.trendKgPerWeek, 0.011)
        assertEquals(2530.0, o.maintenance.toDouble(), 5.0)
        assertTrue(o.reliable)
        assertNull(o.caveat)
    }

    @Test
    fun `too few logged days is not reliable but still shown`() {
        val intake = (0 until 5).associate { day(it) to 2200.0 }
        val weights = (0 until 21 step 3).map { day(it) to 80.0 }
        val o = Nutrition.observe(intake, weights, d0, day(20))!!
        assertFalse(o.reliable)
        assertTrue(o.caveat!!.contains("10 jours"))
    }

    @Test
    fun `too few weigh-ins is not reliable`() {
        val intake = (0 until 21).associate { day(it) to 2200.0 }
        val o = Nutrition.observe(intake, listOf(day(0) to 80.0, day(20) to 79.0), d0, day(20))!!
        assertFalse(o.reliable)
        assertTrue(o.caveat!!.contains("pesées"))
    }

    @Test
    fun `no data at all gives no observation`() {
        assertNull(Nutrition.observe(emptyMap(), listOf(day(0) to 80.0), d0, day(20)))
        assertNull(Nutrition.observe(mapOf(day(0) to 2000.0), emptyList(), d0, day(20)))
    }

    @Test
    fun `a check-in leaves the target alone when the scale follows the plan`() {
        val weights = (0 until 14 step 2).map { day(it) to 80.0 - 0.5 / 7 * it }   // −0,5 kg/sem
        val c = Nutrition.checkin(weights, expectedKgPerWeek = -0.5, currentTarget = 2200, from = d0, to = day(13))!!
        assertFalse(c.adjust)
        assertEquals(2200, c.newTarget)
    }

    @Test
    fun `a check-in cuts calories when the scale is too slow, capped at 150`() {
        val weights = (0 until 14 step 2).map { day(it) to 80.0 - 0.1 / 7 * it }   // −0,1 au lieu de −0,5
        val c = Nutrition.checkin(weights, expectedKgPerWeek = -0.5, currentTarget = 2200, from = d0, to = day(13))!!
        assertTrue(c.adjust)
        assertEquals(-150, c.suggestedDelta)      // écart brut ≈ −440, borné
        assertEquals(2050, c.newTarget)
    }

    @Test
    fun `a check-in adds calories when losing too fast`() {
        val weights = (0 until 14 step 2).map { day(it) to 80.0 - 0.6 / 7 * it }   // −0,6 au lieu de −0,5
        val c = Nutrition.checkin(weights, expectedKgPerWeek = -0.5, currentTarget = 2200, from = d0, to = day(13))!!
        assertEquals(110, c.suggestedDelta)       // 0,1 × 7700 / 7 = 110
        assertEquals(2310, c.newTarget)
    }

    @Test
    fun `a check-in without enough weigh-ins asks for more`() {
        val c = Nutrition.checkin(listOf(day(0) to 80.0), expectedKgPerWeek = -0.5, currentTarget = 2200, from = d0, to = day(13))!!
        assertFalse(c.adjust)
        assertTrue(c.message.contains("pèse-toi"))
    }
}

class MacroSplitTest {
    @Test
    fun `every split sums to 100 percent and one is recommended per goal`() {
        for (s in MacroSplit.entries) assertEquals(100, s.proteinPct + s.fatPct + s.carbsPct, s.name)
        assertEquals(MacroSplit.PROTEINEE, MacroSplit.recommendedFor(MassGoal.PERDRE))
        assertEquals(MacroSplit.EQUILIBREE, MacroSplit.recommendedFor(MassGoal.MAINTENIR))
        assertEquals(MacroSplit.PERFORMANCE, MacroSplit.recommendedFor(MassGoal.PRENDRE))
        for (s in MacroSplit.entries) assertTrue(s.source.contains("20"))   // une année, donc une étude citée
    }

    @Test
    fun `a split gives its percentages when the floors are satisfied`() {
        // 3 000 kcal, 80 kg, prise : Performance 25/20/55 → protéines 187,5 g (> 1,8 g/kg), lipides 66,7 g (> 0,6 g/kg).
        val m = Nutrition.macrosFor(MacroSplit.PERFORMANCE, 3000, 80.0, deficit = false)
        assertEquals(187.5, m.protein, 0.0)
        assertEquals(66.7, m.fat, 0.05)
        assertEquals(25, m.proteinPct); assertEquals(20, m.fatPct); assertEquals(55, m.carbsPct)
    }

    @Test
    fun `protein and fat floors override the percentages and carbs absorb the rest`() {
        // 1 600 kcal en déficit, 80 kg : Équilibrée demanderait 100 g de protéines, le plancher 2,2 g/kg en impose 176.
        val m = Nutrition.macrosFor(MacroSplit.EQUILIBREE, 1600, 80.0, deficit = true)
        assertEquals(176.0, m.protein, 0.0)
        assertEquals(53.3, m.fat, 0.05)             // 30 % > plancher 48 g
        assertEquals((1600 - 176 * 4 - 53.3 * 9) / 4, m.carbs, 0.2)
        assertTrue(m.proteinPct > MacroSplit.EQUILIBREE.proteinPct)
    }

    @Test
    fun `low carb keeps carbs low but never negative`() {
        val m = Nutrition.macrosFor(MacroSplit.PAUVRE_EN_GLUCIDES, 2000, 80.0, deficit = true)
        assertEquals(176.0, m.protein, 0.0)         // 35 % de 2000 = 175 < plancher 176
        assertEquals(111.1, m.fat, 0.05)            // 50 %
        assertTrue(m.carbs >= 0 && m.carbs < 100)
        assertTrue(m.proteinPct + m.fatPct + m.carbsPct in 98..102)
    }
}

class GoalWeightArrivalTest {
    @Test
    fun `arrival label reads the goal, the date and what remains`() {
        val a = GoalWeightArrival(goalKg = 76.0, currentKg = 79.1, weeks = 6, date = LocalDate(2026, 10, 23))
        assertEquals(-3.1, a.remainingKg, 1e-9)
        assertEquals("76 kg vers le 23 octobre 2026 (-3,1 kg)", a.label)
        val up = GoalWeightArrival(goalKg = 84.0, currentKg = 80.0, weeks = 20, date = LocalDate(2027, 2, 8))
        assertEquals("84 kg vers le 8 février 2027 (+4 kg)", up.label)
    }
}
