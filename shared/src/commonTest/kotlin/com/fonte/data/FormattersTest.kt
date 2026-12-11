package com.fonte.data

import kotlin.test.assertEquals
import kotlin.test.Test

class FormattersTest {

    @Test
    fun `fmtWeight drops the decimal when the value is whole`() {
        assertEquals("60", fmtWeight(60.0))
        assertEquals("0", fmtWeight(0.0))
        assertEquals("100", fmtWeight(100.0))
    }

    @Test
    fun `fmtWeight uses a French comma for decimals and hides floating point noise`() {
        assertEquals("62,5", fmtWeight(62.5))
        assertEquals("1,25", fmtWeight(1.25))
        assertEquals("35,4", fmtWeight(114.5 - 79.1))
        assertEquals("0,1", fmtWeight(0.1 + 0.2 - 0.2))
    }

    @Test
    fun `fmtInt groups thousands with a plain space`() {
        assertEquals("2 600", fmtInt(2600))
        assertEquals("1 000 000", fmtInt(1_000_000))
        assertEquals("999", fmtInt(999))
        assertEquals("0", fmtInt(0))
    }

    @Test
    fun `fmtVolume groups thousands and keeps one decimal only when needed`() {
        assertEquals("1 200", fmtVolume(1200.0))
        assertEquals("862,5", fmtVolume(862.5))
        assertEquals("10 508", fmtVolume(10508.0))
        assertEquals("0", fmtVolume(0.0))
    }

    @Test
    fun `fmtVolume rounds to the nearest tenth`() {
        assertEquals("80,3", fmtVolume(80.26))
        assertEquals("80", fmtVolume(80.04))
    }

    @Test
    fun `fmtElapsed switches units at a minute and an hour`() {
        assertEquals("0 s", fmtElapsed(0))
        assertEquals("45 s", fmtElapsed(45_000))
        assertEquals("1 min 00", fmtElapsed(60_000))
        assertEquals("2 min 05", fmtElapsed(125_000))
        assertEquals("1 h 12", fmtElapsed(72 * 60_000L))
    }

    @Test
    fun `fmtElapsed never goes negative`() {
        assertEquals("0 s", fmtElapsed(-5_000))
    }

    @Test
    fun `fmtRest formats seconds, whole minutes and mixed values`() {
        assertEquals("—", fmtRest(0))
        assertEquals("—", fmtRest(-1))
        assertEquals("45s", fmtRest(45))
        assertEquals("2 min", fmtRest(120))
        assertEquals("1 min 30", fmtRest(90))
    }

    @Test
    fun `fmtAmount uses the unit short label and pluralises units`() {
        assertEquals("150 g", fmtAmount(150.0, MealUnit.GRAMME))
        assertEquals("30 cl", fmtAmount(30.0, MealUnit.CENTILITRE))
        assertEquals("1 unité", fmtAmount(1.0, MealUnit.UNITE))
        assertEquals("2 unités", fmtAmount(2.0, MealUnit.UNITE))
        assertEquals("0,5 unité", fmtAmount(0.5, MealUnit.UNITE))
    }

    @Test
    fun `fmtIntensity gives a percentage or a dash`() {
        assertEquals("72 %", fmtIntensity(0.72))
        assertEquals("100 %", fmtIntensity(1.0))
        assertEquals("—", fmtIntensity(null))
    }

    @Test
    fun `fmtStage shows the stage and its speed`() {
        assertEquals("palier 13 · 14 km/h", fmtStage(13.0))
        assertEquals("palier 1 · 8 km/h", fmtStage(1.0))
        assertEquals("palier 12,5 · 13,75 km/h", fmtStage(12.5))
    }
}
