package com.fonte.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalsAndMealsTest {

    private fun goal(
        reps: Int? = null,
        weight: Double? = null,
        achievedBy: SetEntry? = null,
        bestSet: SetEntry? = null
    ) = ExerciseGoal(
        exerciseId = 1,
        exerciseName = "Squat",
        targetReps = reps,
        targetWeight = weight,
        createdAt = 0,
        achievedBy = achievedBy,
        bestSet = bestSet
    )

    @Test
    fun `goal target label covers the three shapes`() {
        assertEquals("100 kg × 5", goal(reps = 5, weight = 100.0).targetLabel)
        assertEquals("100 kg", goal(weight = 100.0).targetLabel)
        assertEquals("12 répétitions", goal(reps = 12).targetLabel)
        assertEquals("1 répétition", goal(reps = 1).targetLabel)
    }

    @Test
    fun `goal is reached only when a set achieved it`() {
        assertFalse(goal(reps = 5).reached)
        assertTrue(goal(reps = 5, achievedBy = set(1, 1, 5, 80.0)).reached)
        assertEquals(1f, goal(reps = 5, achievedBy = set(1, 1, 5, 80.0)).progress, 0f)
    }

    @Test
    fun `goal progress is bounded by the weaker half`() {
        // 90 kg × 5 vers 100 kg × 5 : charge à 90 %, reps pleines → 0,9.
        assertEquals(0.9f, goal(reps = 5, weight = 100.0, bestSet = set(1, 1, 5, 90.0)).progress, 1e-6f)
        // 100 kg × 2 vers 100 kg × 5 : charge pleine, reps à 40 % → 0,4.
        assertEquals(0.4f, goal(reps = 5, weight = 100.0, bestSet = set(1, 1, 2, 100.0)).progress, 1e-6f)
    }

    @Test
    fun `goal progress is zero without any set and never above one`() {
        assertEquals(0f, goal(reps = 5).progress, 0f)
        assertEquals(1f, goal(weight = 100.0, bestSet = set(1, 1, 1, 120.0)).progress, 0f)
    }

    @Test
    fun `goal record is equalled when attempted after the record day`() {
        assertFalse(GoalRecord("2026-01-01", "2026-01-01", 0).equalled)
        assertTrue(GoalRecord("2026-01-01", "2026-02-01", 3).equalled)
    }

    // ----------------------------------------------------------------- VAMEVAL

    private fun test(stage: Double) = VamevalTest(1, "2026-01-01", 0, stage)

    @Test
    fun `vameval goal progress compares best stage to target`() {
        val goal = VamevalGoal(14.0, 0, latest = test(12.0), best = test(12.0), achievedBy = null)
        assertEquals(12f / 14f, goal.progress, 1e-6f)
        assertEquals("palier 14 · 14,5 km/h", goal.targetLabel)
    }

    @Test
    fun `vameval goal is full once reached and empty without a test`() {
        assertEquals(1f, VamevalGoal(14.0, 0, test(14.0), test(14.0), test(14.0)).progress, 0f)
        assertEquals(0f, VamevalGoal(14.0, 0, null, null, null).progress, 0f)
        assertEquals(0f, VamevalGoal(0.0, 0, test(3.0), test(3.0), null).progress, 0f)
    }

    // ------------------------------------------------------------------- repas

    @Test
    fun `meal entry scales nutrition by amount over reference`() {
        val entry = MealEntry(
            id = 1, mealId = 1, name = "Riz", calories = 130, protein = 2.7,
            refQuantity = 100.0, unit = MealUnit.GRAMME, amount = 250.0,
            day = "2026-01-01", consumedAt = 0
        )
        assertEquals(325.0, entry.totalCalories, 1e-9)
        assertEquals(6.75, entry.totalProtein, 1e-9)
        assertEquals("250 g", entry.amountLabel)
    }

    @Test
    fun `meal entry scales fat and carbs too, and leaves them null when unknown`() {
        val full = MealEntry(
            id = 1, mealId = 1, name = "Riz", calories = 130, protein = 2.7,
            refQuantity = 100.0, unit = MealUnit.GRAMME, amount = 200.0,
            day = "2026-01-01", consumedAt = 0, fat = 0.3, carbs = 28.0
        )
        assertEquals(0.6, full.totalFat!!, 1e-9)
        assertEquals(56.0, full.totalCarbs!!, 1e-9)
        assertEquals("260 kcal · 5,4 g prot. · 0,6 g lip. · 56 g gluc.", full.nutritionLabel)

        val partial = full.copy(fat = null, carbs = null)
        assertEquals(null, partial.totalFat)
        assertEquals(null, partial.totalCarbs)
        assertEquals("260 kcal · 5,4 g prot.", partial.nutritionLabel)
    }

    @Test
    fun `meal nutrition label rounds to one decimal and groups thousands`() {
        val meal = Meal(1, "Gros plat", 1250, 80.26, 1.0, MealUnit.UNITE, fat = 40.0, carbs = 120.55)
        assertEquals("1 250 kcal · 80,3 g prot. · 40 g lip. · 120,6 g gluc.", meal.nutritionLabel)
    }

    @Test
    fun `meal entry with a zero reference contributes nothing`() {
        val entry = MealEntry(
            id = 1, mealId = 1, name = "?", calories = 130, protein = 2.7,
            refQuantity = 0.0, unit = MealUnit.GRAMME, amount = 250.0,
            day = "2026-01-01", consumedAt = 0
        )
        assertEquals(0.0, entry.totalCalories, 0.0)
    }

    @Test
    fun `meal reference label`() {
        assertEquals("10 cl", Meal(1, "Lait", 42, 3.2, 10.0, MealUnit.CENTILITRE).refLabel)
    }

    @Test
    fun `one rm summary delta compares latest to previous`() {
        val a = OneRm(1, 1, "Squat", "2026-01-01", 0, 100.0, false)
        val b = OneRm(2, 1, "Squat", "2026-02-01", 0, 105.0, true)
        assertEquals(5.0, OneRmSummary(1, "Squat", b, a, 2).delta!!, 0.0)
        assertEquals(null, OneRmSummary(1, "Squat", b, null, 1).delta)
    }
}
