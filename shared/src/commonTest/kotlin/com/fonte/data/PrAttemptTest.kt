package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PrAttemptTest {
    @Test
    fun `beaten only when at least as heavy and at least as many reps, with more on one side`() {
        assertEquals(AttemptOutcome.BATTU, PrAttempt.outcomeOf(10, 0.0, 11, 0.0))
        assertEquals(AttemptOutcome.BATTU, PrAttempt.outcomeOf(5, 80.0, 5, 82.5))
        assertEquals(AttemptOutcome.EGALE, PrAttempt.outcomeOf(10, 0.0, 10, 0.0))
        assertEquals(AttemptOutcome.MANQUE, PrAttempt.outcomeOf(10, 0.0, 9, 0.0))
        // Plus de reps mais moins lourd : ce n'est pas le même record.
        assertEquals(AttemptOutcome.MANQUE, PrAttempt.outcomeOf(5, 80.0, 8, 70.0))
        assertEquals(AttemptOutcome.MANQUE, PrAttempt.outcomeOf(5, 80.0, 0, 80.0))
    }

    @Test
    fun `every failure type has a label and a detail in both languages`() {
        for (type in FailureType.entries) {
            assertTrue(com.fonte.i18n.Fr.strings.containsKey("echec_${type.key}"), type.key)
            assertTrue(com.fonte.i18n.Fr.strings.containsKey("echec_${type.key}_detail"), type.key)
            assertTrue(com.fonte.i18n.En.strings.containsKey("echec_${type.key}"), type.key)
            assertNotNull(FailureType.fromKey(type.key))
        }
        assertEquals(null, FailureType.fromKey("inconnu"))
    }

    @Test
    fun `labels read as a set`() {
        assertEquals("25 kg × 3", PrAttempt.setLabel(25.0, 3))
        assertEquals("poids du corps × 12", PrAttempt.setLabel(0.0, 12))
    }
}
