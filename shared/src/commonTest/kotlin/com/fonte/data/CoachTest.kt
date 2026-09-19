package com.fonte.data

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

class CoachTest {

    private val today = LocalDate(2026, 9, 11)

    @Test
    fun `level from strength standards, scaled for women`() {
        assertEquals(StrengthLevel.DEBUTANT, Coach.level("Squat", 70.0, 80.0, Sex.HOMME, 100).level)
        assertEquals(StrengthLevel.INTERMEDIAIRE, Coach.level("Squat", 100.0, 80.0, Sex.HOMME, 0).level)
        assertEquals(StrengthLevel.AVANCE, Coach.level("Squat", 125.0, 80.0, Sex.HOMME, 0).level)
        // 70 % des seuils pour une femme : 1,05 × le poids de corps est déjà avancé.
        assertEquals(StrengthLevel.AVANCE, Coach.level("squat", 63.0, 60.0, Sex.FEMME, 0).level)
        assertTrue(Coach.level("Squat", 100.0, 80.0, Sex.HOMME, 0).basis.contains("1,25"))
    }

    @Test
    fun `level from experience when there is no standard or no strength`() {
        assertEquals(StrengthLevel.DEBUTANT, Coach.level("Curl barre", 40.0, 80.0, Sex.HOMME, 5).level)
        assertEquals(StrengthLevel.INTERMEDIAIRE, Coach.level("Curl barre", 40.0, 80.0, Sex.HOMME, 30).level)
        assertEquals(StrengthLevel.AVANCE, Coach.level("Curl barre", 40.0, 80.0, Sex.HOMME, 80).level)
        assertEquals(StrengthLevel.DEBUTANT, Coach.level("Squat", null, 80.0, Sex.HOMME, 3).level)
        assertTrue(Coach.level("Curl barre", null, null, null, 30).basis.contains("30 séances"))
    }

    @Test
    fun `goal one rep max comes from the target set`() {
        assertEquals(100.0, Coach.goalOneRm(null, 100.0)!!, 0.0)
        assertEquals(116.7, Coach.goalOneRm(5, 100.0)!!, 0.0)
        assertNull(Coach.goalOneRm(12, null))
    }

    private fun goal(weight: Double?, reps: Int?, date: LocalDate?) = ExerciseGoal(
        exerciseId = 1, exerciseName = "Squat", targetReps = reps, targetWeight = weight,
        createdAt = 0, achievedBy = null, bestSet = null, targetDate = date
    )
    private val inter = LevelEstimate(StrengthLevel.INTERMEDIAIRE, "test")

    @Test
    fun `outlook is realistic when the weeks needed fit before the date`() {
        // 100 → 110 kg à 1,25 kg/sem = 8 semaines ; 10 semaines disponibles.
        val o = Coach.outlook(goal(110.0, null, today.plusWeeks(10)), 100.0, inter, lower = true, today = today)!!
        assertEquals(10.0, o.gainKg, 0.0)
        assertEquals(8, o.weeksNeeded)
        assertEquals(10, o.weeksAvailable)
        assertEquals(Verdict.REALISTE, o.verdict)
        assertEquals(today.plusWeeks(8), o.suggestedDate)
        assertTrue(o.label.startsWith("Réaliste"))
    }

    @Test
    fun `outlook is ambitious up to 1 point 5 times the available weeks, then unrealistic`() {
        val ambitious = Coach.outlook(goal(110.0, null, today.plusWeeks(6)), 100.0, inter, true, today)!!
        assertEquals(Verdict.AMBITIEUX, ambitious.verdict)          // 8 semaines pour 6
        val unrealistic = Coach.outlook(goal(110.0, null, today.plusWeeks(4)), 100.0, inter, true, today)!!
        assertEquals(Verdict.IRREALISTE, unrealistic.verdict)       // 8 semaines pour 4
    }

    @Test
    fun `outlook without a date or without strength has no verdict`() {
        val noDate = Coach.outlook(goal(110.0, null, null), 100.0, inter, true, today)!!
        assertNull(noDate.verdict)
        assertEquals(8, noDate.weeksNeeded)
        val noStrength = Coach.outlook(goal(110.0, null, today.plusWeeks(4)), null, inter, true, today)!!
        assertNull(noStrength.verdict)
        assertTrue(noStrength.label.contains("Force inconnue"))
    }

    @Test
    fun `an already reachable goal needs zero weeks`() {
        val o = Coach.outlook(goal(90.0, null, today.plusWeeks(4)), 100.0, inter, true, today)!!
        assertEquals(0, o.weeksNeeded)
        assertEquals(Verdict.REALISTE, o.verdict)
        assertTrue(o.label.contains("Déjà à portée"))
    }

    @Test
    fun `a rep-only goal has no strength outlook`() {
        assertNull(Coach.outlook(goal(null, 12, today.plusWeeks(4)), 100.0, inter, false, today))
    }

