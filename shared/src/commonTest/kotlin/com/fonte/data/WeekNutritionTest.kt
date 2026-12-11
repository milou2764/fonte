package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeekNutritionTest {
    @Test
    fun `a day is judged within 10 percent of the target`() {
        assertEquals(KcalStatus.CIBLE, WeekNutrition.status(2800, 3000))
        assertEquals(KcalStatus.DESSOUS, WeekNutrition.status(2600, 3000))
        assertEquals(KcalStatus.DESSUS, WeekNutrition.status(3400, 3000))
        assertEquals(KcalStatus.VIDE, WeekNutrition.status(0, 3000))
    }

    @Test
    fun `untracked days stay out of the average`() {
        val days = listOf(NutritionDay("a", 3000, 190.0), NutritionDay("b", 0, 0.0), NutritionDay("c", 2000, 120.0))
        assertEquals(2500, WeekNutrition.average(days))
        assertEquals(1, WeekNutrition.proteinDays(days, 188.0))
        assertNull(WeekNutrition.average(listOf(NutritionDay("a", 0, 0.0))))
    }
}
