package com.fonte.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OnboardingTest {

    private val full = Profile(
        birthDate = LocalDate.of(1996, 5, 14), sex = Sex.HOMME, heightCm = 180.0,
        activity = ActivityLevel.DEBOUT, calorieGoal = 2000, massGoal = MassGoal.PERDRE
    )

    @Test
    fun `nothing filled in gives five steps to do, profile first`() {
        val s = Onboarding.evaluate(Profile(), hasWeight = false, goalCount = 0, hasActiveProgram = false)
        assertEquals(0, s.doneCount)
        assertFalse(s.complete)
        assertEquals(OnboardingStep.PROFIL, s.next!!.step)
        assertTrue(s.next!!.hint!!.contains("date de naissance") && s.next!!.hint!!.contains("pesée"))
        assertEquals("0 étape sur 5", s.label)
        assertTrue(s.steps.first { it.step == OnboardingStep.PROGRAMME }.hint!!.contains("objectif"))
    }

    @Test
    fun `steps are read from the data, in any order`() {
        val s = Onboarding.evaluate(full.copy(calorieGoal = null, massGoal = null), hasWeight = true, goalCount = 2, hasActiveProgram = false)
        assertEquals(2, s.doneCount)
        assertEquals(OnboardingStep.PROGRAMME, s.next!!.step)
        assertEquals("2 étapes sur 5", s.label)
        assertNull(s.steps.first { it.step == OnboardingStep.PROGRAMME }.hint)
    }

    @Test
    fun `a partial profile names what is missing`() {
        val s = Onboarding.evaluate(full.copy(heightCm = null), hasWeight = true, goalCount = 0, hasActiveProgram = false)
        assertEquals("Il manque : taille.", s.steps.first().hint)
        assertTrue(s.steps.first { it.step == OnboardingStep.BESOINS }.done)   // calorieGoal déjà là
    }

    @Test
    fun `everything in place is complete`() {
        val s = Onboarding.evaluate(full, hasWeight = true, goalCount = 1, hasActiveProgram = true)
        assertTrue(s.complete)
        assertNull(s.next)
        assertEquals(5, s.doneCount)
    }
}