    @Test
    fun `weeks to reach slow down at each level threshold when standards apply`() {
        // Squat, 80 kg de corps : 100 → 120 kg reste intermédiaire (1,25 kg/sem) → 16 semaines.
        assertEquals(16, Coach.weeksToReach("Squat", 100.0, 120.0, StrengthLevel.INTERMEDIAIRE, true, 80.0, Sex.HOMME))
        // 100 → 160 : 16 semaines jusqu'à 120 (avancé à 1,5 × le poids), puis 40 kg à 0,6 kg/sem = 67.
        assertEquals(83, Coach.weeksToReach("Squat", 100.0, 160.0, StrengthLevel.INTERMEDIAIRE, true, 80.0, Sex.HOMME))
        // Sans standard (curl), la vitesse du niveau reste constante : 60 kg / 0,5 = 120 semaines.
        assertEquals(120, Coach.weeksToReach("Curl barre", 40.0, 100.0, StrengthLevel.INTERMEDIAIRE, false, 80.0, Sex.HOMME))
        // Sans poids de corps, pareil.
        assertEquals(48, Coach.weeksToReach("Squat", 100.0, 160.0, StrengthLevel.INTERMEDIAIRE, true, null, null))
        assertEquals(0, Coach.weeksToReach("Squat", 100.0, 90.0, StrengthLevel.INTERMEDIAIRE, true, 80.0, Sex.HOMME))
    }

    @Test
    fun `an outlook with body weight uses the slowing projection`() {
        val g = goal(160.0, null, today.plusWeeks(60))
        val flat = Coach.outlook(g, 100.0, inter, lower = true, today = today)!!
        val slowing = Coach.outlook(g, 100.0, inter, lower = true, today = today, bodyWeight = 80.0, sex = Sex.HOMME)!!
        assertEquals(48, flat.weeksNeeded)
        assertEquals(83, slowing.weeksNeeded)
        assertEquals(Verdict.REALISTE, flat.verdict)
        assertEquals(Verdict.AMBITIEUX, slowing.verdict)     // 83 semaines pour 60 : entre 1 et 1,5 fois
    }

    @Test
    fun `weekly gains fall with the level and are larger for the lower body`() {
        assertTrue(Coach.weeklyGainKg(StrengthLevel.DEBUTANT, true) > Coach.weeklyGainKg(StrengthLevel.INTERMEDIAIRE, true))
        assertTrue(Coach.weeklyGainKg(StrengthLevel.INTERMEDIAIRE, true) > Coach.weeklyGainKg(StrengthLevel.AVANCE, true))
        assertTrue(Coach.weeklyGainKg(StrengthLevel.DEBUTANT, true) > Coach.weeklyGainKg(StrengthLevel.DEBUTANT, false))
        assertEquals(StrengthLevel.DEBUTANT, Coach.overallLevel(listOf(StrengthLevel.AVANCE, StrengthLevel.DEBUTANT)))
    }

    private val squat = Prilepin.PlanExercise(1, "Squat", Muscle.QUADRICEPS)
    private val bench = Prilepin.PlanExercise(2, "Développé couché", Muscle.PECTORAUX)
    private val legPress = Prilepin.PlanExercise(3, "Presse à cuisses", Muscle.QUADRICEPS)

    @Test
    fun `a novice plan alternates two days of 3 x 5 with the last set to the max`() {
        val plan = Coach.plan(StrengthLevel.DEBUTANT, listOf(squat, bench)) { if (it == squat) listOf(legPress) else emptyList() }
        assertEquals(2, plan.days.size)
        assertNull(plan.warning)
        val lower = plan.days[0]
        assertEquals("Bas du corps · 3 × 5", lower.name)
        assertEquals(listOf(squat, legPress), lower.items.map { it.exercise })
        val main = lower.items[0]
        assertEquals(3, main.sets); assertEquals(5, main.reps); assertEquals(75.0, main.percent!!, 0.0); assertTrue(main.amrap)
        val assist = lower.items[1]
        assertEquals(8, assist.reps); assertNull(assist.percent); assertFalse(assist.amrap)
        assertTrue(plan.notes.any { it.contains("Débutant") })
    }

