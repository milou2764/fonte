package com.fonte.data

import com.fonte.data.db.Db
import com.fonte.data.db.Values

/**
 * Base SQLite locale de Fonte.
 *
 * Tout est rattaché à un jour ("YYYY-MM-DD", date locale) : les séries d'une séance
 * comme les plats consommés. Le suivi se lit ensuite jour par jour.
 */
object Schema {

    /**
     * Ce que faisait SQLiteOpenHelper : lire la version du fichier, créer ou migrer,
     * le tout dans une transaction pour ne jamais laisser une base à moitié migrée.
     */
    fun open(db: Db) {
        db.execSQL("PRAGMA foreign_keys = ON")
        val current = db.rawQuery("PRAGMA user_version").use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        if (current == VERSION) return
        db.execSQL("BEGIN")
        try {
            if (current == 0) onCreate(db) else onUpgrade(db, current, VERSION)
            db.execSQL("PRAGMA user_version = $VERSION")
            db.execSQL("COMMIT")
        } catch (e: Throwable) {
            db.execSQL("ROLLBACK")
            throw e
        }
    }

    private fun onCreate(db: Db) {
        db.execSQL(
            """
            CREATE TABLE exercise (
                id        INTEGER PRIMARY KEY AUTOINCREMENT,
                name      TEXT NOT NULL UNIQUE COLLATE NOCASE,
                muscle    TEXT,
                equipment TEXT,
                catalogue_key TEXT UNIQUE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE session (
                id         INTEGER PRIMARY KEY AUTOINCREMENT,
                day        TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                note       TEXT
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE set_entry (
                id           INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id   INTEGER NOT NULL REFERENCES session(id) ON DELETE CASCADE,
                exercise_id  INTEGER NOT NULL REFERENCES exercise(id),
                reps         INTEGER NOT NULL,
                weight       REAL NOT NULL,
                rest_seconds INTEGER NOT NULL,
                performed_at INTEGER NOT NULL,
                rir          INTEGER
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_set_session ON set_entry(session_id)")
        db.execSQL("CREATE INDEX idx_set_exercise ON set_entry(exercise_id)")

        // calories et protein valent pour ref_quantity exprimée dans unit.
        db.execSQL(
            """
            CREATE TABLE meal (
                id           INTEGER PRIMARY KEY AUTOINCREMENT,
                name         TEXT NOT NULL UNIQUE COLLATE NOCASE,
                calories     INTEGER NOT NULL,
                protein      REAL NOT NULL,
                ref_quantity REAL NOT NULL DEFAULT 1,
                unit         TEXT NOT NULL DEFAULT 'UNITE',
                fat          REAL,
                carbs        REAL
            )
            """.trimIndent()
        )

        // Une seule ligne par plat et par jour : les quantités se cumulent.
        db.execSQL(
            """
            CREATE TABLE meal_entry (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                meal_id     INTEGER NOT NULL REFERENCES meal(id) ON DELETE CASCADE,
                day         TEXT NOT NULL,
                consumed_at INTEGER NOT NULL,
                quantity    REAL NOT NULL DEFAULT 1,
                UNIQUE (meal_id, day)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_meal_entry_day ON meal_entry(day)")
        db.execSQL("CREATE INDEX idx_meal_entry_meal ON meal_entry(meal_id)")

        // Ligne unique : les informations de profil de l'usager.
        db.execSQL(
            """
            CREATE TABLE profile (
                id           INTEGER PRIMARY KEY CHECK (id = 1),
                birth_date   TEXT,
                sex          TEXT,
                calorie_goal INTEGER,
                protein_goal REAL,
                fat_goal     REAL,
                carbs_goal   REAL,
                height_cm    REAL,
                body_fat     REAL,
                activity     TEXT,
                mass_goal    TEXT,
                rate_pct     REAL,
                custom_delta INTEGER,
                goal_weight  REAL,
                maintenance_mode TEXT,
                target_updated_at TEXT,
                macro_split TEXT,
                onboarding_dismissed INTEGER NOT NULL DEFAULT 0,
                appearance TEXT,
                dynamic_colors INTEGER NOT NULL DEFAULT 0,
                pause_media  INTEGER NOT NULL DEFAULT 1,
                reminder_days TEXT,
                reminder_hour INTEGER NOT NULL DEFAULT 18,
                keep_screen_on INTEGER NOT NULL DEFAULT 1,
                supersets INTEGER NOT NULL DEFAULT 1,
                creatine INTEGER NOT NULL DEFAULT 1,
                creatine_hour INTEGER NOT NULL DEFAULT 20
            )
            """.trimIndent()
        )
        db.execSQL("INSERT INTO profile (id) VALUES (1)")

        // Historique des pesées : le poids courant est simplement la dernière mesure.
        db.execSQL(
            """
            CREATE TABLE weight_entry (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                day         TEXT NOT NULL,
                measured_at INTEGER NOT NULL,
                weight      REAL NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_weight_day ON weight_entry(day)")

        // Points de mesure du 1RM (estimé depuis une série, ou testé en salle).
        db.execSQL(
            """
            CREATE TABLE one_rm (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                exercise_id INTEGER NOT NULL REFERENCES exercise(id) ON DELETE CASCADE,
                day         TEXT NOT NULL,
                recorded_at INTEGER NOT NULL,
                weight      REAL NOT NULL,
                estimated   INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_one_rm_exercise ON one_rm(exercise_id)")

        createGoals(db)
        createVameval(db)
        createPrograms(db)
        db.execSQL("ALTER TABLE session ADD COLUMN program_day_id INTEGER REFERENCES program_day(id) ON DELETE SET NULL")
        seedExercises(db)
        createPrAttempts(db)
        createPlannedAttempts(db)
        createSwapsAndCreatine(db)
    }

    private fun onUpgrade(db: Db, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) migrateToQuantities(db)
        if (oldVersion < 3) addCableCurl(db)
        if (oldVersion < 4) createGoals(db)
        if (oldVersion < 5) addPrograms(db)
        if (oldVersion < 6) createVameval(db)
        if (oldVersion < 7) addExerciseMetadata(db)
        if (oldVersion < 8) addMacros(db)
        if (oldVersion < 9) addMacroGoalsAndRest(db)
        if (oldVersion < 10) addEnergyProfile(db)
        if (oldVersion < 11) db.execSQL("ALTER TABLE profile ADD COLUMN maintenance_mode TEXT")
        if (oldVersion < 12) db.execSQL("ALTER TABLE profile ADD COLUMN target_updated_at TEXT")
        if (oldVersion < 13) {
            db.execSQL("ALTER TABLE exercise_goal ADD COLUMN target_date TEXT")
            db.execSQL("ALTER TABLE program_item ADD COLUMN amrap INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 14) db.execSQL("ALTER TABLE profile ADD COLUMN macro_split TEXT")
        if (oldVersion < 15) db.execSQL("ALTER TABLE profile ADD COLUMN onboarding_dismissed INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 16) {
            db.execSQL("ALTER TABLE program ADD COLUMN periodized INTEGER NOT NULL DEFAULT 0")
            addRomanianDeadlift(db)
        }
        if (oldVersion < 17) addPausedBench(db)
        if (oldVersion < 18) addCloseGripBench(db)
        if (oldVersion < 19) addExerciseKeys(db)
        if (oldVersion < 20) {
            db.execSQL("ALTER TABLE profile ADD COLUMN appearance TEXT")
            db.execSQL("ALTER TABLE profile ADD COLUMN dynamic_colors INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 21) createPrAttempts(db)
        if (oldVersion < 22) {
            addRemedyExercises(db, listOf(Catalogue.DEAD_HANG, Catalogue.PAUSED_PULL_UP, Catalogue.NEGATIVE_PULL_UP, Catalogue.FACE_PULL))
            db.execSQL("ALTER TABLE program_item ADD COLUMN remedy TEXT")
            db.execSQL("ALTER TABLE program_item ADD COLUMN remedy_until INTEGER")
        }
        if (oldVersion < 23) addRemedyExercises(db, listOf(Catalogue.PAUSED_SQUAT, Catalogue.PAUSED_DEADLIFT, Catalogue.RACK_PULL, Catalogue.PAUSED_PUSH_UP))
        if (oldVersion < 24) createPlannedAttempts(db)
        // v25 : la marge notée après une série (répétitions en réserve).
        if (oldVersion < 25) db.execSQL("ALTER TABLE set_entry ADD COLUMN rir INTEGER")
        // v26 : mettre en pause podcasts et musique pendant les séries (activé par défaut).
        if (oldVersion < 26) db.execSQL("ALTER TABLE profile ADD COLUMN pause_media INTEGER NOT NULL DEFAULT 1")
        // v27 : le rappel de séance, des jours de la semaine et une heure.
        if (oldVersion < 27) {
            db.execSQL("ALTER TABLE profile ADD COLUMN reminder_days TEXT")
            db.execSQL("ALTER TABLE profile ADD COLUMN reminder_hour INTEGER NOT NULL DEFAULT 18")
        }
        // v28 : écran allumé en séance, supersets, suivi de la créatine, exercices remplacés du jour.
        if (oldVersion < 28) {
            db.execSQL("ALTER TABLE profile ADD COLUMN keep_screen_on INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE profile ADD COLUMN supersets INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE profile ADD COLUMN creatine INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE profile ADD COLUMN creatine_hour INTEGER NOT NULL DEFAULT 20")
            createSwapsAndCreatine(db)
        }
    }

    /**
     * v28 : les exercices remplacés pour un jour (la ligne du programme et l'exercice
     * choisi à sa place), et les jours où la créatine a été prise.
     */
    private fun createSwapsAndCreatine(db: Db) {
        db.execSQL(
            """
            CREATE TABLE day_swap (
                day         TEXT NOT NULL,
                item_id     INTEGER NOT NULL REFERENCES program_item(id) ON DELETE CASCADE,
                exercise_id INTEGER NOT NULL REFERENCES exercise(id) ON DELETE CASCADE,
                PRIMARY KEY (day, item_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE creatine_log (
                day      TEXT PRIMARY KEY,
                taken_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    /** v21 → v22 puis v23 : les exercices qui servent de remède après une tentative de record manquée. */
    private fun addRemedyExercises(db: Db, keys: List<String>) {
        for (key in keys) {
            val entry = Catalogue.entry(key)!!
            // Un exercice déjà créé par l'usager sous ce nom est adopté, comme au passage en v19.
            db.execSQL(
                "UPDATE exercise SET catalogue_key = ?, muscle = COALESCE(muscle, ?), equipment = COALESCE(equipment, ?) WHERE catalogue_key IS NULL AND name = ? COLLATE NOCASE",
                arrayOf(key, entry.muscle.name, entry.equipment.name, Catalogue.frenchName(key))
            )
            db.execSQL(
                "INSERT OR IGNORE INTO exercise (name, muscle, equipment, catalogue_key) SELECT ?, ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM exercise WHERE catalogue_key = ?)",
                arrayOf(Catalogue.frenchName(key), entry.muscle.name, entry.equipment.name, key, key)
            )
        }
    }

    /** v23 → v24 : les tentatives de record prévues à une date, qui déclenchent l'affûtage. */
    private fun createPlannedAttempts(db: Db) {
        db.execSQL(
            """
            CREATE TABLE planned_attempt (
                id            INTEGER PRIMARY KEY AUTOINCREMENT,
                exercise_id   INTEGER NOT NULL REFERENCES exercise(id) ON DELETE CASCADE,
                day           TEXT NOT NULL,
                target_reps   INTEGER NOT NULL,
                target_weight REAL NOT NULL
            )
            """.trimIndent()
        )
    }

    /** v20 → v21 : les tentatives de record, avec leur cause d'arrêt. */
    private fun createPrAttempts(db: Db) {
        db.execSQL(
            """
            CREATE TABLE pr_attempt (
                id            INTEGER PRIMARY KEY AUTOINCREMENT,
                exercise_id   INTEGER NOT NULL REFERENCES exercise(id) ON DELETE CASCADE,
                day           TEXT NOT NULL,
                performed_at  INTEGER NOT NULL,
                target_reps   INTEGER NOT NULL,
                target_weight REAL NOT NULL,
                result_reps   INTEGER NOT NULL,
                result_weight REAL NOT NULL,
                failure       TEXT,
                note          TEXT,
                set_id        INTEGER REFERENCES set_entry(id) ON DELETE SET NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS pr_attempt_day ON pr_attempt(day)")
    }

    /**
     * v18 → v19 : chaque exercice du catalogue reçoit sa clé, retrouvée par son nom
     * français d'origine. Un exercice que l'usager avait créé lui-même sous ce nom
     * est adopté : c'est le même mouvement, avec le même historique. Les exercices
     * sans correspondance restent les siens, sans clé.
     */
    private fun addExerciseKeys(db: Db) {
        db.execSQL("ALTER TABLE exercise ADD COLUMN catalogue_key TEXT")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS exercise_catalogue_key ON exercise(catalogue_key)")
        for (entry in Catalogue.ENTRIES) {
            db.execSQL(
                "UPDATE exercise SET catalogue_key = ? WHERE catalogue_key IS NULL AND name = ? COLLATE NOCASE",
                arrayOf(entry.key, Catalogue.frenchName(entry.key))
            )
        }
    }

    /** v17 → v18 : le développé couché prise serrée, variante triceps du couché. */
    private fun addCloseGripBench(db: Db) {
        db.execSQL("INSERT OR IGNORE INTO exercise (name, muscle, equipment) VALUES (?, ?, ?)",
            arrayOf(CLOSE_GRIP_BENCH, Muscle.TRICEPS.name, Equipment.BARRE.name))
    }

    /** v16 → v17 : le développé couché avec pause, variante de force du couché. */
    private fun addPausedBench(db: Db) {
        db.execSQL("INSERT OR IGNORE INTO exercise (name, muscle, equipment) VALUES (?, ?, ?)",
            arrayOf(PAUSED_BENCH, Muscle.PECTORAUX.name, Equipment.BARRE.name))
    }

    /** v15 → v16 : le soulevé de terre roumain, variante du jour léger du soulevé de terre. */
    private fun addRomanianDeadlift(db: Db) {
        db.execSQL("INSERT OR IGNORE INTO exercise (name, muscle, equipment) VALUES (?, ?, ?)",
            arrayOf(ROMANIAN_DEADLIFT, Muscle.ISCHIOS.name, Equipment.BARRE.name))
    }

    /** v9 → v10 : ce qu'il faut au calcul des besoins caloriques et à l'objectif de masse. */
    private fun addEnergyProfile(db: Db) {
        for (column in listOf(
            "height_cm REAL", "body_fat REAL", "activity TEXT", "mass_goal TEXT",
            "rate_pct REAL", "custom_delta INTEGER", "goal_weight REAL"
        )) db.execSQL("ALTER TABLE profile ADD COLUMN $column")
    }

    /**
     * v8 → v9 : objectifs de lipides et de glucides dans le profil, et récupération
     * prescrite sur une ligne de programme (null = celle que l'app suggère).
     */
    private fun addMacroGoalsAndRest(db: Db) {
        db.execSQL("ALTER TABLE profile ADD COLUMN fat_goal REAL")
        db.execSQL("ALTER TABLE profile ADD COLUMN carbs_goal REAL")
        db.execSQL("ALTER TABLE program_item ADD COLUMN rest_seconds INTEGER")
    }

    /** v7 → v8 : lipides et glucides sur les plats, facultatifs (les anciens n'en ont pas). */
    private fun addMacros(db: Db) {
        db.execSQL("ALTER TABLE meal ADD COLUMN fat REAL")
        db.execSQL("ALTER TABLE meal ADD COLUMN carbs REAL")
    }

    /**
     * v6 → v7 : chaque exercice porte un groupe musculaire et un matériel. Les
     * exercices de départ sont classés d'office ; ceux créés par l'usager restent à
     * classer, on ne devine pas un muscle depuis un nom libre.
     */
    private fun addExerciseMetadata(db: Db) {
        db.execSQL("ALTER TABLE exercise ADD COLUMN muscle TEXT")
        db.execSQL("ALTER TABLE exercise ADD COLUMN equipment TEXT")
        classifySeedExercises(db)
    }

    private fun classifySeedExercises(db: Db) {
        for (entry in Catalogue.ENTRIES) {
            db.execSQL(
                "UPDATE exercise SET muscle = ?, equipment = ? WHERE name = ? COLLATE NOCASE AND muscle IS NULL",
                arrayOf(entry.muscle.name, entry.equipment.name, Catalogue.frenchName(entry.key))
            )
        }
    }

    /**
     * v1 → v2 : les plats gagnent une quantité de référence et une unité, et la
     * consommation passe à une ligne unique par plat et par jour.
     *
     * En v1, meal_entry.quantity était un multiplicateur de portion. Avec une
     * référence de 1 unité, la valeur garde exactement le même sens : rien à
     * convertir, seulement les doublons du jour à fusionner.
     */
    private fun migrateToQuantities(db: Db) {
        db.execSQL("ALTER TABLE meal ADD COLUMN ref_quantity REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE meal ADD COLUMN unit TEXT NOT NULL DEFAULT 'UNITE'")

        db.execSQL(
            """
            CREATE TABLE meal_entry_v2 (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                meal_id     INTEGER NOT NULL REFERENCES meal(id) ON DELETE CASCADE,
                day         TEXT NOT NULL,
                consumed_at INTEGER NOT NULL,
                quantity    REAL NOT NULL DEFAULT 1,
                UNIQUE (meal_id, day)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO meal_entry_v2 (meal_id, day, consumed_at, quantity)
            SELECT meal_id, day, MIN(consumed_at), SUM(quantity)
            FROM meal_entry GROUP BY meal_id, day
            """.trimIndent()
        )
        db.execSQL("DROP TABLE meal_entry")
        db.execSQL("ALTER TABLE meal_entry_v2 RENAME TO meal_entry")
        db.execSQL("CREATE INDEX idx_meal_entry_day ON meal_entry(day)")
        db.execSQL("CREATE INDEX idx_meal_entry_meal ON meal_entry(meal_id)")
    }

    /**
     * Objectif fixé sur un exercice : un nombre de répétitions, une charge, ou les
     * deux à tenir dans la même série. Un seul objectif courant par exercice — d'où
     * exercise_id en clé primaire : viser deux caps à la fois sur un même mouvement
     * n'aurait pas de sens, et l'ancien est remplacé dès qu'un nouveau est fixé.
     *
     * Rien n'est stocké sur l'atteinte : elle se déduit des séries enregistrées, ce
     * qui la garde juste même si une série est corrigée ou supprimée après coup.
     */
    private fun createGoals(db: Db) {
        db.execSQL(
            """
            CREATE TABLE exercise_goal (
                exercise_id   INTEGER PRIMARY KEY REFERENCES exercise(id) ON DELETE CASCADE,
                target_reps   INTEGER,
                target_weight REAL,
                created_at    INTEGER NOT NULL,
                target_date   TEXT,
                CHECK (target_reps IS NOT NULL OR target_weight IS NOT NULL)
            )
            """.trimIndent()
        )
    }

    /**
     * Test VAMEVAL : course progressive par paliers d'une minute. Seul le palier
     * atteint est stocké — la VMA s'en déduit et n'a donc pas à être dupliquée.
     *
     * L'objectif tient dans une ligne unique : viser deux paliers à la fois n'aurait
     * pas de sens, et le nouveau remplace l'ancien.
     */
    private fun createVameval(db: Db) {
        db.execSQL(
            """
            CREATE TABLE vameval (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                day         TEXT NOT NULL,
                recorded_at INTEGER NOT NULL,
                stage       REAL NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE vameval_goal (
                id           INTEGER PRIMARY KEY CHECK (id = 1),
                target_stage REAL NOT NULL,
                created_at   INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    /**
     * Programme d'entraînement : une suite de jours, chacun portant des lignes
     * « exercice, séries × répétitions, charge ».
     *
     * La charge se prescrit de trois façons — rien (poids du corps ou libre), une
     * masse fixe, ou un pourcentage du 1RM. Le CHECK interdit de renseigner les
     * deux dernières à la fois : une ligne ne peut pas valoir 80 kg ET 85 %.
     *
     * Le pourcentage n'est jamais converti en kilos en base : il se résout à la
     * lecture depuis le 1RM courant, pour que le programme suive la progression
     * au lieu de figer les charges du jour où il a été écrit.
     */
    private fun createPrograms(db: Db) {
        db.execSQL(
            """
            CREATE TABLE program (
                id         INTEGER PRIMARY KEY AUTOINCREMENT,
                name       TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                active     INTEGER NOT NULL DEFAULT 0,
                periodized INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE program_day (
                id         INTEGER PRIMARY KEY AUTOINCREMENT,
                program_id INTEGER NOT NULL REFERENCES program(id) ON DELETE CASCADE,
                position   INTEGER NOT NULL,
                name       TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_program_day_program ON program_day(program_id)")
        db.execSQL(
            """
            CREATE TABLE program_item (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                day_id      INTEGER NOT NULL REFERENCES program_day(id) ON DELETE CASCADE,
                exercise_id INTEGER NOT NULL REFERENCES exercise(id),
                position    INTEGER NOT NULL,
                sets        INTEGER NOT NULL,
                reps        INTEGER NOT NULL,
                percent_1rm REAL,
                weight      REAL,
                rest_seconds INTEGER,
                amrap       INTEGER NOT NULL DEFAULT 0,
                remedy      TEXT,
                remedy_until INTEGER,
                CHECK (percent_1rm IS NULL OR weight IS NULL)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_program_item_day ON program_item(day_id)")
    }

    /**
     * v4 → v5 : les programmes, et le lien d'une séance vers le jour de programme
     * qu'elle a suivi — c'est lui qui permet de proposer le jour suivant.
     */
    private fun addPrograms(db: Db) {
        createPrograms(db)
        db.execSQL("ALTER TABLE session ADD COLUMN program_day_id INTEGER REFERENCES program_day(id) ON DELETE SET NULL")
    }

    private fun seedExercises(db: Db) {
        for (entry in Catalogue.ENTRIES) {
            db.insert("exercise", Values().apply {
                put("name", Catalogue.frenchName(entry.key))
                put("muscle", entry.muscle.name)
                put("equipment", entry.equipment.name)
                put("catalogue_key", entry.key)
            })
        }
    }

    /**
     * v2 → v3 : ajoute le curl à la poulie, absent de la liste de départ, et fait
     * apparaître « hammer curl » dans le nom du curl marteau.
     *
     * La liste initiale ne s'applique qu'à une base neuve : sans cette migration, une
     * installation existante ne verrait jamais les nouveaux exercices.
     */
    private fun addCableCurl(db: Db) {
        db.execSQL("INSERT OR IGNORE INTO exercise (name) VALUES (?)", arrayOf(CABLE_CURL))

        /*
         * Renommer plutôt qu'ajouter « Hammer curl » à côté : ce serait le même
         * exercice sous deux entrées, avec un historique coupé en deux, un classement
         * par fréquence faussé et deux suivis de 1RM séparés. L'id ne bouge pas, donc
         * les séries déjà enregistrées suivent le nouveau nom.
         *
         * La garde NOT EXISTS évite de heurter la contrainte d'unicité si l'usager a
         * déjà créé un exercice portant ce nom.
         */
        db.execSQL(
            """
            UPDATE exercise SET name = ?
            WHERE name = 'Curl marteau' COLLATE NOCASE
              AND NOT EXISTS (SELECT 1 FROM exercise WHERE name = ? COLLATE NOCASE)
            """.trimIndent(),
            arrayOf(HAMMER_CURL, HAMMER_CURL)
        )
    }

    const val NAME = "fonte.db"
    private const val VERSION = 28

    private val ROMANIAN_DEADLIFT get() = Catalogue.frenchName(Catalogue.ROMANIAN_DEADLIFT)
    private val PAUSED_BENCH get() = Catalogue.frenchName(Catalogue.PAUSED_BENCH_PRESS)
    private val CLOSE_GRIP_BENCH get() = Catalogue.frenchName(Catalogue.CLOSE_GRIP_BENCH_PRESS)
    private val CABLE_CURL get() = Catalogue.frenchName(Catalogue.CABLE_CURL)

    /** Le terme anglais est le plus courant en salle : il doit rester cherchable. */
    private val HAMMER_CURL get() = Catalogue.frenchName(Catalogue.HAMMER_CURL)
}
