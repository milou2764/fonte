package com.fonte.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SupersetsTest {
    private fun line(id: Long, exerciseId: Long, key: String? = null, sets: Int = 3) =
        item(exerciseId = exerciseId, sets = sets, reps = 8).copy(id = id, exerciseKey = key, restSeconds = 90)

    private val muscles = mapOf(
        1L to Muscle.PECTORAUX, 2L to Muscle.DOS, 3L to Muscle.TRICEPS, 4L to Muscle.BICEPS,
        5L to Muscle.EPAULES, 6L to Muscle.QUADRICEPS, 7L to Muscle.ISCHIOS, 8L to Muscle.TRICEPS
    )

    @Test
    fun `antagonists and non competing muscles pair, competing ones do not`() {
        assertTrue(Supersets.compatible(Muscle.PECTORAUX, Muscle.DOS))
        assertTrue(Supersets.compatible(Muscle.QUADRICEPS, Muscle.ISCHIOS))
        assertTrue(Supersets.compatible(Muscle.EPAULES, Muscle.TRICEPS))
        assertTrue(Supersets.compatible(Muscle.BICEPS, Muscle.QUADRICEPS))
        // Les pectoraux poussent avec les triceps et les épaules ; le dos tire avec les biceps.
        assertFalse(Supersets.compatible(Muscle.PECTORAUX, Muscle.TRICEPS))
        assertFalse(Supersets.compatible(Muscle.PECTORAUX, Muscle.EPAULES))
        assertFalse(Supersets.compatible(Muscle.DOS, Muscle.BICEPS))
        assertFalse(Supersets.compatible(Muscle.TRICEPS, Muscle.TRICEPS))
    }

    @Test
    fun `a pair sits side by side with one letter, antagonists first`() {
        val main = item(exerciseId = 9, sets = 5, reps = 3, percent = 85.0).copy(id = 10)
        val day = ProgramDay(1, 1, 1, null, listOf(main, line(11, 3), line(12, 1), line(13, 5), line(14, 4)))
        val paired = Supersets.pair(day, emptySet(), muscles::get)
        // Triceps + biceps (antagonistes), puis pectoraux + épaules ne vont pas ensemble : seuls.
        assertEquals(listOf(10L, 11L, 14L, 12L, 13L), paired.items.map { it.id })
        assertEquals(listOf(null, 'A', 'A', null, null), paired.items.map { it.superset })
    }

    @Test
    fun `goals, remedies and big lifts stay alone`() {
        val squat = line(10, 6, Catalogue.SQUAT)
        val day = ProgramDay(1, 1, 1, null, listOf(squat, line(12, 7), line(13, 6).copy(id = 13), line(14, 7).copy(remedy = "blocage|9")))
        // Le squat en charge libre reste un grand mouvement ; l'objectif et le remède restent seuls.
        val paired = Supersets.pair(day, goalIds = setOf(6L), muscleOf = muscles::get)
        assertTrue(paired.items.all { it.superset == null })
    }

    @Test
    fun `a heavy variant pairs only with its antagonist`() {
        // Le jour legs de l'usager : roumain (ischios) et leg extension (quadriceps).
        val rdl = line(11, 7, Catalogue.ROMANIAN_DEADLIFT)
        val legs = ProgramDay(1, 1, 1, null, listOf(rdl, line(12, 6, Catalogue.LEG_EXTENSION)))
        assertEquals(listOf('A', 'A'), Supersets.pair(legs, emptySet(), muscles::get).items.map { it.superset })
        // Le couché avec pause et un leg extension (haut et bas : compatibles, pas antagonistes) : chacun seul.
        val push = ProgramDay(1, 1, 1, null, listOf(line(11, 1, Catalogue.PAUSED_BENCH_PRESS), line(12, 6)))
        assertTrue(Supersets.pair(push, emptySet(), muscles::get).items.all { it.superset == null })
    }

    @Test
    fun `a press does not pair with the muscles that help it`() {
        // Développé militaire (épaules) et triceps poulie : le militaire fatigue les triceps.
        val press = line(11, 5, Catalogue.OVERHEAD_PRESS)
        val day = ProgramDay(1, 1, 1, null, listOf(press, line(12, 3)))
        assertTrue(Supersets.pair(day, emptySet(), muscles::get).items.all { it.superset == null })
        // Des élévations (épaules, sans clé de développé) et le triceps poulie : oui.
        val raises = ProgramDay(1, 1, 1, null, listOf(line(11, 5), line(12, 3)))
        assertEquals(listOf('A', 'A'), Supersets.pair(raises, emptySet(), muscles::get).items.map { it.superset })
    }

    @Test
    fun `within a superset, the first set hands over quickly, the second rests`() {
        val day = Supersets.pair(ProgramDay(1, 1, 1, null, listOf(line(11, 3), line(12, 4))), emptySet(), muscles::get)
        val (a, b) = day.items
        val afterA = listOf(set(1, 3, 8, 30.0))
        assertEquals(Supersets.SWITCH_SECONDS, Supersets.restAfter(a, day, afterA, 90))
        val afterB = afterA + set(2, 4, 8, 15.0)
        assertEquals(90, Supersets.restAfter(b, day, afterB, 90))
        // La série suivante suit l'alternance : A, B, A…
        assertEquals(12L, SessionFlow.next(day, afterA) { 30.0 }!!.item.id)
        assertEquals(11L, SessionFlow.next(day, afterB) { 30.0 }!!.item.id)
        // B fini avant A : plus de passage rapide, la récup normale.
        val bDone = (1..3).map { set(it.toLong(), 4, 8, 15.0) } + set(9, 3, 8, 30.0)
        assertEquals(90, Supersets.restAfter(a, day, bDone, 90))
    }

    @Test
    fun `a superset shortens the estimated session`() {
        val apart = ProgramDay(1, 1, 1, null, listOf(line(11, 3), line(12, 4)))
        val paired = Supersets.pair(apart, emptySet(), muscles::get)
        assertTrue(paired.estimatedMinutes < apart.estimatedMinutes, "${paired.estimatedMinutes} vs ${apart.estimatedMinutes}")
    }
}

