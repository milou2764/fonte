package com.fonte.data

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
    fun `free load resolves to nothing and reads as free`() {
        assertNull(item().resolvedWeight)
        assertEquals("charge libre", item().loadLabel)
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

class PhaseTest {
    @Test
    fun `volume and deload phases reshape a percentage line without touching the stored one`() {
        val line = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0)).copy(restSeconds = 180)
        assertEquals("5 × 3 · 85 % du 1RM ≈ 85 kg · récup 3 min", line.prescriptionLabel)

        // Volume : même charge, une série de plus (5 × 3 → 6 × 3 = 18, dans 10–20 à 85 %).
        val volume = line.inPhase(Phase.VOLUME)
        assertEquals(85.0, volume.effectivePercent!!, 0.0)
        assertEquals(6, volume.effectiveSets)
        assertEquals(3, volume.effectiveReps)
        assertEquals("volume · 6 × 3 · 85 % du 1RM ≈ 85 kg · récup 3 min", volume.prescriptionLabel)
        assertEquals(5, volume.sets)                     // la ligne stockée ne bouge pas
        assertTrue(Prilepin.assess(volume)!!.good)
        // Un jour moyen 3 × 6 à 75 % reste à 75 % et passe à 4 × 6 = 24, le haut de la zone.
        val medium = item(exerciseId = 1, sets = 3, reps = 6, percent = 75.0, strength = strength(1, 100.0)).inPhase(Phase.VOLUME)
        assertEquals(75.0, medium.effectivePercent!!, 0.0)
        assertEquals(4, medium.effectiveSets)
        // Un jour déjà au plafond de sa zone (4 × 6 = 24 à 75 %) ne gagne rien.
        val full = item(exerciseId = 1, sets = 4, reps = 6, percent = 75.0, strength = strength(1, 100.0)).inPhase(Phase.VOLUME)
        assertEquals(4, full.effectiveSets)

        val deload = line.inPhase(Phase.DECHARGE)
        assertEquals(3, deload.effectiveSets)            // la moitié de 5, arrondie au-dessus
        assertEquals(3, deload.effectiveReps)
        assertEquals(76.5, deload.effectivePercent!!, 0.0)    // la barre reste lourde : 85 × 0,9
        assertEquals(77.5, deload.resolvedWeight!!, 0.0)
        // Le décompte suit la phase : 3 séries de 3 à 77,5 kg valident le jour de décharge.
        assertEquals(3, deload.doneIn((1..3).map { set(it.toLong(), 1, 3, 77.5) }))
    }

    @Test
    fun `assistance drops a set in volume, bodyweight max lines do not, deload is lighter for all`() {
        val libre = item(exerciseId = 2, sets = 3, reps = 8)
        assertEquals(8, libre.inPhase(Phase.VOLUME).effectiveReps)
        assertEquals(2, libre.inPhase(Phase.VOLUME).effectiveSets)      // 3 × 8 → 2 × 8 en volume
        assertEquals(2, libre.inPhase(Phase.DECHARGE).effectiveSets)
        val enduranceMax = item(exerciseId = 2, sets = 3, reps = 10, weight = 0.0).copy(amrap = true)
        assertEquals(3, enduranceMax.inPhase(Phase.VOLUME).effectiveSets)
        val fixed = item(exerciseId = 2, sets = 3, reps = 8, weight = 60.0)
        assertEquals(55.0, fixed.inPhase(Phase.DECHARGE).resolvedWeight!!, 0.0)   // 54 kg au disque près
        val bodyweight = item(exerciseId = 2, sets = 3, reps = 8, weight = 0.0)
        assertEquals(0.0, bodyweight.inPhase(Phase.DECHARGE).resolvedWeight!!, 0.0)
    }
}

