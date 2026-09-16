package com.fonte.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExerciseGuideTest {
    private val seed = listOf(
        "Développé couché", "Développé couché avec pause", "Développé couché prise serrée (close-grip bench)", "Développé incliné", "Développé militaire", "Développé haltères", "Écarté poulie", "Dips", "Pompes",
        "Tractions", "Rowing barre", "Rowing haltère", "Tirage vertical", "Tirage horizontal", "Soulevé de terre",
        "Soulevé de terre roumain", "Squat", "Presse à cuisses", "Fentes", "Leg extension", "Leg curl", "Mollets debout",
        "Hip thrust", "Curl barre", "Curl haltères", "Curl marteau (hammer curl)", "Curl biceps à la poulie",
        "Extension triceps poulie", "Barre au front", "Élévations latérales", "Oiseau", "Shrug", "Gainage", "Crunch", "Relevé de jambes"
    )

    @Test
    fun `every seed exercise has a complete guide`() {
        for (name in seed) {
            val guide = ExerciseGuides.forName(name)
            assertNotNull(guide, name)
            assertTrue(guide.primary.isNotEmpty(), name)
            assertTrue(guide.steps.size >= 3, name)
            assertTrue(guide.mistakes.size >= 2, name)
            assertTrue(guide.steps.all { it.endsWith(".") }, name)
        }
    }

    @Test
    fun `lookup ignores case and spaces, user exercises have none`() {
        assertNotNull(ExerciseGuides.forName("  squat "))
        assertNull(ExerciseGuides.forName("Face pull"))
        assertEquals("Quadriceps, Fessiers · secondaires : ischios, dos, abdos", ExerciseGuides.forName("Squat")!!.musclesLabel)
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
