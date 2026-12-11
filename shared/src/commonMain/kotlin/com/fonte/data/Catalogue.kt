package com.fonte.data

import com.fonte.i18n.Fr
import com.fonte.i18n.S

/**
 * Le catalogue d'exercices livré avec l'app. Chaque entrée a une clé stable, la seule
 * chose que le code compare : le nom affiché vient de la table de traduction
 * (« ex_<clé> »), le nom rangé en base reste le nom français d'origine.
 *
 * Un exercice créé par l'usager n'a pas de clé : son nom est affiché tel quel.
 */
object Catalogue {

    data class Entry(val key: String, val muscle: Muscle, val equipment: Equipment)

    const val BENCH_PRESS = "bench_press"
    const val PAUSED_BENCH_PRESS = "paused_bench_press"
    const val CLOSE_GRIP_BENCH_PRESS = "close_grip_bench_press"
    const val INCLINE_BENCH_PRESS = "incline_bench_press"
    const val OVERHEAD_PRESS = "overhead_press"
    const val DUMBBELL_BENCH_PRESS = "dumbbell_bench_press"
    const val CABLE_FLY = "cable_fly"
    const val DIPS = "dips"
    const val PUSH_UPS = "push_ups"
    const val PULL_UPS = "pull_ups"
    const val BARBELL_ROW = "barbell_row"
    const val DUMBBELL_ROW = "dumbbell_row"
    const val LAT_PULLDOWN = "lat_pulldown"
    const val SEATED_ROW = "seated_row"
    const val DEADLIFT = "deadlift"
    const val ROMANIAN_DEADLIFT = "romanian_deadlift"
    const val SQUAT = "squat"
    const val LEG_PRESS = "leg_press"
    const val LUNGES = "lunges"
    const val LEG_EXTENSION = "leg_extension"
    const val LEG_CURL = "leg_curl"
    const val CALF_RAISE = "calf_raise"
    const val HIP_THRUST = "hip_thrust"
    const val BARBELL_CURL = "barbell_curl"
    const val DUMBBELL_CURL = "dumbbell_curl"
    const val HAMMER_CURL = "hammer_curl"
    const val CABLE_CURL = "cable_curl"
    const val TRICEPS_PUSHDOWN = "triceps_pushdown"
    const val SKULL_CRUSHER = "skull_crusher"
    const val LATERAL_RAISE = "lateral_raise"
    const val REAR_DELT_FLY = "rear_delt_fly"
    const val SHRUG = "shrug"
    const val PLANK = "plank"
    const val CRUNCH = "crunch"
    const val LEG_RAISE = "leg_raise"
    const val DEAD_HANG = "dead_hang"
    const val PAUSED_PULL_UP = "paused_pull_up"
    const val NEGATIVE_PULL_UP = "negative_pull_up"
    const val FACE_PULL = "face_pull"
    const val PAUSED_SQUAT = "paused_squat"
    const val PAUSED_DEADLIFT = "paused_deadlift"
    const val RACK_PULL = "rack_pull"
    const val PAUSED_PUSH_UP = "paused_push_up"

