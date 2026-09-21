package com.fonte

import com.fonte.i18n.En
import com.fonte.i18n.Fr
import com.fonte.i18n.Lang
import com.fonte.i18n.S
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class I18nTest {
    @AfterTest
    fun reset() { S.lang = Lang.FR }

    @Test
    fun everyFrenchKeyHasAnEnglishText() {
        val missing = Fr.strings.keys.filter { it !in En.strings }
        assertTrue(missing.isEmpty(), "Clés sans anglais : $missing")
        val extra = En.strings.keys.filter { it !in Fr.strings }
        assertTrue(extra.isEmpty(), "Clés anglaises orphelines : $extra")
    }

    @Test
    fun placeholdersMatchBetweenLanguages() {
        val re = Regex("\\{\\d}")
        for ((k, fr) in Fr.strings) {
            val en = En.strings.getValue(k)
            assertEquals(re.findAll(fr).map { it.value }.toSet(), re.findAll(en).map { it.value }.toSet(), "Paramètres différents pour $k")
        }
    }

    @Test
    fun lookupAndFormatting() {
        S.lang = Lang.FR
        assertEquals("Peser", S.t("peser"))
        assertEquals("Dernière pesée : 80 kg le 3 mai", S.f("derniere_pesee_kg_le", 80, "3 mai"))
        S.lang = Lang.EN
        assertEquals("Weigh in", S.t("peser"))
        assertEquals("cle_inconnue", S.t("cle_inconnue"))
    }

    @Test
    fun pluralsFollowTheLanguage() {
        S.lang = Lang.FR
        assertEquals("jour", S.p("jours", 0))
        assertEquals("jour", S.p("jours", 1))
        assertEquals("jours", S.p("jours", 2))
        S.lang = Lang.EN
        assertEquals("days", S.p("jours", 0))
        assertEquals("day", S.p("jours", 1))
        assertEquals("days", S.p("jours", 2))
    }

    @Test
    fun languageFromSystemCode() {
        assertEquals(Lang.EN, Lang.fromCode("en-US"))
        assertEquals(Lang.FR, Lang.fromCode("fr_FR"))
        assertEquals(Lang.FR, Lang.fromCode("fa"))
        assertEquals(Lang.FR, Lang.fromCode(null))
    }
}
