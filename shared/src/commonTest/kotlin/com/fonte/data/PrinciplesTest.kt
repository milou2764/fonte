package com.fonte.data

import com.fonte.i18n.En
import com.fonte.i18n.Fr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PrinciplesTest {
    @Test
    fun `each principle has its four texts in both languages`() {
        for (p in Principles.ALL) {
            for (part in listOf("t", "r", "x", "f")) {
                val key = "princ_${p.id}_$part"
                assertTrue(Fr.strings.containsKey(key), "$key fr")
                assertTrue(En.strings.containsKey(key), "$key en")
            }
        }
    }

    @Test
    fun `ids are unique and every principle cites at least one source`() {
        assertEquals(Principles.ALL.size, Principles.ALL.map { it.id }.toSet().size)
        for (p in Principles.ALL) assertTrue(p.references.isNotEmpty(), p.id)
    }

    @Test
    fun `links point to PubMed or a DOI, well formed`() {
        val refs = Principles.ALL.flatMap { it.references }
        for (r in refs) {
            r.pmid?.let { assertTrue(it.all(Char::isDigit), "${r.title} pmid") }
            r.doi?.let { assertTrue(it.startsWith("10."), "${r.title} doi") }
            r.url?.let { assertTrue(it.startsWith("https://"), it) }
        }
        assertEquals("https://pubmed.ncbi.nlm.nih.gov/15064596/", refs.first { it.pmid == "15064596" }.url)
    }

    @Test
    fun `a principle not yet applied says so in its Fonte paragraph`() {
        for (p in Principles.ALL.filter { it.status == PrincipleStatus.A_VENIR }) {
            assertTrue(Fr.strings.getValue("princ_${p.id}_f").startsWith("Pas encore appliqué"), p.id)
        }
    }
}
