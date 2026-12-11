package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WarmupTest {
    @Test
    fun `a reps record warms up with short sets under a third of the target`() {
        val steps = Warmup.approach(bodyweight = true, targetReps = 12, targetWeight = 0.0)
        assertEquals(4, steps.size)
        assertTrue(steps[0].startsWith("3 reps"), steps[0])
        assertTrue(steps[1].startsWith("4 reps"), steps[1])   // 12 / 3 = 4, plafond de la deuxième série
        assertTrue(steps[2].startsWith("2 reps"), steps[2])
        assertTrue(steps[3].startsWith("9 reps au total, pour 12"), steps[3])
    }

    @Test
    fun `a big reps record allows the full 3 5 2 ramp`() {
        val steps = Warmup.approach(bodyweight = true, targetReps = 25, targetWeight = 0.0)
        assertTrue(steps[1].startsWith("5 reps"), steps[1])
        assertTrue(steps[3].startsWith("10 reps au total"), steps[3])
    }

    @Test
    fun `a load record ramps to 90 percent, rounded to the plates`() {
        val steps = Warmup.approach(bodyweight = false, targetReps = 3, targetWeight = 100.0)
        assertEquals(5, steps.size)
        assertTrue(steps[0].startsWith("40 kg × 5 (40 %"), steps[0])
        assertTrue(steps[3].startsWith("90 kg × 1 (90 %"), steps[3])
        // Un lest sur un exercice au poids du corps, peu de reps : c'est un record de charge.
        val weighted = Warmup.approach(bodyweight = true, targetReps = 3, targetWeight = 25.0)
        assertTrue(weighted[0].startsWith("10 kg × 5"), weighted[0])
    }

    @Test
    fun `the family drives the mobility and activation content`() {
        assertEquals(Warmup.Family.PULL, Warmup.familyOf(Catalogue.PULL_UPS, Muscle.DOS))
        assertEquals(Warmup.Family.LEGS, Warmup.familyOf(Catalogue.DEADLIFT, Muscle.DOS))
        assertEquals(Warmup.Family.PUSH, Warmup.familyOf(null, Muscle.TRICEPS))
        assertEquals(Warmup.Family.OTHER, Warmup.familyOf(null, null))
        val plan = Warmup.plan(Warmup.Family.PULL, true, 12, 0.0)
        assertEquals(5, plan.size)
        assertEquals(24, Warmup.totalMinutes(plan))
        assertTrue(plan[1].steps.any { it.contains("Suspension") })
    }
}

class SessionWarmupTest {
    private val squat = Exercise(1, "Squat", muscle = Muscle.QUADRICEPS, equipment = Equipment.BARRE, key = Catalogue.SQUAT)
    private val lunges = Exercise(2, "Fentes", muscle = Muscle.QUADRICEPS, equipment = Equipment.HALTERES, key = Catalogue.LUNGES)
    private val pullUps = Exercise(3, "Tractions", muscle = Muscle.DOS, equipment = Equipment.CORPS, key = Catalogue.PULL_UPS)
    private val all = listOf(squat, lunges, pullUps).associateBy { it.id }
    private val ref = StrengthRef(1, "Squat", 100.0, measured = true, fromSet = null, at = 0L)

    @Test
    fun `a heavy squat day ramps in three steps towards the working load, after the empty bar`() {
        val day = ProgramDay(1, 1, 1, "Legs lourd", listOf(
            ProgramItem(1, 1, 1, "Squat", Catalogue.SQUAT, 1, 5, 3, 85.0, null, strength = ref),
            ProgramItem(2, 1, 2, "Fentes", Catalogue.LUNGES, 2, 3, 10, null, null)
        ))
        val phases = Warmup.forDay(day, all)
        assertEquals(4, phases.size)
        val approach = phases[3]
        assertTrue(approach.title.contains("Squat"), approach.title)
        // 85 % de 100 kg = 85 kg de travail : 42,5 / 60 / 72,5 kg. La barre à vide est
        // déjà dans l'activation propre au squat.
        assertEquals(3, approach.steps.size)
        assertTrue(approach.steps[0].startsWith("42,5 kg × 5 (50 %"), approach.steps[0])
        assertTrue(approach.steps[2].startsWith("72,5 kg × 1 (85 %"), approach.steps[2])
        // La mobilité est celle du squat, pas de la famille jambes en général.
        assertTrue(phases[1].steps.any { it.contains("fente basse") }, phases[1].steps.toString())
    }

    @Test
    fun `a light day needs fewer steps, a bodyweight line two short sets`() {
        val light = ProgramDay(1, 1, 1, "Legs léger", listOf(ProgramItem(1, 1, 1, "Squat", Catalogue.SQUAT, 1, 4, 6, 65.0, null, strength = ref)))
        val steps = Warmup.forDay(light, all)[3].steps
        assertEquals(listOf("40"), steps.map { it.substringBefore(" kg") })  // 60 % de 65 kg, arrondi aux 2,5 kg
        val pull = ProgramDay(2, 1, 2, "Pull", listOf(ProgramItem(3, 2, 3, "Tractions", Catalogue.PULL_UPS, 1, 3, 8, null, 0.0)))
        val bw = Warmup.forDay(pull, all)[3].steps
        assertEquals(2, bw.size)
        assertTrue(bw[0].contains("poids du corps"), bw[0])
        assertTrue(bw[0].startsWith("1 × 4"), bw[0])
    }

    @Test
    fun `an empty day has no warm-up`() {
        assertTrue(Warmup.forDay(ProgramDay(1, 1, 1, null, emptyList()), all).isEmpty())
    }
}
