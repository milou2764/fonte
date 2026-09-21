package com.fonte.data

import com.fonte.i18n.En
import com.fonte.i18n.Fr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiftsTest {
    private val remediable = FailureType.entries.filter { Remedy.applies(it) }

    @Test
    fun `each key lift has five criteria for a valid rep, in both languages`() {
        for (lift in Lifts.KEY_LIFTS) {
            assertEquals(5, Lifts.criteria(lift).size, lift)
            for (i in 1..5) assertTrue(En.strings.containsKey("crit_${lift}_$i"), "$lift $i en")
        }
        assertEquals(3, Lifts.criteria("curl_barre_inconnu").size)
    }

    @Test
    fun `each remediable cause has a detail written for every lift except pull-ups`() {
        for (lift in Lifts.KEY_LIFTS.filter { it != Catalogue.PULL_UPS }) {
            for (type in remediable) {
                val key = "echec_${type.key}_${lift}_detail"
                assertTrue(Fr.strings.containsKey(key), key)
                assertTrue(En.strings.containsKey(key), "$key en")
                assertTrue(Lifts.failureDetail(type, lift) != type.detail, key)
            }
        }
        // Les tractions gardent le détail générique, écrit pour elles.
        assertEquals(FailureType.PREHENSION.detail, Lifts.failureDetail(FailureType.PREHENSION, Catalogue.PULL_UPS))
    }

    @Test
    fun `each lift has its own warm-up and a remedy for every remediable cause`() {
        val families = mapOf(
            Catalogue.PULL_UPS to Warmup.Family.PULL, Catalogue.BENCH_PRESS to Warmup.Family.PUSH,
            Catalogue.SQUAT to Warmup.Family.LEGS, Catalogue.DEADLIFT to Warmup.Family.LEGS, Catalogue.PUSH_UPS to Warmup.Family.PUSH
        )
        for ((lift, family) in families) {
            val bodyweight = lift == Catalogue.PULL_UPS || lift == Catalogue.PUSH_UPS
            val plan = Warmup.plan(family, bodyweight, 12, if (bodyweight) 0.0 else 100.0, lift)
            assertEquals(5, plan.size, lift)
            assertTrue(plan.all { it.steps.isNotEmpty() && it.steps.none { s -> s.startsWith("ech_") } }, lift)
            for (type in remediable) {
                val lines = Remedy.lines(type, family, 12, if (bodyweight) 0.0 else 100.0, bodyweight, lift)
                assertTrue(lines.isNotEmpty(), "$lift ${type.key}")
                assertTrue(lines.size <= 2, "$lift ${type.key}")
                assertTrue(lines.all { it.onTarget || Catalogue.entry(it.exerciseKey!!) != null }, "$lift ${type.key}")
            }
        }
    }

    @Test
    fun `the deadlift warm-up stops at 85 percent, the others at 90`() {
        val dl = Warmup.approach(false, 1, 200.0, Catalogue.DEADLIFT)
        assertTrue(dl[3].startsWith("170 kg × 1 (85 %"), dl[3])
        val squat = Warmup.approach(false, 1, 200.0, Catalogue.SQUAT)
        assertTrue(squat[3].startsWith("180 kg × 1 (90 %"), squat[3])
    }
}
