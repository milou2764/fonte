package com.fonte.data

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class ProgramItemTest {

    @Test
    fun `load kind follows which field is filled`() {
        assertEquals(LoadKind.LIBRE, item().loadKind)
        assertEquals(LoadKind.MASSE, item(weight = 60.0).loadKind)
        assertEquals(LoadKind.POURCENT, item(percent = 85.0).loadKind)
    }

    @Test
    fun `fixed weight resolves to itself`() {
        assertEquals(60.0, item(weight = 60.0).resolvedWeight!!, 0.0)
        assertEquals("60 kg", item(weight = 60.0).loadLabel)
    }

    @Test
    fun `free load resolves to nothing and reads as bodyweight`() {
        assertNull(item().resolvedWeight)
        assertEquals("poids du corps", item().loadLabel)
    }

    @Test
    fun `percentage resolves from the strength reference, rounded to plates`() {
        // 85 % de 95 kg = 80,75 kg → 80 kg sur la barre.
        val line = item(percent = 85.0, strength = strength(1, 95.0))
        assertEquals(80.0, line.resolvedWeight!!, 0.0)
        assertEquals("85 % du 1RM ≈ 80 kg", line.loadLabel)
    }

    @Test
    fun `percentage says when the reference is only an estimate`() {
        val line = item(percent = 85.0, strength = strength(1, 95.0, measured = false))
        assertEquals("85 % du 1RM estimé ≈ 80 kg", line.loadLabel)
    }

    @Test
    fun `percentage without any strength reference cannot resolve`() {
        val line = item(percent = 85.0)
        assertNull(line.resolvedWeight)
        assertEquals("85 % du 1RM (aucune référence de force)", line.loadLabel)
    }

    @Test
    fun `full label combines exercise, volume, load and rest`() {
        assertEquals("Exo 1 — 5 × 4 · 60 kg", item(weight = 60.0).fullLabel)
        val rested = item(weight = 60.0).copy(restSeconds = 180)
        assertEquals("récup 3 min", rested.restLabel)
        assertEquals("Exo 1 — 5 × 4 · 60 kg · récup 3 min", rested.fullLabel)
        assertEquals(null, item().copy(restSeconds = 0).restLabel)
    }

    @Test
    fun `doneIn counts equivalent sets from the total reps at the prescribed weight`() {
        val line = item(exerciseId = 1, sets = 5, reps = 4, weight = 80.0)
        val sets = listOf(
            set(1, 1, 4, 80.0),   // 4 reps
            set(2, 1, 5, 80.0),   // 5 reps
            set(3, 1, 3, 80.0),   // 3 reps
            set(4, 1, 4, 77.5),   // masse fixe : trop léger, ignorée
            set(5, 2, 4, 80.0)    // autre exercice, ignorée
        )
        assertEquals(3, line.doneIn(sets))   // 12 reps / 4 = 3 séries équivalentes
    }

    @Test
    fun `splitting the volume differently still completes the line`() {
        // 5 × 3 prescrites ; 3 × 3 puis 3 × 2 = 15 reps : le volume y est.
        val line = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0))
        val done = (1..3).map { set(it.toLong(), 1, 3, 85.0) } + (4..6).map { set(it.toLong(), 1, 2, 85.0) }
        assertEquals(5, line.doneIn(done))
        // 5 × 2 = 10 reps seulement : trois séries équivalentes, pas cinq.
        assertEquals(3, line.doneIn((1..5).map { set(it.toLong(), 1, 2, 85.0) }))
        // Faire plus ne dépasse jamais la prescription.
        assertEquals(5, line.doneIn((1..8).map { set(it.toLong(), 1, 3, 85.0) }))
    }

    @Test
    fun `doneIn tolerates a reference that rose during the session for percentage lines`() {
        // 85 % de 102 kg = 87,5 kg prescrits ; les séries à 85 kg faites avant la
        // dernière série au max comptent toujours (plancher à 90 %).
        val line = item(exerciseId = 1, reps = 3, percent = 85.0, strength = strength(1, 102.0))
        assertEquals(87.5, line.resolvedWeight!!, 0.0)
        // 3 + 6 = 9 reps à la charge (la série à 70 kg est trop légère) → 3 séries équivalentes.
        assertEquals(3, line.doneIn(listOf(set(1, 1, 3, 85.0), set(2, 1, 6, 85.0), set(3, 1, 3, 70.0))))
    }

    @Test
    fun `doneIn ignores the weight when none is prescribed`() {
        val line = item(exerciseId = 1, reps = 10)
        val sets = listOf(set(1, 1, 10, 0.0), set(2, 1, 10, 20.0), set(3, 1, 8, 0.0))
        assertEquals(2, line.doneIn(sets))
    }

    @Test
    fun `doneIn treats a percentage without reference like a free load`() {
        // Sans force de référence la charge reste inconnue : n'importe quelle série de
        // l'exercice aux bonnes répétitions compte, comme pour une charge libre.
        val line = item(exerciseId = 1, sets = 5, reps = 4, percent = 85.0)
        assertEquals(1, line.doneIn(listOf(set(1, 1, 4, 50.0))))
    }

    @Test
    fun `program day title and set count`() {
        val day = ProgramDay(1, 1, 2, null, listOf(item(sets = 5), item(sets = 3)))
        assertEquals("Jour 2", day.title)
        assertEquals(8, day.setCount)
        assertEquals("Jour 2 · Tirage", day.copy(name = "Tirage").title)
        assertEquals("Jour 2", day.copy(name = "   ").title)
    }
}
