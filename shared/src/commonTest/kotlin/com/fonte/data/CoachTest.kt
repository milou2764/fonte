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
        assertEquals(StrengthLevel.DEBUTANT, Coach.level(Catalogue.SQUAT, 70.0, 80.0, Sex.HOMME, 100).level)
        assertEquals(StrengthLevel.INTERMEDIAIRE, Coach.level(Catalogue.SQUAT, 100.0, 80.0, Sex.HOMME, 0).level)
        assertEquals(StrengthLevel.AVANCE, Coach.level(Catalogue.SQUAT, 125.0, 80.0, Sex.HOMME, 0).level)
        // 70 % des seuils pour une femme : 1,05 × le poids de corps est déjà avancé.
        assertEquals(StrengthLevel.AVANCE, Coach.level(Catalogue.SQUAT, 63.0, 60.0, Sex.FEMME, 0).level)
        assertTrue(Coach.level(Catalogue.SQUAT, 100.0, 80.0, Sex.HOMME, 0).basis.contains("1,25"))
    }

    @Test
    fun `level from experience when there is no standard or no strength`() {
        assertEquals(StrengthLevel.DEBUTANT, Coach.level(Catalogue.BARBELL_CURL, 40.0, 80.0, Sex.HOMME, 5).level)
        assertEquals(StrengthLevel.INTERMEDIAIRE, Coach.level(Catalogue.BARBELL_CURL, 40.0, 80.0, Sex.HOMME, 30).level)
        assertEquals(StrengthLevel.AVANCE, Coach.level(Catalogue.BARBELL_CURL, 40.0, 80.0, Sex.HOMME, 80).level)
        assertEquals(StrengthLevel.DEBUTANT, Coach.level(Catalogue.SQUAT, null, 80.0, Sex.HOMME, 3).level)
        assertTrue(Coach.level(Catalogue.BARBELL_CURL, null, null, null, 30).basis.contains("30 séances"))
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
        assertEquals(16, Coach.weeksToReach(Catalogue.SQUAT, 100.0, 120.0, StrengthLevel.INTERMEDIAIRE, true, 80.0, Sex.HOMME))
        // 100 → 160 : 16 semaines jusqu'à 120 (avancé à 1,5 × le poids), puis 40 kg à 0,6 kg/sem = 67.
        assertEquals(83, Coach.weeksToReach(Catalogue.SQUAT, 100.0, 160.0, StrengthLevel.INTERMEDIAIRE, true, 80.0, Sex.HOMME))
        // Sans standard (curl), la vitesse du niveau reste constante : 60 kg / 0,5 = 120 semaines.
        assertEquals(120, Coach.weeksToReach(Catalogue.BARBELL_CURL, 40.0, 100.0, StrengthLevel.INTERMEDIAIRE, false, 80.0, Sex.HOMME))
        // Sans poids de corps, pareil.
        assertEquals(48, Coach.weeksToReach(Catalogue.SQUAT, 100.0, 160.0, StrengthLevel.INTERMEDIAIRE, true, null, null))
        assertEquals(0, Coach.weeksToReach(Catalogue.SQUAT, 100.0, 90.0, StrengthLevel.INTERMEDIAIRE, true, 80.0, Sex.HOMME))
    }

    @Test
    fun `an outlook with body weight uses the slowing projection`() {
        val g = goal(160.0, null, today.plusWeeks(60))
        val flat = Coach.outlook(g, 100.0, inter, lower = true, today = today)!!
        val slowing = Coach.outlook(g, 100.0, inter, lower = true, today = today, bodyWeight = 80.0, sex = Sex.HOMME, key = Catalogue.SQUAT)!!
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

    private val squat = plan(1, "Squat", Muscle.QUADRICEPS)
    private val bench = plan(2, "Développé couché", Muscle.PECTORAUX)
    private val legPress = plan(3, "Presse à cuisses", Muscle.QUADRICEPS)
    private val deadlift = plan(7, "Soulevé de terre", Muscle.DOS)
    private val romanian = plan(8, "Soulevé de terre roumain", Muscle.ISCHIOS)
    private val pull = plan(12, "Tractions", Muscle.DOS)
    private val row = plan(11, "Rowing barre", Muscle.DOS)
    private val dbRow = plan(13, "Rowing haltère", Muscle.DOS)
    private val ohp = plan(9, "Développé militaire", Muscle.EPAULES)
    private val dips = plan(10, "Dips", Muscle.PECTORAUX)
    private val P = Prilepin.Split.PUSH; private val L = Prilepin.Split.PULL; private val G = Prilepin.Split.LEGS

    @Test
    fun `exercises fall into push, pull or legs`() {
        assertEquals(G, Prilepin.splitOf(squat)); assertEquals(G, Prilepin.splitOf(deadlift)); assertEquals(G, Prilepin.splitOf(romanian))
        assertEquals(L, Prilepin.splitOf(pull)); assertEquals(L, Prilepin.splitOf(row))
        assertEquals(P, Prilepin.splitOf(bench)); assertEquals(P, Prilepin.splitOf(ohp)); assertEquals(P, Prilepin.splitOf(dips))
        assertEquals(listOf(L, P, G, P), Prilepin.parseLayout("pull, push, legs, push"))
        assertEquals(listOf(G, P), Prilepin.parseLayout("Jambes / pousser ; n'importe quoi"))
        assertTrue(Prilepin.parseLayout("").isEmpty())
    }

    @Test
    fun `a novice plan makes one 3 x 5 day per family with the last set to the max`() {
        val plan = Coach.plan(StrengthLevel.DEBUTANT, listOf(squat, bench)) { if (it == squat) listOf(legPress) else emptyList() }
        assertEquals(2, plan.days.size)
        assertNull(plan.warning)
        val legs = plan.days[0]
        assertEquals("Legs · 3 × 5", legs.name)
        assertEquals(listOf(squat, legPress), legs.items.map { it.exercise })
        val main = legs.items[0]
        assertEquals(3, main.sets); assertEquals(5, main.reps); assertEquals(75.0, main.percent!!, 0.0); assertTrue(main.amrap)
        val assist = legs.items[1]
        assertEquals(8, assist.reps); assertNull(assist.percent); assertFalse(assist.amrap)
        assertEquals("Push · 3 × 5", plan.days[1].name)
        assertTrue(plan.notes.any { it.contains("Débutant") })
    }

    @Test
    fun `a filled day takes one bench variant, not two`() {
        val benchMain = Prilepin.PlanExercise(1, "Développé couché", Muscle.PECTORAUX, key = Catalogue.BENCH_PRESS)
        val paused = Prilepin.PlanExercise(36, "Couché avec pause", Muscle.PECTORAUX, key = Catalogue.PAUSED_BENCH_PRESS)
        val closeGrip = Prilepin.PlanExercise(37, "Couché prise serrée", Muscle.TRICEPS, key = Catalogue.CLOSE_GRIP_BENCH_PRESS)
        val pushdown = Prilepin.PlanExercise(24, "Extension triceps", Muscle.TRICEPS, key = Catalogue.TRICEPS_PUSHDOWN)
        val raise = Prilepin.PlanExercise(26, "Élévations latérales", Muscle.EPAULES, key = Catalogue.LATERAL_RAISE)
        val plan = Coach.plan(
            StrengthLevel.INTERMEDIAIRE, listOf(benchMain), targetMinutes = 60,
            fallbackFor = { listOf(pushdown, raise) }
        ) { listOf(paused, closeGrip) }
        assertTrue(plan.days.isNotEmpty())
        plan.days.forEach { day ->
            val variants = day.items.count { Variation.liftOf(it.exercise.key) == Catalogue.BENCH_PRESS }
            assertTrue(variants <= 1, day.items.map { it.exercise.name }.toString())
        }
    }

    @Test
    fun `the default layout alternates legs, push, pull through the wave`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(squat, bench, pull)) { emptyList() }
        assertEquals(9, plan.days.size)
        assertEquals(listOf("Legs · lourd", "Push · lourd", "Pull · lourd", "Legs · léger", "Push · léger", "Pull · léger", "Legs · moyen", "Push · moyen", "Pull · moyen"), plan.days.map { it.name })
        assertTrue(plan.days[0].items.single().amrap)
        assertFalse(plan.days[3].items.single().amrap)          // léger
        assertEquals(70.0, plan.days[3].items.single().percent!!, 0.0)
        assertEquals(12, plan.days[3].items.single().let { it.sets * it.reps })   // bas de la zone moyenne
        plan.days.zipWithNext().forEach { (a, b) ->
            assertTrue(a.items.map { it.exercise.id }.intersect(b.items.map { it.exercise.id }.toSet()).isEmpty())
        }
        assertNull(plan.warning)
    }

    @Test
    fun `a user layout drives the days and the wave per family`() {
        // « pull, push, legs, push » : push passe deux fois (lourd puis léger), pull et legs une fois (lourd).
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(deadlift, bench, pull), layout = listOf(L, P, G, P)) { emptyList() }
        assertEquals(listOf("Pull · lourd", "Push · lourd", "Legs · lourd", "Push · léger"), plan.days.map { it.name })
        assertEquals(pull, plan.days[0].items.single().exercise)
        assertEquals(deadlift, plan.days[2].items.single().exercise)
        assertEquals(70.0, plan.days[3].items.single().percent!!, 0.0)
        assertNull(plan.warning)
    }

    @Test
    fun `layout warnings cover consecutive families, missing families and extra passes`() {
        val twice = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench, pull), layout = listOf(P, P, L)) { emptyList() }
        assertTrue(twice.warning!!.contains("même famille"))
        val missing = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench, pull, squat), layout = listOf(P, L)) { emptyList() }
        assertTrue(missing.warning!!.contains("legs"))
        assertEquals(2, missing.days.size)
        val extra = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench, pull), layout = listOf(P, L, P, L, P, L, P)) { emptyList() }
        assertEquals(6, extra.days.size)                        // chaque famille passe trois fois au plus
        assertTrue(extra.warning!!.contains("plus de trois fois"))
    }

    @Test
    fun `a single family cannot alternate and says so`() {
        val incline = plan(6, "Développé incliné", Muscle.PECTORAUX)
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench, incline)) { emptyList() }
        assertEquals(3, plan.days.size)                         // push lourd, léger, moyen d'affilée
        assertTrue(plan.warning!!.contains("même famille"))
        assertTrue(Coach.plan(StrengthLevel.DEBUTANT, emptyList()) { emptyList() }.days.isEmpty())
    }

    @Test
    fun `the deadlift is dosed at the bottom of the zone on heavy days and replaced on light days`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(deadlift, bench), { if (it == deadlift) romanian else null }) { emptyList() }
        val legs = plan.days.filter { it.name.startsWith("Legs") }
        val heavy = legs[0].items.first()
        assertEquals(deadlift, heavy.exercise)
        assertEquals(10, heavy.sets * heavy.reps)               // bas de la fourchette 10–20 à 85 %
        assertFalse(heavy.amrap)                                // jamais de série au max au soulevé de terre
        assertEquals(1, legs[0].items.size)                     // sans complément connu, il reste seul
        val light = legs[1].items.first()
        assertEquals(romanian, light.exercise)                  // variante le jour léger, à charge libre
        assertNull(light.percent)
        assertEquals(8, light.reps)
        assertFalse(light.amrap)
        val medium = legs[2].items.first()
        assertEquals(deadlift, medium.exercise)
        assertEquals(12, medium.sets * medium.reps)             // 3 × 4
        // Le roumain qui remplace le soulevé de terre ne revient pas en complément du même jour.
        val withComplements = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(deadlift, bench), { if (it == deadlift) romanian else null }) {
            if (it == deadlift) listOf(squat, romanian) else emptyList()
        }
        val lightLegs = withComplements.days.filter { it.name.startsWith("Legs") }[1]
        assertEquals(listOf(romanian, squat), lightLegs.items.map { it.exercise })
    }

    @Test
    fun `a heavy day with a single lift gets its main complement in 3 x 6`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(deadlift, bench), { if (it == deadlift) romanian else null }) {
            if (it == deadlift) listOf(squat, romanian) else emptyList()
        }
        val heavyLegs = plan.days.first { it.name == "Legs · lourd" }
        assertEquals(listOf(deadlift, squat), heavyLegs.items.map { it.exercise })
        val extra = heavyLegs.items[1]
        assertEquals(3, extra.sets); assertEquals(6, extra.reps); assertNull(extra.percent); assertFalse(extra.amrap)
        // Un jour lourd à deux mouvements ne reçoit rien.
        val two = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench, ohp)) { listOf(dips) }
        assertEquals(2, two.days.first { it.name == "Push · lourd" }.items.size)
    }

    @Test
    fun `assistance takes one complement per lift and never a main lift`() {
        val lat = plan(14, "Tirage vertical", Muscle.DOS)
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench, pull, squat)) {
            when (it) { bench -> listOf(ohp, dips, squat); pull -> listOf(row, dbRow, lat); else -> emptyList() }
        }
        val lightPush = plan.days.first { it.name == "Push · léger" }
        assertEquals(listOf(bench, ohp), lightPush.items.map { it.exercise })          // le squat, objectif, n'est pas un complément
        val mediumPush = plan.days.first { it.name == "Push · moyen" }
        assertEquals(listOf(bench, dips), mediumPush.items.map { it.exercise })
        val lightPull = plan.days.first { it.name == "Pull · léger" }
        assertEquals(listOf(pull, row), lightPull.items.map { it.exercise })            // toujours un rowing pour un tirage
        val mediumPull = plan.days.first { it.name == "Pull · moyen" }
        assertEquals(listOf(pull, dbRow), mediumPull.items.map { it.exercise })
        assertTrue(lightPush.items.drop(1).all { it.sets == 3 && it.reps == 8 && it.percent == null })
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