    val ENTRIES: List<Entry> = listOf(
        Entry(BENCH_PRESS, Muscle.PECTORAUX, Equipment.BARRE),
        Entry(PAUSED_BENCH_PRESS, Muscle.PECTORAUX, Equipment.BARRE),
        Entry(CLOSE_GRIP_BENCH_PRESS, Muscle.TRICEPS, Equipment.BARRE),
        Entry(INCLINE_BENCH_PRESS, Muscle.PECTORAUX, Equipment.BARRE),
        Entry(OVERHEAD_PRESS, Muscle.EPAULES, Equipment.BARRE),
        Entry(DUMBBELL_BENCH_PRESS, Muscle.PECTORAUX, Equipment.HALTERES),
        Entry(CABLE_FLY, Muscle.PECTORAUX, Equipment.POULIE),
        Entry(DIPS, Muscle.PECTORAUX, Equipment.CORPS),
        Entry(PUSH_UPS, Muscle.PECTORAUX, Equipment.CORPS),
        Entry(PULL_UPS, Muscle.DOS, Equipment.CORPS),
        Entry(BARBELL_ROW, Muscle.DOS, Equipment.BARRE),
        Entry(DUMBBELL_ROW, Muscle.DOS, Equipment.HALTERES),
        Entry(LAT_PULLDOWN, Muscle.DOS, Equipment.POULIE),
        Entry(SEATED_ROW, Muscle.DOS, Equipment.POULIE),
        Entry(DEADLIFT, Muscle.DOS, Equipment.BARRE),
        Entry(ROMANIAN_DEADLIFT, Muscle.ISCHIOS, Equipment.BARRE),
        Entry(SQUAT, Muscle.QUADRICEPS, Equipment.BARRE),
        Entry(LEG_PRESS, Muscle.QUADRICEPS, Equipment.MACHINE),
        Entry(LUNGES, Muscle.QUADRICEPS, Equipment.HALTERES),
        Entry(LEG_EXTENSION, Muscle.QUADRICEPS, Equipment.MACHINE),
        Entry(LEG_CURL, Muscle.ISCHIOS, Equipment.MACHINE),
        Entry(CALF_RAISE, Muscle.MOLLETS, Equipment.MACHINE),
        Entry(HIP_THRUST, Muscle.FESSIERS, Equipment.BARRE),
        Entry(BARBELL_CURL, Muscle.BICEPS, Equipment.BARRE),
        Entry(DUMBBELL_CURL, Muscle.BICEPS, Equipment.HALTERES),
        Entry(HAMMER_CURL, Muscle.BICEPS, Equipment.HALTERES),
        Entry(CABLE_CURL, Muscle.BICEPS, Equipment.POULIE),
        Entry(TRICEPS_PUSHDOWN, Muscle.TRICEPS, Equipment.POULIE),
        Entry(SKULL_CRUSHER, Muscle.TRICEPS, Equipment.BARRE),
        Entry(LATERAL_RAISE, Muscle.EPAULES, Equipment.HALTERES),
        Entry(REAR_DELT_FLY, Muscle.EPAULES, Equipment.HALTERES),
        Entry(SHRUG, Muscle.DOS, Equipment.HALTERES),
        Entry(PLANK, Muscle.ABDOS, Equipment.CORPS),
        Entry(CRUNCH, Muscle.ABDOS, Equipment.CORPS),
        Entry(LEG_RAISE, Muscle.ABDOS, Equipment.CORPS),
        Entry(DEAD_HANG, Muscle.DOS, Equipment.CORPS),
        Entry(PAUSED_PULL_UP, Muscle.DOS, Equipment.CORPS),
        Entry(NEGATIVE_PULL_UP, Muscle.DOS, Equipment.CORPS),
        Entry(FACE_PULL, Muscle.EPAULES, Equipment.POULIE),
        Entry(PAUSED_SQUAT, Muscle.QUADRICEPS, Equipment.BARRE),
        Entry(PAUSED_DEADLIFT, Muscle.DOS, Equipment.BARRE),
        Entry(RACK_PULL, Muscle.DOS, Equipment.BARRE),
        Entry(PAUSED_PUSH_UP, Muscle.PECTORAUX, Equipment.CORPS)
    )

    /** Les exercices dont la « répétition » est une seconde de tenue. */
    val TIMED: Set<String> = setOf(DEAD_HANG, PLANK)

    val KEYS: Set<String> = ENTRIES.map { it.key }.toSet()

    fun entry(key: String): Entry? = ENTRIES.firstOrNull { it.key == key }

    /** Le nom français d'origine : celui rangé en base et reconnu par les migrations. */
    fun frenchName(key: String): String = Fr.strings.getValue("ex_$key")

    /** Le nom dans la langue de l'app. */
    fun displayName(key: String): String = S.t("ex_$key")

    /**
     * Le nom à montrer pour un exercice tel qu'il est en base : la traduction si
     * c'est un exercice du catalogue non renommé, sinon le nom tel quel. Un usager
     * qui a renommé « Développé couché » en « DC » voit « DC » dans toutes les langues.
     */
    fun shownName(key: String?, storedName: String): String {
        if (key == null || key !in KEYS) return storedName
        return if (storedName.equals(frenchName(key), ignoreCase = true)) displayName(key) else storedName
    }

    /**
     * La clé du catalogue dont le nom, dans n'importe quelle langue, est celui-ci :
     * ce que tape un usager anglais (« Bench press ») retrouve le développé couché.
     */
    fun keyForName(name: String): String? {
        val wanted = name.trim()
        if (wanted.isEmpty()) return null
        return KEYS.firstOrNull { key ->
            wanted.equals(frenchName(key), ignoreCase = true) ||
                S.allTranslations("ex_$key").any { wanted.equals(it, ignoreCase = true) }
        }
    }
}
