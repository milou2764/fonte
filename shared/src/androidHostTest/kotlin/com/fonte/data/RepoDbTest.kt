package com.fonte.data

import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Repo sur une vraie base SQLite, neuve à chaque test : les calculs qui lisent la base
 * (cycle, jour proposé, séances vides, référence de force) sont là où les bugs se sont
 * cachés, faute de tests.
 */
class RepoDbTest {
    private val today = today()
    private fun ago(days: Int) = today.minusDays(days.toLong()).toString()

    @BeforeTest
    fun freshDatabase() {
        val file = File.createTempFile("fonte-test", ".db").apply { delete(); deleteOnExit() }
        Repo.openForTest(file.absolutePath)
    }

    private fun squat(): Long = assertNotNull(Repo.exerciseIdByKey(Catalogue.SQUAT))

    /** Un programme périodisé de deux jours, le squat en % au premier. */
    private fun program(): Program {
        val id = Repo.createProgram("Test", periodized = true)
        val first = Repo.program(id)!!.days.first()
        Repo.saveProgramItem(first.id, null, squat(), sets = 5, reps = 4, percent = 85.0, weight = null)
        Repo.addProgramDay(id)
        Repo.setActiveProgram(id)
        return Repo.program(id)!!
    }

    /** Une séance au jour [day], rattachée au jour de programme [dayId], avec ou sans série. */
    private fun session(day: String, dayId: Long?, withSet: Boolean = true): Long {
        val id = Repo.openSessionFor(day)
        if (dayId != null) Repo.setSessionProgramDay(id, dayId)
        if (withSet) Repo.addSet(id, squat(), 5, 100.0, 180)
        return id
    }

    @Test
    fun `the cycle counts neither today's session nor empty ones`() {
        val p = program()
        val (d1, d2) = p.days.map { it.id }
        // Trois séances faites sur un programme de deux jours : cycle 1, à une séance du suivant.
        session(ago(6), d1)
        session(ago(4), d2)
        session(ago(3), d1)
        assertEquals(1, Repo.cycleIndex(p))
        // Une séance ouverte puis annulée, rattachée au jour : elle ne boucle pas le cycle.
        session(ago(2), d2, withSet = false)
        assertEquals(1, Repo.cycleIndex(p))
        // La séance du jour, rattachée dès sa première série, ne le boucle pas non plus
        // (c'était le bug : la phase basculait en pleine séance).
        session(today.toString(), d2)
        assertEquals(1, Repo.cycleIndex(p))
    }

    @Test
    fun `the next day follows the last day actually trained`() {
        val p = program()
        val (d1, d2) = p.days.map { it.id }
        session(ago(5), d1)
        assertEquals(d2, Repo.nextProgramDay(p)?.id)
        // Une séance vide rattachée au jour 2 ne fait pas avancer l'ordre.
        session(ago(4), d2, withSet = false)
        assertEquals(d2, Repo.nextProgramDay(p)?.id)
    }

    @Test
    fun `today's first set does not move the proposed day`() {
        val p = program()
        val (d1, d2) = p.days.map { it.id }
        session(ago(5), d1)
        assertEquals(d2, Repo.nextProgramDay(p)?.id)
        // La séance du jour commence sur le jour 2 : le jour proposé reste le 2, pas le suivant
        // (c'était le bug : le bandeau « reposé » disparaissait à la première série).
        session(today.toString(), d2)
        assertEquals(d2, Repo.nextProgramDay(p)?.id)
    }

    @Test
    fun `empty past sessions are purged, today's is kept`() {
        session(ago(3), null, withSet = false)
        val kept = session(ago(2), null)
        val todays = session(today.toString(), null, withSet = false)
        Repo.purgeEmptySessions()
        assertNull(Repo.sessionFor(ago(3)))
        assertEquals(kept, Repo.sessionFor(ago(2)))
        assertEquals(todays, Repo.sessionFor(today.toString()))
    }