class SessionFlowTest {
    @Test
    fun `the next set is the first unfinished line, with its load and number`() {
        val bench = item(exerciseId = 1, sets = 5, reps = 3, percent = 85.0, strength = strength(1, 100.0)).copy(id = 10, exerciseName = "Couché")
        val day = ProgramDay(1, 1, 1, null, listOf(bench))
        val next = SessionFlow.next(day, listOf(set(1, 1, 3, 85.0), set(2, 1, 3, 85.0))) { it.resolvedWeight }!!
        assertEquals(3, next.index)
        assertEquals(85.0, next.weight)
        assertTrue(next.loggable)
        assertTrue(next.label.plain().startsWith("Couché · 85 kg × 3 · série 3/5"), next.label)
    }

    @Test
    fun `the last set of an exercise has its own signal`() {
        val bench = item(exerciseId = 1, sets = 3, reps = 3, percent = 85.0, strength = strength(1, 100.0)).copy(id = 10)
        val day = ProgramDay(1, 1, 1, null, listOf(bench))
        val second = SessionFlow.next(day, listOf(set(1, 1, 3, 85.0))) { it.resolvedWeight }
        val last = SessionFlow.next(day, listOf(set(1, 1, 3, 85.0), set(2, 1, 3, 85.0))) { it.resolvedWeight }
        assertEquals(com.fonte.platform.Chime.SERIE, com.fonte.platform.Chime.announcing(second))
        assertEquals(com.fonte.platform.Chime.DERNIERE, com.fonte.platform.Chime.announcing(last))
        assertEquals(3, com.fonte.platform.Chime.DERNIERE.beeps)
        // Rien de prévu (séance libre, tout fait) : le signal ordinaire.
        assertEquals(com.fonte.platform.Chime.SERIE, com.fonte.platform.Chime.announcing(null))
    }

    @Test
    fun `a max set or an unknown load is not logged from the notification`() {
        val bench = item(exerciseId = 1, sets = 2, reps = 3, percent = 85.0, strength = strength(1, 100.0)).copy(id = 10, amrap = true)
        val day = ProgramDay(1, 1, 1, null, listOf(bench))
        val atMax = SessionFlow.next(day, listOf(set(1, 1, 3, 85.0))) { it.resolvedWeight }!!
        assertTrue(atMax.atMax)
        assertFalse(atMax.loggable)
        val free = ProgramDay(1, 1, 1, null, listOf(item(exerciseId = 2, sets = 3, reps = 8).copy(id = 11)))
        assertFalse(SessionFlow.next(free, emptyList()) { null }!!.loggable)
        assertNull(SessionFlow.next(day, listOf(set(1, 1, 3, 85.0), set(2, 1, 5, 85.0))) { it.resolvedWeight })
    }
}

class CreatineTest {
    private fun at(s: String) = LocalDateTime.parse(s)

    @Test
    fun `the reminder is tonight when missing, otherwise tomorrow`() {
        assertEquals(at("2026-10-30T20:00"), Creatine.nextReminder(at("2026-10-30T09:15"), 20, takenToday = false))
        assertEquals(at("2026-10-31T20:00"), Creatine.nextReminder(at("2026-10-30T09:15"), 20, takenToday = true))
        // L'heure est passée sans prise : le rappel est parti, le prochain est demain.
        assertEquals(at("2026-10-31T20:00"), Creatine.nextReminder(at("2026-10-30T20:00"), 20, takenToday = false))
    }

    @Test
    fun `the streak counts back from today, or from yesterday while today is pending`() {
        val d = { s: String -> LocalDate.parse(s) }
        val days = setOf(d("2026-10-27"), d("2026-10-28"), d("2026-10-29"))
        assertEquals(3, Creatine.streak(days, d("2026-10-30")))
        assertEquals(4, Creatine.streak(days + d("2026-10-30"), d("2026-10-30")))
        assertEquals(0, Creatine.streak(days, d("2026-11-01")))
    }
}
