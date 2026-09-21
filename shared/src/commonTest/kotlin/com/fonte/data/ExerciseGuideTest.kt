package com.fonte.data

import com.fonte.i18n.Lang
import com.fonte.i18n.S
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExerciseGuideTest {
    @AfterTest
    fun reset() { S.lang = Lang.FR }

    @Test
    fun `every catalogue exercise has a complete guide`() {
        for (entry in Catalogue.ENTRIES) {
            val guide = ExerciseGuides.forKey(entry.key)
            assertNotNull(guide, entry.key)
            assertTrue(guide.primary.isNotEmpty(), entry.key)
            assertTrue(guide.steps.size >= 3, entry.key)
            assertTrue(guide.mistakes.size >= 2, entry.key)
            assertTrue(guide.steps.all { it.endsWith(".") }, entry.key)
        }
    }

    @Test
    fun `user exercises have no guide`() {
        assertNull(ExerciseGuides.forKey(null))
        assertNull(ExerciseGuides.forKey("pistol_squat"))
        assertEquals("Quadriceps, Fessiers · secondaires : ischios, dos, abdos", ExerciseGuides.forKey(Catalogue.SQUAT)!!.musclesLabel)
    }
}

class CatalogueTest {
    @AfterTest
    fun reset() { S.lang = Lang.FR }

    @Test
    fun `every entry has a french and an english name, all distinct`() {
        val fr = Catalogue.ENTRIES.map { Catalogue.frenchName(it.key) }
        assertEquals(fr.size, fr.map { it.lowercase() }.toSet().size)
        S.lang = Lang.EN
        val en = Catalogue.ENTRIES.map { Catalogue.displayName(it.key) }
        assertEquals(en.size, en.map { it.lowercase() }.toSet().size)
        assertTrue(en.none { it == Catalogue.frenchName(Catalogue.BENCH_PRESS) })
    }

    @Test
    fun `the shown name follows the language unless the user renamed the exercise`() {
        assertEquals("Développé couché", Catalogue.shownName(Catalogue.BENCH_PRESS, "Développé couché"))
        S.lang = Lang.EN
        assertEquals("Bench press", Catalogue.shownName(Catalogue.BENCH_PRESS, "Développé couché"))
        assertEquals("DC", Catalogue.shownName(Catalogue.BENCH_PRESS, "DC"))
        assertEquals("Face pull", Catalogue.shownName(null, "Face pull"))
    }

    @Test
    fun `a name typed in any language finds the catalogue key`() {
        assertEquals(Catalogue.BENCH_PRESS, Catalogue.keyForName("développé couché"))
        assertEquals(Catalogue.BENCH_PRESS, Catalogue.keyForName("Bench press"))
        assertEquals(Catalogue.HAMMER_CURL, Catalogue.keyForName("Hammer curl"))
        assertNull(Catalogue.keyForName("Pistol squat"))
        assertNull(Catalogue.keyForName("  "))
    }
}

class VideoUrlTest {
    @Test
    fun `the video link is a YouTube search on the movement, without the english alias`() {
        assertEquals(
            "https://www.youtube.com/results?search_query=Squat+technique+musculation",
            ExerciseGuides.videoSearchUrl("Squat")
        )
        assertEquals(
            "https://www.youtube.com/results?search_query=D%C3%A9velopp%C3%A9+couch%C3%A9+prise+serr%C3%A9e+technique+musculation",
            ExerciseGuides.videoSearchUrl("Développé couché prise serrée (close-grip bench)")
        )
    }
}