    @Test
    fun `the reference counts the margin and rises only past 2,5 percent`() {
        val s = Repo.openSessionFor(today.toString())
        Repo.addSet(s, squat(), 5, 100.0, 180)
        assertEquals(116.7, Repo.strengthRef(squat())?.weight)
        // La même série, sans marge notée : rien ne bouge.
        val second = Repo.addSet(s, squat(), 5, 100.0, 180)
        assertEquals(116.7, Repo.strengthRef(squat())?.weight)
        // Une marge de 1 : 6 reps à l'échec, 120 kg, au-delà du seuil de 119,6 : la référence monte.
        Repo.setRir(second, 1)
        assertEquals(120.0, Repo.strengthRef(squat())?.weight)
        // Un 101 kg × 5 ensuite (117,8) ne dépasse pas 120 × 1,025 : rien ne bouge.
        Repo.addSet(s, squat(), 5, 101.0, 180)
        assertEquals(120.0, Repo.strengthRef(squat())?.weight)
    }

    @Test
    fun `the overload check compares the reference before and after the session`() {
        Repo.addSet(Repo.openSessionFor(ago(3)), squat(), 5, 100.0, 180)
        Thread.sleep(5)
        val s = Repo.openSessionFor(today.toString())
        Repo.addSet(s, squat(), 8, 100.0, 180)
        val check = Repo.overloadChecks(s).single()
        assertEquals(116.7, check.before)
        assertEquals(126.7, check.after)
        assertEquals(OverloadCheck.Status.RELEVEE, check.status)
        assertTrue(check.threshold!! > 116.7)
    }

    @Test
    fun `a swap replaces the line for today only, and can be undone`() {
        val p = program()
        val line = Repo.plannedDay(p)!!.items.single()
        val legPress = assertNotNull(Repo.exerciseIdByKey(Catalogue.LEG_PRESS))
        Repo.swapExercise(line.id, legPress)
        val swapped = Repo.plannedDay(p)!!.items.single()
        assertEquals(legPress, swapped.exerciseId)
        assertEquals(line.exerciseName, swapped.swappedFrom)
        assertEquals(5, swapped.effectiveSets)                      // la prescription reste
        assertTrue(Repo.swaps(ago(1)).isEmpty())                     // pour aujourd'hui seulement
        assertTrue(Repo.swapOptions(line, Repo.plannedDay(p)!!).none { it.id == legPress })
        Repo.swapExercise(line.id, null)
        assertEquals(squat(), Repo.plannedDay(p)!!.items.single().exerciseId)
    }

    @Test
    fun `creatine is ticked per day, and the new settings default to on`() {
        val profile = Repo.profile()
        assertTrue(profile.keepScreenOn && profile.supersets && profile.creatine)
        assertEquals(Creatine.DEFAULT_HOUR, profile.creatineHour)
        assertTrue(!Repo.creatineTaken())
        Repo.setCreatineTaken(true)
        assertTrue(Repo.creatineTaken())
        assertEquals(setOf(today), Repo.creatineDays())
        Repo.setCreatineTaken(false)
        assertTrue(Repo.creatineDays().isEmpty())
    }

    @Test
    fun `the command line reports read the same day as the screen`() {
        val p = program()
        val s = Repo.openSessionFor(today.toString())
        Repo.setSessionProgramDay(s, p.days.first().id)
        Repo.addSet(s, squat(), 4, 100.0, 180)
        val seance = CliReport.run("seance")
        assertTrue("Squat" in seance && "fait 1/5" in seance && "jour en cours" in seance, seance)
        assertTrue("Squat : 100×4" in CliReport.run("historique", "7"))
        assertTrue("Commande inconnue" in CliReport.run("rien"))
        // Les autres rapports tiennent sur une base presque vide.
        listOf("resume", "forces", "programme", "corps").forEach { assertTrue(CliReport.run(it).isNotBlank(), it) }
    }

    @Test
    fun `a set done from the notification follows the plan and attaches the session`() {
        val id = Repo.createProgram("Fixe")
        val first = Repo.program(id)!!.days.first()
        Repo.saveProgramItem(first.id, null, squat(), sets = 3, reps = 5, percent = null, weight = 100.0, restSeconds = 150)
        Repo.setActiveProgram(id)
        val s = Repo.openSessionFor(today.toString())
        assertEquals(1, Repo.nextSet()!!.index)
        val logged = assertNotNull(Repo.logNextSet())
        assertEquals(100.0, logged.done.weight)
        assertEquals(150, logged.restSeconds)
        assertEquals(2, logged.next!!.index)
        val set = Repo.sessionSets(s).single()
        assertEquals(5, set.reps)
        assertEquals(150, set.restSeconds)
        assertEquals(first.id, Repo.sessionProgramDayId(s))
    }
}