    @Test
    fun `an intermediate plan follows the Prilepin wave with the max set on heavy days only`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(squat, bench)) { emptyList() }
        assertEquals(6, plan.days.size)
        assertEquals("Bas du corps · lourd", plan.days[0].name)
        assertTrue(plan.days[0].items.single().amrap)
        assertFalse(plan.days[2].items.single().amrap)          // léger
        assertEquals(65.0, plan.days[2].items.single().percent!!, 0.0)
        plan.days.zipWithNext().forEach { (a, b) ->
            assertTrue(a.items.map { it.exercise.id }.intersect(b.items.map { it.exercise.id }.toSet()).isEmpty())
        }
    }

    @Test
    fun `a single-muscle selection warns and gives one day`() {
        val plan = Coach.plan(StrengthLevel.DEBUTANT, listOf(bench)) { emptyList() }
        assertEquals(1, plan.days.size)
        assertTrue(plan.warning!!.contains("repos"))
        assertTrue(Coach.plan(StrengthLevel.DEBUTANT, emptyList()) { emptyList() }.days.isEmpty())
    }

    private val deadlift = Prilepin.PlanExercise(7, "Soulevé de terre", Muscle.DOS)
    private val romanian = Prilepin.PlanExercise(8, "Soulevé de terre roumain", Muscle.ISCHIOS)

    @Test
    fun `the deadlift is dosed at the bottom of the zone on heavy days and replaced on light days`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(deadlift, bench), { if (it == deadlift) romanian else null }) { emptyList() }
        val heavy = plan.days[0].items.first()
        assertEquals(deadlift, heavy.exercise)
        assertEquals(10, heavy.sets * heavy.reps)          // bas de la fourchette 10–20 à 85 %
        assertFalse(heavy.amrap)                           // jamais de série au max au soulevé de terre
        assertEquals(1, plan.days[0].items.size)           // sans complément connu, il reste seul
        val light = plan.days[2].items.first()
        assertEquals(romanian, light.exercise)              // variante le jour léger, à charge libre
        assertNull(light.percent)
        assertEquals(8, light.reps)
        assertFalse(light.amrap)
        // Le roumain qui remplace le soulevé de terre ne revient pas en complément du même jour.
        val withComplements = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(deadlift, bench), { if (it == deadlift) romanian else null }) {
            if (it == deadlift) listOf(squat, romanian) else emptyList()
        }
        assertEquals(listOf(romanian, squat), withComplements.days[2].items.map { it.exercise })
        assertEquals(1, withComplements.days[2].items.count { it.exercise == romanian })
        val medium = plan.days[4].items.first()
        assertEquals(deadlift, medium.exercise)
        assertEquals(12, medium.sets * medium.reps)         // 3 × 4
    }

    @Test
    fun `a heavy day with a single lift gets its main complement in 3 x 6`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(deadlift, bench), { if (it == deadlift) romanian else null }) {
            if (it == deadlift) listOf(squat, romanian) else emptyList()
        }
        val heavyLower = plan.days[0]
        assertEquals(listOf(deadlift, squat), heavyLower.items.map { it.exercise })
        val extra = heavyLower.items[1]
        assertEquals(3, extra.sets); assertEquals(6, extra.reps); assertNull(extra.percent); assertFalse(extra.amrap)
        // Le jour lourd du haut, à deux mouvements, ne reçoit rien.
        assertEquals(1, plan.days[1].items.size)
    }

    @Test
    fun `assistance takes up to two complements and never a main lift`() {
        val ohp = Prilepin.PlanExercise(9, "Développé militaire", Muscle.EPAULES)
        val dips = Prilepin.PlanExercise(10, "Dips", Muscle.PECTORAUX)
        val row = Prilepin.PlanExercise(11, "Rowing barre", Muscle.DOS)
        val pull = Prilepin.PlanExercise(12, "Tractions", Muscle.DOS)
        val dbRow = Prilepin.PlanExercise(13, "Rowing haltère", Muscle.DOS)
        val lat = Prilepin.PlanExercise(14, "Tirage vertical", Muscle.DOS)
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench, pull, squat)) {
            when (it) { bench -> listOf(ohp, dips, squat); pull -> listOf(row, dbRow, lat); else -> emptyList() }
        }
        // Un complément par mouvement : le premier le jour léger, le second le jour moyen ;
        // pour les tractions toujours un rowing, jamais un tirage vertical en plus.
        val lightUpper = plan.days[3]
        assertEquals(listOf(bench, pull, ohp, row), lightUpper.items.map { it.exercise })   // le squat, objectif, n'est pas un complément
        val mediumUpper = plan.days[5]
        assertEquals(listOf(bench, pull, dips, dbRow), mediumUpper.items.map { it.exercise })
        assertTrue(lightUpper.items.drop(2).all { it.sets == 3 && it.reps == 8 && it.percent == null })
    }

    @Test
    fun `phases cycle through volume, deload, force, deload and retest follows a deload`() {
        assertEquals(listOf(Phase.VOLUME, Phase.VOLUME, Phase.VOLUME, Phase.DECHARGE, Phase.FORCE, Phase.FORCE, Phase.FORCE, Phase.DECHARGE, Phase.VOLUME),
            (0..8).map { Coach.phaseFor(it) })
        assertFalse(Coach.isRetestCycle(0))
        assertTrue(Coach.isRetestCycle(4))
        assertTrue(Coach.isRetestCycle(8))
        assertFalse(Coach.isRetestCycle(5))
    }
}