class AmrapAndDeadliftTest {
    @Test
    fun `the max set switches off when the phase drops the line under 70 percent`() {
        val line = item(exerciseId = 1, sets = 4, reps = 6, percent = 65.0, strength = strength(1, 100.0)).copy(amrap = true)
        assertFalse(line.effectiveAmrap)                                 // 65 % : déjà sous le seuil
        assertFalse(line.inPhase(Phase.VOLUME).effectiveAmrap)           // toujours 65 %
        val heavy = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0)).copy(amrap = true)
        assertTrue(heavy.effectiveAmrap)
        assertTrue(heavy.inPhase(Phase.VOLUME).effectiveAmrap)           // 85 %
        assertFalse(heavy.inPhase(Phase.DECHARGE).effectiveAmrap)        // 76,5 %, mais pas de max en décharge
        assertTrue(heavy.prescriptionLabel.contains("dernière au max"))
        assertFalse(heavy.inPhase(Phase.DECHARGE).prescriptionLabel.contains("dernière au max"))
    }

    @Test
    fun `the deadlift never exceeds four reps per set in any phase`() {
        val dl = item(exerciseId = 3, sets = 5, reps = 2, percent = 85.0, strength = strength(3, 120.0)).copy(exerciseName = "Soulevé de terre", exerciseKey = Catalogue.DEADLIFT)
        assertEquals(2, dl.effectiveReps)
        assertEquals(2, dl.inPhase(Phase.VOLUME).effectiveReps)          // même reps, une série de plus
        assertEquals(6, dl.inPhase(Phase.VOLUME).effectiveSets)
        assertTrue(dl.inPhase(Phase.VOLUME).prescriptionLabel.startsWith("volume · "))
        val medium = dl.copy(sets = 3, reps = 6, percentOneRm = 75.0)
        assertEquals(4, medium.effectiveReps)                            // 6 plafonné à 4 au soulevé de terre
    }

    @Test
    fun `bodyweight percentage lines say they follow the scale`() {
        val ref = StrengthRef(1, "Tractions", weight = 120.0, measured = false, fromSet = set(1, 1, 3, 25.0), at = 0, bodyWeight = 86.0)
        val line = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = ref)
        assertTrue(line.prescriptionLabel.endsWith("corps compris, suit tes pesées"))
        assertFalse(item(exerciseId = 2, sets = 5, reps = 3, percent = 85.0, strength = strength(2, 100.0)).prescriptionLabel.contains("pesées"))
    }
}

class SystemLoadTest {
    @Test
    fun `a bodyweight reference resolves percentages as added load or assistance`() {
        // Tractions : 86 kg de corps, meilleure série 25 kg × 3 → 1RM système 120 kg.
        val ref = StrengthRef(1, "Tractions", weight = 120.0, measured = false, fromSet = set(1, 1, 3, 25.0), at = 0, bodyWeight = 86.0)
        assertTrue(ref.systemBased)
        assertEquals(34.0, ref.addedLoad, 0.0)
        assertEquals(15.0, ref.loadFor(85.0), 0.0)      // 102 − 86 = 16 → 15 aux 2,5 kg
        assertEquals(-7.5, ref.loadFor(65.0), 0.0)      // 78 − 86 = −8 → assistance 7,5
        assertEquals("lest".length > 0, true)
        assertEquals("34 kg (120 kg corps compris)", ref.valueLabel)
        assertEquals("estimé d'après 25 kg × 3, corps compris", ref.originLabel)

        val heavy = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = ref)
        assertEquals(15.0, heavy.resolvedWeight!!, 0.0)
        assertEquals("85 % du 1RM estimé ≈ 15 kg", heavy.loadLabel)
        val light = item(exerciseId = 1, sets = 4, reps = 6, percent = 65.0, strength = ref)
        assertEquals("65 % du 1RM estimé ≈ assistance 7,5 kg", light.loadLabel)
        // La masse fixe de 10 kg de lest vaut (86 + 10) / 120 = 80 %.
        assertEquals(80.0, Prilepin.percentOf(item(exerciseId = 1, weight = 10.0, strength = ref))!!, 0.0)
    }

    @Test
    fun `load labels cover barbell, bodyweight and assistance`() {
        assertEquals("80 kg", fmtLoad(80.0))
        assertEquals("poids du corps", fmtLoad(0.0))
        assertEquals("assistance 12 kg", fmtLoad(-12.0))
        assertEquals("assistance 12 kg × 5", set(1, 1, 5, -12.0).label)
        assertEquals("poids du corps", item(exerciseId = 1, weight = 0.0).loadLabel)
        assertEquals("charge libre", item().loadLabel)
    }
}
