package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RirTest {
    @Test
    fun `a set with its margin counts as reps plus margin to failure, four at most`() {
        assertEquals(5, set(1, 1, 5, 100.0).repsToFailure)
        assertEquals(7, set(1, 1, 5, 100.0).copy(rir = 2).repsToFailure)
        // « 4+ » est une borne basse : jamais plus de 4 comptées.
        assertEquals(9, set(1, 1, 5, 100.0).copy(rir = 7).repsToFailure)
    }

    @Test
    fun `the margin raises the strength estimate of a submaximal set`() {
        val plain = epley(100.0, set(1, 1, 5, 100.0).repsToFailure)
        val withMargin = epley(100.0, set(1, 1, 5, 100.0).copy(rir = 2).repsToFailure)
        assertEquals(116.7, plain)
        assertEquals(123.3, withMargin)
    }

    @Test
    fun `expected margin of a percent line follows Epley`() {
        val ref = strength(1, 100.0)
        // 4 reps à 85 % : Epley en permet 5,3, il en reste environ 1.
        assertEquals(0..2, Rir.expected(item(sets = 5, reps = 4, percent = 85.0, strength = ref)))
        // 5 reps à 75 % : environ 5 en réserve, soit « 4+ » sur l'échelle.
        assertEquals(4..4, Rir.expected(item(sets = 3, reps = 5, percent = 75.0, strength = ref)))
        assertEquals("4+", Rir.rangeLabel(4..4))
    }

    @Test
    fun `accessories aim for 1 to 3, the max set for 1 to 2`() {
        assertEquals(Rir.ACCESSORY, Rir.expected(item(sets = 3, reps = 8)))
        assertEquals(Rir.AMRAP, Rir.expected(item(sets = 5, reps = 4, percent = 85.0), amrapSet = true))
        val remedy = item(sets = 3, reps = 5, percent = 80.0).copy(remedy = "blocage|1")
        assertEquals(Rir.ACCESSORY, Rir.expected(remedy))
    }

    @Test
    fun `more margin than expected says go up, less says go down`() {
        assertEquals(Rir.Advice.MONTER, Rir.advice(4, 1..3))
        assertEquals(Rir.Advice.GARDER, Rir.advice(2, 1..3))
        assertEquals(Rir.Advice.BAISSER, Rir.advice(0, 1..3))
        assertTrue(Rir.CHOICES.all { Rir.advice(it, 0..Rir.MAX) == Rir.Advice.GARDER })
        assertEquals("4+", Rir.label(4))
    }
}