class TargetDurationTest {
    private val squat = plan(1, "Squat", Muscle.QUADRICEPS)
    private val bench = plan(2, "Développé couché", Muscle.PECTORAUX)
    private val extras = (20L..30L).map { plan(it, "Push $it", Muscle.PECTORAUX) }
    private val legExtras = (40L..50L).map { plan(it, "Legs $it", Muscle.QUADRICEPS) }

    @Test
    fun `days are filled with family exercises up to the target duration`() {
        val plan = Coach.plan(
            StrengthLevel.INTERMEDIAIRE, listOf(squat, bench), targetMinutes = 60,
            fallbackFor = { if (it == squat) legExtras else extras }
        ) { emptyList() }
        assertNull(plan.warning)
        plan.days.forEach { day ->
            // Le jour léger reste court, à la moitié de la cible ; les autres s'en approchent.
            val range = if (day.name.endsWith("léger")) 20..40 else 50..70
            assertTrue(day.estimatedMinutes in range, "${day.name} ${day.estimatedMinutes} min")
            assertTrue(day.items.size > 1)
        }
    }

    @Test
    fun `without a target the days keep their minimal dose`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(squat, bench), fallbackFor = { extras }) { emptyList() }
        assertTrue(plan.days.all { it.items.size == 1 })
    }

    @Test
    fun `a short catalogue leaves days short and says so`() {
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(squat, bench), targetMinutes = 90) { emptyList() }
        assertTrue(plan.warning!!.contains("90 min"))
    }

    private val pull = plan(12, "Tractions", Muscle.DOS)

    @Test
    fun `a sustained wave replaces the light day by a second medium day for that family only`() {
        val plan = Coach.plan(
            StrengthLevel.INTERMEDIAIRE, listOf(bench, pull),
            waves = mapOf(Prilepin.Split.PUSH to Prilepin.Wave.SOUTENUE)
        ) { emptyList() }
        assertEquals(listOf("Push · lourd", "Pull · lourd", "Push · moyen", "Pull · léger", "Push · moyen", "Pull · moyen"), plan.days.map { it.name })
        assertEquals(75.0, plan.days[2].items.single().percent!!, 0.0)
        assertEquals(75.0, plan.days[4].items.single().percent!!, 0.0)
        assertEquals(70.0, plan.days[3].items.single().percent!!, 0.0)
    }

    @Test
    fun `a light day is only filled to half the target and never reported short`() {
        val extras = (20L..30L).map { plan(it, "Push $it", Muscle.PECTORAUX) }
        val plan = Coach.plan(StrengthLevel.INTERMEDIAIRE, listOf(bench), targetMinutes = 60, fallbackFor = { extras }) { emptyList() }
        val light = plan.days.first { it.name.endsWith("léger") }
        val medium = plan.days.first { it.name.endsWith("moyen") }
        assertTrue(light.estimatedMinutes <= 40, "léger ${light.estimatedMinutes}")
        assertTrue(medium.estimatedMinutes >= 50, "moyen ${medium.estimatedMinutes}")
        assertTrue(plan.warning?.contains("léger") != true)
    }
}
