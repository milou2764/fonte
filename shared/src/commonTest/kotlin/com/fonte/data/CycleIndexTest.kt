package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals

class CycleIndexTest {
    @Test
    fun `today's session does not move the cycle, even when it completes one`() {
        // Programme de 3 jours, 5 séances avant aujourd'hui : cycle 1 (le deuxième).
        val before = listOf("2026-10-01", "2026-10-03", "2026-10-05", "2026-10-08", "2026-10-10")
        assertEquals(1, Coach.cycleIndex(before, "2026-10-12", 3))
        // La séance du jour, rattachée à sa première série, boucle le cycle : la phase
        // du jour ne doit pas basculer pour autant.
        assertEquals(1, Coach.cycleIndex(before + "2026-10-12", "2026-10-12", 3))
        // Le lendemain, elle compte : on passe au cycle suivant.
        assertEquals(2, Coach.cycleIndex(before + "2026-10-12", "2026-10-13", 3))
    }

    @Test
    fun `an empty program stays at the first cycle`() {
        assertEquals(0, Coach.cycleIndex(listOf("2026-10-01"), "2026-10-12", 0))
    }
}
