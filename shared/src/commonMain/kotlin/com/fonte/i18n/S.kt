package com.fonte.i18n

/**
 * Les textes de l'app, dans la langue choisie. Un fichier par langue ([Fr], [En]) ;
 * le français fait foi et sert de repli quand une clé manque ailleurs.
 *
 * Accès synchrone depuis n'importe où (écrans, calculs, export) : la langue est
 * fixée au démarrage d'après le système, puis reste stable pour la session.
 * Les paramètres se notent `{0}`, `{1}`… dans le texte.
 */
enum class Lang(val code: String) { FR("fr"), EN("en");
    companion object {
        fun fromCode(code: String?): Lang = entries.firstOrNull { code?.lowercase()?.startsWith(it.code) == true } ?: FR
    }
}

object S {
    var lang: Lang = Lang.FR

    /** Séparateur décimal : virgule en français, point en anglais. */
    val decimal: Char get() = if (lang == Lang.FR) ',' else '.'

    /** Séparateur des milliers : espace en français, virgule en anglais. */
    val thousands: String get() = if (lang == Lang.FR) " " else ","

    private fun table(): Map<String, String> = when (lang) {
        Lang.FR -> Fr.strings
        Lang.EN -> En.strings
    }

    /** Le texte de la clé, en français si la langue courante ne l'a pas. */
    /** Toutes les traductions d'une clé, dans toutes les langues : pour reconnaître une saisie. */
    fun allTranslations(key: String): List<String> = listOfNotNull(Fr.strings[key], En.strings[key])

    fun t(key: String): String = table()[key] ?: Fr.strings[key] ?: key

    /** Le texte avec ses paramètres remplacés. */
    fun f(key: String, vararg args: Any?): String {
        var out = t(key)
        args.forEachIndexed { i, a -> out = out.replace("{$i}", a?.toString() ?: "") }
        return out
    }

    /**
     * Singulier ou pluriel : la clé `key_one` sous 2, `key_other` sinon, avec `{0}`
     * pour le nombre. Le français et l'anglais partagent ce seuil.
     */
    /** Pluriel : le français garde le singulier pour 0 et 1, l'anglais pour 1 seulement. */
    fun p(key: String, n: Int): String {
        val plural = when (lang) {
            Lang.FR -> n > 1 || n < -1
            Lang.EN -> n != 1 && n != -1
        }
        return f(if (plural) "${key}_other" else "${key}_one", n)
    }
}
