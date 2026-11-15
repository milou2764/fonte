package com.fonte.data

import com.fonte.i18n.S

import kotlinx.datetime.LocalDate
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.fonte.data.db.Db
import com.fonte.data.db.Rows
import com.fonte.data.db.Values
import com.fonte.platform.Lock
import com.fonte.platform.databasePath
import com.fonte.data.today as localToday

/**
 * Accès unique à la base. Les requêtes sont volontairement simples : les tables
 * restent petites (quelques milliers de lignes au bout d'années d'usage).
 */
object Repo {

    private lateinit var db: Db

    /** Ouvre (ou crée, ou migre) fonte.db dans le dossier de l'app. Idempotent. */
    fun init() {
        if (::db.isInitialized) return
        com.fonte.i18n.S.lang = com.fonte.i18n.Lang.fromCode(com.fonte.platform.systemLanguage())
        val connection = BundledSQLiteDriver().open(databasePath(Schema.NAME))
        db = Db(connection, Lock())
        Schema.open(db)
        purgeEmptySessions()
    }

    /**
     * Pour les tests : une base à [path], ouverte (créée ou migrée) sans passer par la
     * plateforme. Les caches sont vidés : chaque test repart d'une base propre.
     */
    fun openForTest(path: String) {
        db = Db(BundledSQLiteDriver().open(path), Lock())
        Schema.open(db)
        catalogueKeys = null
    }

    /**
     * Supprime les séances des jours passés restées sans aucune série : ouvertes puis
     * quittées sans rien saisir (ou l'app fermée avant). Elles encombraient le carnet.
     * Celle d'aujourd'hui reste : elle peut être en cours.
     */
    fun purgeEmptySessions() {
        db.execSQL(
            "DELETE FROM session WHERE day < ? AND NOT EXISTS (SELECT 1 FROM set_entry e WHERE e.session_id = session.id)",
            arrayOf(localToday().toString())
        )
    }

    /**
     * Epley en SQL, avec la même correction à une répétition que [epley] : sans elle,
     * une série unique serait classée au-dessus de sa valeur réelle et deviendrait à
     * tort la meilleure estimation.
     */
    private const val EPLEY_SQL =
        "CASE WHEN s.reps <= 1 THEN s.weight ELSE s.weight * (1 + s.reps / 30.0) END"

    fun today(): String = localToday().toString()

    // ------------------------------------------------------------------ séances

    /** Reprend la séance du jour si elle existe, sinon en ouvre une. */
    fun openSessionFor(day: String = today()): Long {
        db.rawQuery("SELECT id FROM session WHERE day = ? ORDER BY id DESC LIMIT 1", arrayOf(day)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return db.insert("session", Values().apply {
            put("day", day)
            put("started_at", nowMillis())
        })
    }

    /** La séance du jour si elle existe, sans en ouvrir une. */
    fun sessionFor(day: String = today()): Long? =
        db.rawQuery("SELECT id FROM session WHERE day = ? ORDER BY id DESC LIMIT 1", arrayOf(day)).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    fun sessionSets(sessionId: Long): List<SetEntry> {
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds, s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.session_id = ?
            ORDER BY s.performed_at ASC, s.id ASC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(sessionId.toString())).use { it.mapAll(::readSet) }
    }

    /** Regroupe les séries consécutives identiques pour l'affichage de la séance. */
    fun groupedSets(sessionId: Long): List<SetGroup> = group(sessionSets(sessionId))

    fun group(sets: List<SetEntry>): List<SetGroup> {
        val out = mutableListOf<SetGroup>()
        for (s in sets) {
            val last = out.lastOrNull()
            if (last != null && last.exerciseId == s.exerciseId && last.reps == s.reps &&
                last.weight == s.weight && last.restSeconds == s.restSeconds
            ) {
                out[out.lastIndex] = last.copy(count = last.count + 1, setIds = last.setIds + s.id)
            } else {
                out += SetGroup(s.exerciseId, s.exerciseName, 1, s.reps, s.weight, s.restSeconds, listOf(s.id))
            }
        }
        return out
    }

    /**
     * Les séries d'une séance rassemblées par exercice puis par charge, dans l'ordre où
     * les unes et les autres ont été abordées. Le regroupement traverse la séance : deux
     * passages à 80 kg séparés par un autre exercice tiennent sur la même ligne, un
     * superset reste donc lisible.
     */
    fun groupByExercise(sets: List<SetEntry>): List<ExerciseSets> =
        sets.groupBy { it.exerciseId }.map { (exerciseId, forExercise) ->
            val charges = forExercise.groupBy { it.weight }
                .map { (weight, atWeight) -> ChargeGroup(exerciseId, weight, atWeight) }
            ExerciseSets(exerciseId, forExercise.first().exerciseName, charges)
        }

    fun addSet(sessionId: Long, exerciseId: Long, reps: Int, weight: Double, restSeconds: Int): Long =
        db.insert("set_entry", Values().apply {
            put("session_id", sessionId)
            put("exercise_id", exerciseId)
            put("reps", reps)
            put("weight", weight)
            put("rest_seconds", restSeconds)
            put("performed_at", nowMillis())
        }).also {
            com.fonte.platform.refreshWidgets()
            setsChanged.value++
        }

    /** Change la récup d'une série (en secondes, 0 au moins) : elle fixe la fin du compte à rebours. */
    fun setRest(setId: Long, seconds: Int) {
        db.execSQL("UPDATE set_entry SET rest_seconds = ? WHERE id = ?", arrayOf<Any?>(seconds.coerceAtLeast(0), setId))
    }

    /** Note la marge d'une série : les répétitions qu'on aurait encore pu faire ; null l'efface. */
    fun setRir(setId: Long, rir: Int?) {
        db.execSQL("UPDATE set_entry SET rir = ? WHERE id = ?", arrayOf<Any?>(rir, setId))
    }

    fun deleteSet(id: Long) {
        db.delete("set_entry", "id = ?", arrayOf(id.toString()))
        com.fonte.platform.refreshWidgets()
        setsChanged.value++
    }

    /**
     * Change à chaque série ajoutée ou retirée, d'où qu'elle vienne : l'écran de séance
     * s'y abonne pour voir aussi les séries validées depuis la notification.
     */
    val setsChanged = kotlinx.coroutines.flow.MutableStateFlow(0L)

    /** Supprime une séance restée vide (l'usager est entré puis ressorti sans rien saisir). */
    fun deleteSessionIfEmpty(sessionId: Long) {
        val n = count("SELECT COUNT(*) FROM set_entry WHERE session_id = ?", arrayOf(sessionId.toString()))
        if (n == 0) db.delete("session", "id = ?", arrayOf(sessionId.toString()))
    }

    // ------------------------------------------------------- tentatives de record

    /**
     * Enregistre une tentative de record. La série faite est aussi versée à la séance
     * du jour : elle compte dans le volume, le carnet et l'estimation de force.
     */
    fun addPrAttempt(
        exerciseId: Long, targetReps: Int, targetWeight: Double,
        resultReps: Int, resultWeight: Double, failure: FailureType?, note: String? = null
    ): Long {
        val day = localToday().toString()
        val setId = if (resultReps > 0) {
            val rest = restSuggestions(exerciseId).firstOrNull()?.value?.toInt() ?: 180
            addSet(openSessionFor(day), exerciseId, resultReps, resultWeight, rest)
        } else null
        // La tentative prévue sur cet exercice est faite : l'affûtage s'arrête là.
        db.execSQL("DELETE FROM planned_attempt WHERE exercise_id = ?", arrayOf(exerciseId))
        return db.insert("pr_attempt", Values().apply {
            put("exercise_id", exerciseId)
            put("day", day)
            put("performed_at", nowMillis())
            put("target_reps", targetReps)
            put("target_weight", targetWeight)
            put("result_reps", resultReps)
            put("result_weight", resultWeight)
            put("failure", failure?.key)
            put("note", note?.takeIf { it.isNotBlank() })
            put("set_id", setId)
        })
    }

    fun prAttempts(day: String): List<PrAttempt> = prAttemptsBetween(day, day)

    /** Prévoit une tentative à une date ; une seule par exercice, la nouvelle remplace l'ancienne. */
    fun planAttempt(exerciseId: Long, reps: Int, weight: Double, day: LocalDate): Long {
        db.execSQL("DELETE FROM planned_attempt WHERE exercise_id = ?", arrayOf(exerciseId))
        return db.insert("planned_attempt", Values().apply {
            put("exercise_id", exerciseId)
            put("day", day.toString())
            put("target_reps", reps)
            put("target_weight", weight)
        })
    }

    fun cancelPlannedAttempt(id: Long) {
        db.execSQL("DELETE FROM planned_attempt WHERE id = ?", arrayOf(id))
    }

    /** Les tentatives prévues d'aujourd'hui en avant, la plus proche d'abord. */
    fun plannedAttempts(): List<PlannedAttempt> =
        db.rawQuery(
            """
            SELECT p.id, p.exercise_id, e.name, p.target_reps, p.target_weight, p.day
            FROM planned_attempt p JOIN exercise e ON e.id = p.exercise_id
            WHERE p.day >= ? ORDER BY p.day ASC
            """.trimIndent(),
            arrayOf(localToday().toString())
        ).use {
            it.mapAll { c ->
                val exerciseId = c.getLong(1)
                PlannedAttempt(
                    id = c.getLong(0),
                    exerciseId = exerciseId,
                    exerciseName = shownName(exerciseId, c.getString(2)),
                    reps = c.getInt(3),
                    weight = c.getDouble(4),
                    day = LocalDate.parse(c.getString(5))
                )
            }
        }

    /** La tentative qui met le programme en affûtage aujourd'hui, s'il y en a une. */
    fun taperAttempt(): PlannedAttempt? = Taper.governing(localToday(), plannedAttempts())

    /** La proposition de remède pour le programme actif, ou null s'il n'y a rien à changer. */
    fun remedyProposal(exerciseId: Long, failure: FailureType?, targetReps: Int, targetWeight: Double): RemedyProposal? {
        if (!Remedy.applies(failure)) return null
        val program = activeProgram() ?: return null
        val exercises = exercisesByUsage().associateBy { it.id }
        val target = exercises[exerciseId] ?: return null
        return Remedy.propose(program, target, failure!!, targetReps, targetWeight, exercises, ::exerciseIdByKey)
    }

    /** Applique la proposition : remplacements et ajouts, marqués remède pour [Remedy.CYCLES] cycles. */
    fun applyRemedy(proposal: RemedyProposal) {
        val program = activeProgram() ?: return
        val until = cycleIndex(program) + Remedy.CYCLES
        val marker = "${proposal.failure.key}|${proposal.targetExerciseId}"
        for (change in proposal.changes) {
            saveProgramItem(
                dayId = change.day.id,
                itemId = change.replaced?.id,
                exerciseId = change.exerciseId,
                sets = change.line.sets,
                reps = change.line.reps,
                percent = null,
                weight = change.line.weight,
                restSeconds = change.line.restSeconds,
                amrap = false,
                remedy = marker,
                remedyUntil = until
            )
        }
    }

    /** Les remèdes du programme arrivés à terme au cycle en cours. */
    fun expiredRemedies(program: Program): List<ProgramItem> {
        val cycle = cycleIndex(program)
        return program.days.flatMap { it.items }.filter { it.isRemedy && (it.remedyUntil ?: Int.MAX_VALUE) <= cycle }
    }

    fun prAttemptsBetween(from: String, to: String): List<PrAttempt> =
        db.rawQuery(
            """
            SELECT p.id, p.exercise_id, e.name, p.day, p.performed_at, p.target_reps, p.target_weight,
                   p.result_reps, p.result_weight, p.failure, p.note
            FROM pr_attempt p JOIN exercise e ON e.id = p.exercise_id
            WHERE p.day BETWEEN ? AND ?
            ORDER BY p.performed_at ASC
            """.trimIndent(),
            arrayOf(from, to)
        ).use {
            it.mapAll { c ->
                PrAttempt(
                    id = c.getLong(0),
                    exerciseId = c.getLong(1),
                    exerciseName = shownName(c.getLong(1), c.getString(2)),
                    day = c.getString(3),
                    performedAt = c.getLong(4),
                    targetReps = c.getInt(5),
                    targetWeight = c.getDouble(6),
                    resultReps = c.getInt(7),
                    resultWeight = c.getDouble(8),
                    failure = FailureType.fromKey(c.getStringOrNull(9)),
                    note = c.getStringOrNull(10)
                )
            }
        }

    /** Les jours de la période où une tentative de record a eu lieu. */
    fun prAttemptDays(from: String, to: String): Set<String> =
        db.rawQuery("SELECT DISTINCT day FROM pr_attempt WHERE day BETWEEN ? AND ?", arrayOf(from, to))
            .use { c -> c.mapAll { it.getString(0) }.toSet() }

    /**
     * Les records à proposer d'un appui : les objectifs en cours d'abord, puis la
     * dernière tentative et la meilleure série connue des exercices les plus pratiqués.
     */
    fun prCandidates(): List<PrCandidate> {
        val out = mutableListOf<PrCandidate>()
        val seen = mutableSetOf<Long>()
        for (goal in goals().filter { !it.reached }) {
            val reps = goal.targetReps ?: 1
            val weight = goal.targetWeight ?: 0.0
            out += PrCandidate(goal.exerciseId, goal.exerciseName, reps, weight, PrCandidate.Source.OBJECTIF)
            seen += goal.exerciseId
        }
        for (exercise in exercisesByUsage().filter { it.sessionCount > 0 }.take(8)) {
            if (exercise.id in seen) continue
            val last = lastPrAttempt(exercise.id)
            if (last != null) {
                out += PrCandidate(exercise.id, exercise.name, maxOf(last.targetReps, last.resultReps), maxOf(last.targetWeight, last.resultWeight), PrCandidate.Source.TENTATIVE)
                seen += exercise.id
                continue
            }
            val best = bestSetForOneRm(exercise.id) ?: continue
            out += PrCandidate(exercise.id, exercise.name, best.reps, best.weight, PrCandidate.Source.SERIE)
            seen += exercise.id
        }
        return out
    }

    /** La dernière tentative sur l'exercice : de quoi pré-remplir la prochaine. */
    fun lastPrAttempt(exerciseId: Long): PrAttempt? =
        db.rawQuery(
            """
            SELECT p.id, p.exercise_id, e.name, p.day, p.performed_at, p.target_reps, p.target_weight,
                   p.result_reps, p.result_weight, p.failure, p.note
            FROM pr_attempt p JOIN exercise e ON e.id = p.exercise_id
            WHERE p.exercise_id = ? ORDER BY p.performed_at DESC LIMIT 1
            """.trimIndent(),
            arrayOf(exerciseId.toString())
        ).use { c ->
            if (!c.moveToFirst()) null else PrAttempt(
                id = c.getLong(0), exerciseId = c.getLong(1), exerciseName = shownName(c.getLong(1), c.getString(2)),
                day = c.getString(3), performedAt = c.getLong(4), targetReps = c.getInt(5), targetWeight = c.getDouble(6),
                resultReps = c.getInt(7), resultWeight = c.getDouble(8), failure = FailureType.fromKey(c.getStringOrNull(9)),
                note = c.getStringOrNull(10)
            )
        }

    // ---------------------------------------------------------------- exercices

    /**
     * Clé de catalogue par id d'exercice, gardée en mémoire : c'est ce qui permet
     * d'afficher chaque nom dans la langue de l'app sans toucher aux requêtes.
     * Rechargée à chaque changement de la table.
     */
    private var catalogueKeys: Map<Long, String>? = null

    private fun keysById(): Map<Long, String> = catalogueKeys ?: db.rawQuery(
        "SELECT id, catalogue_key FROM exercise WHERE catalogue_key IS NOT NULL", null
    ).use { c -> c.mapAll { it.getLong(0) to it.getString(1) }.toMap() }.also { catalogueKeys = it }

    private fun exercisesChanged() { catalogueKeys = null }

    /** La clé de catalogue d'un exercice, ou null s'il a été créé par l'usager. */
    fun catalogueKey(exerciseId: Long): String? = keysById()[exerciseId]

    /** Le nom à montrer : la traduction d'un exercice du catalogue, sinon le nom tel quel. */
    fun shownName(exerciseId: Long, storedName: String): String =
        Catalogue.shownName(keysById()[exerciseId], storedName)

    /** Exercices classés du plus utilisé au moins utilisé (nombre de séances distinctes). */
    fun exercisesByUsage(): List<Exercise> {
        val sql = """
            SELECT e.id, e.name,
                   COUNT(DISTINCT s.session_id) AS n,
                   COALESCE(MAX(s.performed_at), 0) AS last_used,
                   (SELECT weight FROM set_entry WHERE exercise_id = e.id ORDER BY performed_at DESC LIMIT 1) AS lw,
                   (SELECT reps   FROM set_entry WHERE exercise_id = e.id ORDER BY performed_at DESC LIMIT 1) AS lr,
                   e.muscle, e.equipment, e.catalogue_key
            FROM exercise e LEFT JOIN set_entry s ON s.exercise_id = e.id
            GROUP BY e.id, e.name
            ORDER BY n DESC, last_used DESC
        """.trimIndent()
        val rows = db.rawQuery(sql, null).use {
            it.mapAll { c ->
                val key = if (c.isNull(8)) null else c.getString(8)
                Exercise(
                    id = c.getLong(0),
                    name = Catalogue.shownName(key, c.getString(1)),
                    sessionCount = c.getInt(2),
                    lastUsedAt = c.getLong(3),
                    lastWeight = if (c.isNull(4)) null else c.getDouble(4),
                    lastReps = if (c.isNull(5)) null else c.getInt(5),
                    muscle = muscleOf(c.getString(6)),
                    equipment = equipmentOf(c.getString(7)),
                    key = key
                )
            }
        }
        // À usage égal, l'ordre alphabétique se fait sur le nom affiché, pas sur le nom rangé en base.
        return rows.sortedWith(compareByDescending<Exercise> { it.sessionCount }.thenByDescending { it.lastUsedAt }.thenBy { it.name.lowercase() })
    }

    /** L'id de l'exercice dont c'est le nom, dans n'importe quelle langue, ou null. */
    fun exerciseIdByName(name: String): Long? {
        val clean = name.trim()
        db.rawQuery("SELECT id FROM exercise WHERE name = ? COLLATE NOCASE", arrayOf(clean)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        val key = Catalogue.keyForName(clean) ?: return null
        return exerciseIdByKey(key)
    }

    fun exerciseIdByKey(key: String): Long? =
        db.rawQuery("SELECT id FROM exercise WHERE catalogue_key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    fun findOrCreateExercise(name: String, muscle: Muscle? = null, equipment: Equipment? = null): Long {
        exerciseIdByName(name)?.let { return it }
        return db.insert("exercise", Values().apply {
            put("name", name.trim())
            put("muscle", muscle?.name)
            put("equipment", equipment?.name)
        }).also { exercisesChanged() }
    }

    /**
     * Le nom à ranger en base : pour un exercice du catalogue, son nom français
     * d'origine si l'usager a laissé le nom traduit tel quel — sinon un anglais qui
     * valide « Bench press » sans le changer verrait ce nom figé dans toutes les langues.
     */
    private fun storedName(id: Long, name: String): String {
        val clean = name.trim()
        val key = catalogueKey(id) ?: return clean
        return if (S.allTranslations("ex_$key").any { it.equals(clean, ignoreCase = true) }) Catalogue.frenchName(key) else clean
    }

    /** Nom, muscle et matériel d'un exercice ; l'id ne bouge pas, l'historique suit. */
    fun updateExercise(id: Long, name: String, muscle: Muscle?, equipment: Equipment?) {
        db.update(
            "exercise",
            Values().apply {
                put("name", storedName(id, name))
                put("muscle", muscle?.name)
                put("equipment", equipment?.name)
            },
            "id = ?", arrayOf(id.toString())
        )
        exercisesChanged()
    }

    fun exerciseName(id: Long): String =
        db.rawQuery("SELECT name FROM exercise WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) shownName(id, c.getString(0)) else ""
        }

    fun renameExercise(id: Long, name: String) {
        db.update("exercise", Values().apply { put("name", storedName(id, name)) }, "id = ?", arrayOf(id.toString()))
        exercisesChanged()
    }

    /**
     * Vrai si un AUTRE exercice porte déjà ce nom, en base ou une fois traduit :
     * « Bench press » est pris par le développé couché même s'il est rangé en français.
     */
    fun exerciseNameTaken(name: String, exceptId: Long?): Boolean {
        val id = exerciseIdByName(name) ?: return false
        return id != exceptId
    }

    fun exerciseSetCount(id: Long): Int =
        count("SELECT COUNT(*) FROM set_entry WHERE exercise_id = ?", arrayOf(id.toString()))

    /**
     * Supprime un exercice, mais seulement s'il n'a jamais servi : les séries y font
     * référence, et les effacer avec lui reviendrait à amputer l'historique sans
     * que l'usager l'ait demandé. Retourne false si l'exercice est utilisé.
     */
    fun deleteExercise(id: Long): Boolean {
        if (exerciseSetCount(id) > 0) return false
        db.delete("exercise", "id = ?", arrayOf(id.toString()))
        exercisesChanged()
        return true
    }

    // -------------------------------------------------------------- suggestions

    fun repsSuggestions(exerciseId: Long): List<Suggestion> = suggestions(
        "SELECT reps, COUNT(*) n, MAX(performed_at) last FROM set_entry WHERE exercise_id = ? GROUP BY reps",
        exerciseId
    )

    fun weightSuggestions(exerciseId: Long): List<Suggestion> = suggestions(
        "SELECT weight, COUNT(*) n, MAX(performed_at) last FROM set_entry WHERE exercise_id = ? GROUP BY weight",
        exerciseId
    )

    fun restSuggestions(exerciseId: Long): List<Suggestion> {
        val perExercise = suggestions(
            "SELECT rest_seconds, COUNT(*) n, MAX(performed_at) last FROM set_entry WHERE exercise_id = ? GROUP BY rest_seconds",
            exerciseId
        )
        if (perExercise.isNotEmpty()) return perExercise
        return suggestions(
            "SELECT rest_seconds, COUNT(*) n, MAX(performed_at) last FROM set_entry GROUP BY rest_seconds",
            null
        )
    }

    private fun suggestions(sql: String, exerciseId: Long?): List<Suggestion> {
        val args = exerciseId?.let { arrayOf(it.toString()) }
        val ordered = "$sql ORDER BY n DESC, last DESC"
        return db.rawQuery(ordered, args).use {
            it.mapAll { c -> Suggestion(c.getDouble(0), c.getInt(1)) }
        }
    }

    /** La dernière série faite sur cet exercice, tous entraînements confondus. */
    fun lastSetFor(exerciseId: Long): SetEntry? {
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds, s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.exercise_id = ?
            ORDER BY s.performed_at DESC, s.id DESC LIMIT 1
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(exerciseId.toString())).use {
            it.mapAll(::readSet).firstOrNull()
        }
    }

    // ------------------------------------------------------------------- plats

    /** Plats classés du plus consommé au moins consommé. */
    fun mealsByUsage(): List<Meal> {
        val sql = """
            SELECT m.id, m.name, m.calories, m.protein, m.ref_quantity, m.unit,
                   COUNT(me.id) AS n,
                   COALESCE(MAX(me.consumed_at), 0) AS last_used,
                   m.fat, m.carbs
            FROM meal m LEFT JOIN meal_entry me ON me.meal_id = m.id
            GROUP BY m.id, m.name, m.calories, m.protein, m.ref_quantity, m.unit, m.fat, m.carbs
            ORDER BY n DESC, last_used DESC, m.name COLLATE NOCASE ASC
        """.trimIndent()
        return db.rawQuery(sql, null).use {
            it.mapAll { c ->
                Meal(
                    id = c.getLong(0),
                    name = c.getString(1),
                    calories = c.getInt(2),
                    protein = c.getDouble(3),
                    refQuantity = c.getDouble(4),
                    unit = unitOf(c.getString(5)),
                    useCount = c.getInt(6),
                    lastUsedAt = c.getLong(7),
                    fat = c.doubleOrNull(8),
                    carbs = c.doubleOrNull(9)
                )
            }
        }
    }

    fun meal(id: Long): Meal? =
        db.rawQuery(
            "SELECT id, name, calories, protein, ref_quantity, unit, fat, carbs FROM meal WHERE id = ?",
            arrayOf(id.toString())
        ).use { c ->
            if (!c.moveToFirst()) null
            else Meal(
                id = c.getLong(0),
                name = c.getString(1),
                calories = c.getInt(2),
                protein = c.getDouble(3),
                refQuantity = c.getDouble(4),
                unit = unitOf(c.getString(5)),
                fat = c.doubleOrNull(6),
                carbs = c.doubleOrNull(7)
            )
        }

    /**
     * Crée le plat, ou met à jour celui qui porte déjà ce nom. On ne remplace jamais
     * la ligne : sa suppression emporterait tout l'historique de consommation par cascade.
     */
    fun createMeal(
        name: String,
        calories: Int,
        protein: Double,
        refQuantity: Double,
        unit: MealUnit,
        fat: Double? = null,
        carbs: Double? = null
    ): Long {
        val clean = name.trim()
        val existing = db.rawQuery(
            "SELECT id FROM meal WHERE name = ? COLLATE NOCASE",
            arrayOf(clean)
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

        if (existing != null) {
            updateMeal(existing, clean, calories, protein, refQuantity, unit, fat, carbs)
            return existing
        }
        return db.insert("meal", mealValues(clean, calories, protein, refQuantity, unit, fat, carbs))
    }

    /**
     * Vrai si un AUTRE plat porte déjà ce nom. Le nom est unique en base : sans ce
     * garde-fou, renommer un plat en un nom déjà pris ferait échouer la mise à jour.
     */
    fun mealNameTaken(name: String, exceptId: Long?): Boolean =
        db.rawQuery(
            "SELECT id FROM meal WHERE name = ? COLLATE NOCASE",
            arrayOf(name.trim())
        ).use { c ->
            if (!c.moveToFirst()) false else c.getLong(0) != exceptId
        }

    fun updateMeal(
        id: Long,
        name: String,
        calories: Int,
        protein: Double,
        refQuantity: Double,
        unit: MealUnit,
        fat: Double? = null,
        carbs: Double? = null
    ) {
        val previous = meal(id)
        db.update(
            "meal",
            mealValues(name.trim(), calories, protein, refQuantity, unit, fat, carbs),
            "id = ?",
            arrayOf(id.toString())
        )

        /*
         * Changer d'unité rend les quantités déjà saisies incohérentes : « 1 » voulait
         * dire une unité, il vaudrait maintenant 1 g. On les convertit dans la nouvelle
         * référence pour que les calories des jours passés ne bougent pas.
         *
         * En revanche, si seule la quantité de référence change (100 g → 200 g), les
         * grammes déjà enregistrés restent des grammes : on ne touche à rien et les
         * calories se recalculent, ce qui est bien le but d'une correction.
         */
        if (previous != null && previous.unit != unit &&
            previous.refQuantity > 0 && refQuantity > 0
        ) {
            val factor = refQuantity / previous.refQuantity
            db.execSQL(
                "UPDATE meal_entry SET quantity = quantity * ? WHERE meal_id = ?",
                arrayOf<Any>(factor, id)
            )
        }
    }

    private fun mealValues(
        name: String,
        calories: Int,
        protein: Double,
        refQuantity: Double,
        unit: MealUnit,
        fat: Double?,
        carbs: Double?
    ) = Values().apply {
        put("name", name)
        put("calories", calories)
        put("protein", protein)
        put("ref_quantity", refQuantity)
        put("unit", unit.name)
        put("fat", fat)
        put("carbs", carbs)
    }

    fun deleteMeal(id: Long) {
        db.delete("meal", "id = ?", arrayOf(id.toString()))
    }

    /**
     * Ajoute [amount] (dans l'unité du plat) à la consommation du jour. Si le plat a
     * déjà été mangé ce jour-là, la quantité s'additionne à la ligne existante plutôt
     * que d'en créer une nouvelle : la liste de la journée reste courte et lisible.
     */
    fun logMeal(mealId: Long, day: String = today(), amount: Double): Long {
        val existing = db.rawQuery(
            "SELECT id, quantity FROM meal_entry WHERE meal_id = ? AND day = ?",
            arrayOf(mealId.toString(), day)
        ).use { c -> if (c.moveToFirst()) c.getLong(0) to c.getDouble(1) else null }

        if (existing != null) {
            val (id, current) = existing
            db.update(
                "meal_entry",
                Values().apply { put("quantity", current + amount) },
                "id = ?",
                arrayOf(id.toString())
            )
            return id
        }
        return db.insert("meal_entry", Values().apply {
            put("meal_id", mealId)
            put("day", day)
            put("consumed_at", nowMillis())
            put("quantity", amount)
        })
    }

    /** Retire [amount] du jour ; la ligne disparaît si la quantité tombe à zéro. */
    fun removeMealAmount(entryId: Long, amount: Double) {
        val current = db.rawQuery(
            "SELECT quantity FROM meal_entry WHERE id = ?",
            arrayOf(entryId.toString())
        ).use { c -> if (c.moveToFirst()) c.getDouble(0) else return }

        val remaining = current - amount
        if (remaining > 0.0001) {
            db.update(
                "meal_entry",
                Values().apply { put("quantity", remaining) },
                "id = ?",
                arrayOf(entryId.toString())
            )
        } else {
            deleteMealEntry(entryId)
        }
    }

    fun mealEntries(day: String): List<MealEntry> {
        val sql = """
            SELECT me.id, me.meal_id, m.name, m.calories, m.protein, m.ref_quantity, m.unit,
                   me.quantity, me.day, me.consumed_at, m.fat, m.carbs
            FROM meal_entry me JOIN meal m ON m.id = me.meal_id
            WHERE me.day = ?
            ORDER BY me.consumed_at ASC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(day)).use { it.mapAll(::readMealEntry) }
    }

    /** Quantités déjà utilisées pour ce plat, des plus fréquentes aux plus rares. */
    fun amountSuggestions(mealId: Long): List<Double> =
        db.rawQuery(
            """
            SELECT quantity, COUNT(*) n, MAX(consumed_at) last FROM meal_entry
            WHERE meal_id = ? GROUP BY quantity ORDER BY n DESC, last DESC LIMIT 8
            """.trimIndent(),
            arrayOf(mealId.toString())
        ).use { it.mapAll { c -> c.getDouble(0) } }

    fun deleteMealEntry(id: Long) {
        db.delete("meal_entry", "id = ?", arrayOf(id.toString()))
    }

    // ------------------------------------------------------------------- suivi

    /** Les 7 derniers jours en nutrition, aujourd'hui compris, du plus ancien au plus récent. */
    fun nutritionWeek(): List<NutritionDay> {
        val today = localToday()
        return (6 downTo 0).map { back ->
            val day = today.minusDays(back.toLong()).toString()
            val totals = dayTotals(day)
            NutritionDay(day, totals.calories, totals.protein)
        }
    }

    fun dayTotals(day: String): DayTotals {
        var calories = 0.0
        var protein = 0.0
        var fat = 0.0
        var carbs = 0.0
        db.rawQuery(
            """
            SELECT COALESCE(SUM(m.calories * me.quantity / m.ref_quantity), 0),
                   COALESCE(SUM(m.protein  * me.quantity / m.ref_quantity), 0),
                   COALESCE(SUM(m.fat      * me.quantity / m.ref_quantity), 0),
                   COALESCE(SUM(m.carbs    * me.quantity / m.ref_quantity), 0)
            FROM meal_entry me JOIN meal m ON m.id = me.meal_id
            WHERE me.day = ? AND m.ref_quantity > 0
            """.trimIndent(),
            arrayOf(day)
        ).use { c ->
            if (c.moveToFirst()) {
                calories = c.getDouble(0)
                protein = c.getDouble(1)
                fat = c.getDouble(2)
                carbs = c.getDouble(3)
            }
        }

        var setCount = 0
        var volume = 0.0
        db.rawQuery(
            """
            SELECT COUNT(s.id), COALESCE(SUM(s.reps * s.weight), 0)
            FROM set_entry s JOIN session ses ON ses.id = s.session_id WHERE ses.day = ?
            """.trimIndent(),
            arrayOf(day)
        ).use { c ->
            if (c.moveToFirst()) {
                setCount = c.getInt(0)
                volume = c.getDouble(1)
            }
        }

        return DayTotals(calories.toInt(), protein, setCount, volume, fat, carbs)
    }

    /** Calories consommées par jour renseigné de la période, indexées par jour ISO. */
    fun dailyCalories(from: String, to: String): Map<String, Double> =
        db.rawQuery(
            """
            SELECT me.day, SUM(m.calories * me.quantity / m.ref_quantity)
            FROM meal_entry me JOIN meal m ON m.id = me.meal_id
            WHERE me.day BETWEEN ? AND ? AND m.ref_quantity > 0
            GROUP BY me.day
            """.trimIndent(),
            arrayOf(from, to)
        ).use { it.mapAll { c -> c.getString(0) to c.getDouble(1) } }.toMap()

    /** Maintenance observée sur les [Nutrition.OBSERVATION_DAYS] derniers jours, ou null sans donnée. */
    fun observation(): Observation? {
        val to = localToday()
        val from = to.minusDays((Nutrition.OBSERVATION_DAYS - 1).toLong())
        val intake = dailyCalories(from.toString(), to.toString())
            .mapKeys { LocalDate.parse(it.key) }
        val weights = weightsBetween(from.toString(), to.toString())
            .map { LocalDate.parse(it.day) to it.weight }
        return Nutrition.observe(intake, weights, from, to)
    }

    /**
     * Quand le poids visé sera atteint si la cible calorique est tenue chaque jour :
     * depuis la dernière pesée, à la vitesse choisie (vitesse en % ou écart libre).
     * Null sans poids visé, sans pesée, ou si la cible ne va pas dans le bon sens.
     */
    fun goalWeightArrival(): GoalWeightArrival? {
        val profile = profile()
        val goal = profile.goalWeight ?: return null
        val latest = latestWeight() ?: return null
        val kgPerWeek = when {
            profile.massGoal == MassGoal.MAINTENIR || profile.massGoal == null -> return null
            profile.customDelta != null -> profile.customDelta * 7.0 / Nutrition.KCAL_PER_KG
            profile.ratePct != null -> latest.weight * profile.ratePct / 100.0
            else -> return null
        }
        val remaining = goal - latest.weight
        if (kgPerWeek == 0.0 || Math.signum(remaining) != Math.signum(kgPerWeek)) return null
        val weeks = Math.ceil(Math.abs(remaining) / Math.abs(kgPerWeek)).toInt()
        val from = parseIsoDate(latest.day) ?: localToday()
        return GoalWeightArrival(goalKg = goal, currentKg = latest.weight, weeks = weeks, date = from.plusWeeks(weeks.toLong()))
    }

    /**
     * Bilan des [Nutrition.CHECKIN_DAYS] derniers jours, seulement sous objectif de
     * masse avec une cible calorique : sans cible, il n'y a rien à ajuster.
     */
    fun checkin(): Checkin? {
        val profile = profile()
        val target = profile.calorieGoal ?: return null
        val goal = profile.massGoal ?: return null
        val weight = latestWeight()?.weight ?: return null
        val expected = when {
            goal == MassGoal.MAINTENIR -> 0.0
            profile.customDelta != null -> profile.customDelta * 7.0 / Nutrition.KCAL_PER_KG
            profile.ratePct != null -> weight * profile.ratePct / 100.0
            else -> 0.0
        }
        val to = localToday()
        val windowStart = to.minusDays((Nutrition.CHECKIN_DAYS - 1).toLong())
        // Une cible qui vient de changer n'a pas encore fait ses preuves : on ne juge
        // que les pesées postérieures, et il en faut au moins une semaine.
        val since = profile.targetUpdatedAt?.plusDays(1)
        val from = if (since != null && since.isAfter(windowStart)) since else windowStart
        val expectedRounded = Math.round(expected * 100) / 100.0
        if (from.isAfter(to.minusDays(6))) {
            val ready = from.plusDays(6)
            return Checkin(
                days = (to.toEpochDay() - from.toEpochDay() + 1).toInt().coerceAtLeast(0),
                weighIns = 0, expectedKgPerWeek = expectedRounded, actualKgPerWeek = 0.0,
                suggestedDelta = 0, newTarget = target,
                message = S.f("cible_changee_le_bilan_possible_a", frenchDay(profile.targetUpdatedAt!!)) +
                    S.f("le_temps_que_la_balance_reponde", frenchDay(ready))
            )
        }
        val weights = weightsBetween(from.toString(), to.toString()).map { LocalDate.parse(it.day) to it.weight }
        return Nutrition.checkin(weights, expectedRounded, target, from, to)
    }

    /** Les jours de la période qui contiennent au moins une donnée. */
    fun activeDays(from: String, to: String): List<String> {
        val sql = """
            SELECT day FROM session WHERE day BETWEEN ? AND ?
            UNION
            SELECT day FROM meal_entry WHERE day BETWEEN ? AND ?
            ORDER BY day ASC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(from, to, from, to)).use {
            it.mapAll { c -> c.getString(0) }
        }
    }

    fun sessionsOfDay(day: String): List<Long> =
        db.rawQuery("SELECT id FROM session WHERE day = ? ORDER BY started_at ASC", arrayOf(day)).use {
            it.mapAll { c -> c.getLong(0) }
        }

    // ------------------------------------------------------------------ profil

    fun profile(): Profile =
        db.rawQuery(
            """
            SELECT birth_date, sex, calorie_goal, protein_goal, fat_goal, carbs_goal,
                   height_cm, body_fat, activity, mass_goal, rate_pct, custom_delta, goal_weight,
                   maintenance_mode, target_updated_at, macro_split, onboarding_dismissed,
                   appearance, dynamic_colors, pause_media, reminder_days, reminder_hour,
                   keep_screen_on, supersets, creatine, creatine_hour
            FROM profile WHERE id = 1
            """.trimIndent(),
            null
        ).use { c ->
            if (!c.moveToFirst()) return Profile()
            Profile(
                birthDate = c.getStringOrNull(0)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                sex = c.getStringOrNull(1)?.let { name -> Sex.entries.firstOrNull { it.name == name } },
                calorieGoal = if (c.isNull(2)) null else c.getInt(2),
                proteinGoal = c.doubleOrNull(3),
                fatGoal = c.doubleOrNull(4),
                carbsGoal = c.doubleOrNull(5),
                heightCm = c.doubleOrNull(6),
                bodyFat = c.doubleOrNull(7),
                activity = c.getStringOrNull(8)?.let { name -> ActivityLevel.entries.firstOrNull { it.name == name } },
                massGoal = c.getStringOrNull(9)?.let { name -> MassGoal.entries.firstOrNull { it.name == name } },
                ratePct = c.doubleOrNull(10),
                customDelta = if (c.isNull(11)) null else c.getInt(11),
                goalWeight = c.doubleOrNull(12),
                maintenanceMode = c.getStringOrNull(13)?.let { name -> MaintenanceMode.entries.firstOrNull { it.name == name } },
                targetUpdatedAt = c.getStringOrNull(14)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                macroSplit = c.getStringOrNull(15)?.let { name -> MacroSplit.entries.firstOrNull { it.name == name } },
                onboardingDismissed = c.getInt(16) == 1,
                appearance = c.getStringOrNull(17)?.let { name -> Appearance.entries.firstOrNull { it.name == name } } ?: Appearance.SYSTEME,
                dynamicColors = c.getInt(18) == 1,
                pauseMedia = c.getInt(19) == 1,
                reminderDays = c.getStringOrNull(20),
                reminderHour = c.getInt(21),
                keepScreenOn = c.getInt(22) == 1,
                supersets = c.getInt(23) == 1,
                creatine = c.getInt(24) == 1,
                creatineHour = c.getInt(25)
            )
        }

    fun saveProfile(profile: Profile) {
        val values = Values().apply {
            put("id", 1)
            put("birth_date", profile.birthDate?.toString())
            put("sex", profile.sex?.name)
            put("calorie_goal", profile.calorieGoal)
            put("protein_goal", profile.proteinGoal)
            put("fat_goal", profile.fatGoal)
            put("carbs_goal", profile.carbsGoal)
            put("height_cm", profile.heightCm)
            put("body_fat", profile.bodyFat)
            put("activity", profile.activity?.name)
            put("mass_goal", profile.massGoal?.name)
            put("rate_pct", profile.ratePct)
            put("custom_delta", profile.customDelta)
            put("goal_weight", profile.goalWeight)
            put("maintenance_mode", profile.maintenanceMode?.name)
            put("target_updated_at", profile.targetUpdatedAt?.toString())
            put("macro_split", profile.macroSplit?.name)
            put("onboarding_dismissed", if (profile.onboardingDismissed) 1 else 0)
            put("appearance", profile.appearance.name)
            put("dynamic_colors", if (profile.dynamicColors) 1 else 0)
            put("pause_media", if (profile.pauseMedia) 1 else 0)
            put("reminder_days", profile.reminderDays)
            put("reminder_hour", profile.reminderHour)
            put("keep_screen_on", if (profile.keepScreenOn) 1 else 0)
            put("supersets", if (profile.supersets) 1 else 0)
            put("creatine", if (profile.creatine) 1 else 0)
            put("creatine_hour", profile.creatineHour)
        }
        db.insertOrReplace("profile", values)
    }

    /**
     * Minutes d'entraînement par semaine, d'après les séances des [days] derniers
     * jours : de la première à la dernière série, plus la récup de la dernière, avec
     * un plancher de 20 min (échauffement non enregistré) et un plafond de 3 h. Sans
     * séance, la valeur par défaut de [Nutrition].
     */
    fun trainingMinutesPerWeek(days: Int = 28): Int {
        val since = localToday().minusDays((days - 1).toLong()).toString()
        val sessions = db.rawQuery(
            """
            SELECT ses.day, MIN(s.performed_at), MAX(s.performed_at),
                   (SELECT rest_seconds FROM set_entry WHERE session_id = ses.id ORDER BY performed_at DESC LIMIT 1)
            FROM session ses JOIN set_entry s ON s.session_id = ses.id
            WHERE ses.day >= ? GROUP BY ses.id
            """.trimIndent(),
            arrayOf(since)
        ).use {
            it.mapAll { c ->
                val span = (c.getLong(2) - c.getLong(1)) / 60_000.0 + c.getInt(3) / 60.0
                c.getString(0) to span.coerceIn(20.0, 180.0)
            }
        }
        if (sessions.isEmpty()) return Nutrition.DEFAULT_TRAINING_MINUTES_PER_WEEK
        // Fenêtre réelle : quelqu'un qui n'a que dix jours d'historique n'est pas
        // « inactif » les dix-huit autres.
        val first = sessions.minOf { it.first }
        val window = (localToday().toEpochDay() - LocalDate.parse(first).toEpochDay() + 1).coerceIn(7, days.toLong())
        return Math.round(sessions.sumOf { it.second } * 7.0 / window).toInt()
    }

    // ------------------------------------------------------------------ pesées

    fun addWeight(weight: Double, day: String = today()): Long =
        db.insert("weight_entry", Values().apply {
            put("day", day)
            put("measured_at", nowMillis())
            put("weight", weight)
        })

    fun latestWeight(): WeightEntry? =
        db.rawQuery(
            "SELECT id, day, measured_at, weight FROM weight_entry ORDER BY measured_at DESC LIMIT 1",
            null
        ).use { it.mapAll(::readWeight).firstOrNull() }

    /** Toutes les pesées, de la plus récente à la plus ancienne. */
    fun weightHistory(limit: Int = 60): List<WeightEntry> =
        db.rawQuery(
            "SELECT id, day, measured_at, weight FROM weight_entry ORDER BY measured_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { it.mapAll(::readWeight) }

    fun weightsBetween(from: String, to: String): List<WeightEntry> =
        db.rawQuery(
            "SELECT id, day, measured_at, weight FROM weight_entry WHERE day BETWEEN ? AND ? ORDER BY measured_at ASC",
            arrayOf(from, to)
        ).use { it.mapAll(::readWeight) }

    fun deleteWeight(id: Long) {
        db.delete("weight_entry", "id = ?", arrayOf(id.toString()))
    }

    // --------------------------------------------------------------------- 1RM

    fun addOneRm(exerciseId: Long, weight: Double, estimated: Boolean, day: String = today()): Long =
        db.insert("one_rm", Values().apply {
            put("exercise_id", exerciseId)
            put("day", day)
            put("recorded_at", nowMillis())
            put("weight", weight)
            put("estimated", if (estimated) 1 else 0)
        })

    fun latestOneRm(exerciseId: Long): OneRm? = oneRmHistory(exerciseId, limit = 1).firstOrNull()

    /** Historique du 1RM d'un exercice, du plus récent au plus ancien. */
    fun oneRmHistory(exerciseId: Long, limit: Int = 50): List<OneRm> {
        val sql = """
            SELECT o.id, o.exercise_id, e.name, o.day, o.recorded_at, o.weight, o.estimated
            FROM one_rm o JOIN exercise e ON e.id = o.exercise_id
            WHERE o.exercise_id = ?
            ORDER BY o.recorded_at DESC LIMIT ?
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(exerciseId.toString(), limit.toString())).use { it.mapAll(::readOneRm) }
    }

    fun oneRmBetween(from: String, to: String): List<OneRm> {
        val sql = """
            SELECT o.id, o.exercise_id, e.name, o.day, o.recorded_at, o.weight, o.estimated
            FROM one_rm o JOIN exercise e ON e.id = o.exercise_id
            WHERE o.day BETWEEN ? AND ?
            ORDER BY o.recorded_at ASC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(from, to)).use { it.mapAll(::readOneRm) }
    }

    fun deleteOneRm(id: Long) {
        db.delete("one_rm", "id = ?", arrayOf(id.toString()))
    }

    /**
     * Un résumé par exercice suivi, du point le plus récent au plus ancien.
     * Alimente la vue « Force maximale ».
     */
    fun oneRmSummaries(): List<OneRmSummary> =
        exercisesWithOneRm()
            .mapNotNull { id ->
                val history = oneRmHistory(id)
                val latest = history.firstOrNull() ?: return@mapNotNull null
                OneRmSummary(
                    exerciseId = id,
                    exerciseName = latest.exerciseName,
                    latest = latest,
                    previous = history.getOrNull(1),
                    pointCount = history.size
                )
            }
            .sortedByDescending { it.latest.recordedAt }

    /** Les exercices pour lesquels au moins un point de 1RM existe. */
    fun exercisesWithOneRm(): List<Long> =
        db.rawQuery("SELECT DISTINCT exercise_id FROM one_rm", null).use {
            it.mapAll { c -> c.getLong(0) }
        }

    /** Séances distinctes faites sur cet exercice depuis le dernier point de 1RM. */
    fun sessionsSinceLastOneRm(exerciseId: Long): Int {
        val since = latestOneRm(exerciseId)?.recordedAt ?: 0L
        return count(
            "SELECT COUNT(DISTINCT session_id) FROM set_entry WHERE exercise_id = ? AND performed_at > ?",
            arrayOf(exerciseId.toString(), since.toString())
        )
    }

    /** L'app propose un point de 1RM une fois le seuil de séances atteint. */
    fun shouldProposeOneRm(exerciseId: Long): Boolean =
        sessionsSinceLastOneRm(exerciseId) >= ONE_RM_SESSION_THRESHOLD

    /**
     * La série qui donne la meilleure estimation d'Epley depuis le dernier point
     * de 1RM : c'est elle qu'on propose comme base de calcul.
     */
    fun bestSetForOneRm(exerciseId: Long): SetEntry? {
        val since = latestOneRm(exerciseId)?.recordedAt ?: 0L
        val bodyweight = isBodyweight(exerciseId)
        val bodyWeight = latestWeight()?.weight
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds, s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.exercise_id = ? AND s.performed_at > ? AND s.reps <= $EPLEY_MAX_REPS
            ORDER BY s.performed_at DESC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(exerciseId.toString(), since.toString())).use { it.mapAll(::readSet) }
            .filter { it.repsToFailure <= EPLEY_MAX_REPS }
            .filter { if (bodyweight && bodyWeight != null) it.weight + bodyWeight > 0 else it.weight > 0 }
            .maxByOrNull { epley(if (bodyweight && bodyWeight != null) it.weight + bodyWeight else it.weight, it.repsToFailure) }
    }

    // -------------------------------------------------------------- objectifs

    /** Les objectifs fixés, ceux qui restent à décrocher d'abord. */
    fun goals(): List<ExerciseGoal> = goalTargets(null)
        .map(::hydrateGoal)
        .sortedWith(compareBy<ExerciseGoal> { it.reached }.thenByDescending { it.progress })

    fun goal(exerciseId: Long): ExerciseGoal? =
        goalTargets(exerciseId).firstOrNull()?.let(::hydrateGoal)

    /**
     * Fixe ou remplace l'objectif de l'exercice. Passer deux cibles nulles revient à
     * l'abandonner : un objectif vide n'existe pas.
     */
    fun saveGoal(exerciseId: Long, targetReps: Int?, targetWeight: Double?, targetDate: LocalDate? = null) {
        if (targetReps == null && targetWeight == null) {
            deleteGoal(exerciseId)
            return
        }
        val values = Values().apply {
            put("target_reps", targetReps)
            put("target_weight", targetWeight)
            put("target_date", targetDate?.toString())
        }
        // Mise à jour plutôt que remplacement : la date de création est ce qui dit
        // depuis quand le cap est visé, elle ne doit pas repartir à zéro à chaque retouche.
        val updated = db.update("exercise_goal", values, "exercise_id = ?", arrayOf(exerciseId.toString()))
        if (updated == 0) {
            values.put("exercise_id", exerciseId)
            values.put("created_at", nowMillis())
            db.insert("exercise_goal", values)
        }
    }

    fun deleteGoal(exerciseId: Long) {
        db.delete("exercise_goal", "exercise_id = ?", arrayOf(exerciseId.toString()))
    }

    private class GoalTarget(
        val exerciseId: Long,
        val name: String,
        val reps: Int?,
        val weight: Double?,
        val createdAt: Long,
        val targetDate: LocalDate?
    )

    private fun goalTargets(exerciseId: Long?): List<GoalTarget> {
        val sql = """
            SELECT g.exercise_id, e.name, g.target_reps, g.target_weight, g.created_at, g.target_date
            FROM exercise_goal g JOIN exercise e ON e.id = g.exercise_id
            ${if (exerciseId != null) "WHERE g.exercise_id = ?" else ""}
            ORDER BY g.created_at DESC
        """.trimIndent()
        val args = exerciseId?.let { arrayOf(it.toString()) }
        return db.rawQuery(sql, args).use {
            it.mapAll { c ->
                GoalTarget(
                    exerciseId = c.getLong(0),
                    name = c.getString(1),
                    reps = if (c.isNull(2)) null else c.getInt(2),
                    weight = if (c.isNull(3)) null else c.getDouble(3),
                    createdAt = c.getLong(4),
                    targetDate = c.getStringOrNull(5)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                )
            }
        }
    }

    private fun hydrateGoal(target: GoalTarget) = ExerciseGoal(
        exerciseId = target.exerciseId,
        exerciseName = shownName(target.exerciseId, target.name),
        targetReps = target.reps,
        targetWeight = target.weight,
        createdAt = target.createdAt,
        targetDate = target.targetDate,
        achievedBy = firstSetMeeting(target.exerciseId, target.reps ?: 1, target.weight ?: 0.0),
        bestSet = bestSetTowardGoal(target.exerciseId, target.reps, target.weight),
        record = goalRecord(target.exerciseId, target.reps, target.weight)
    )

    /**
     * Le record de l'objectif, le dernier jour où il a été attaqué, et les séances
     * écoulées depuis.
     *
     * Tout se relit des séries : rien n'est stocké, donc corriger ou supprimer une
     * série recalcule le record au lieu de laisser un faux souvenir.
     */
    private fun goalRecord(exerciseId: Long, targetReps: Int?, targetWeight: Double?): GoalRecord? {
        val sets = exerciseSets(exerciseId)
        if (sets.isEmpty()) return null

        val scored = sets.map { it.day to goalScore(it, targetReps, targetWeight) }
        val best = scored.map { it.second }.maxWith(ScoreOrder)
        val attempts = scored.filter { ScoreOrder.compare(it.second, best) == 0 }.map { it.first }
        val last = attempts.last()
        return GoalRecord(
            recordDay = attempts.first(),
            lastAttemptDay = last,
            // Une séance = un jour où l'exercice a été travaillé, fût-ce d'une seule série.
            sessionsSince = sets.map { it.day }.distinct().count { it > last }
        )
    }

    /**
     * Ce que vaut une série face à l'objectif : d'abord la moitié la moins remplie —
     * la même mesure que l'avancement, mais sans plafond, sans quoi tout ce qui
     * dépasse la cible se vaudrait. À égalité, la série la plus chargée puis la plus
     * longue l'emporte : onze tractions lestées valent mieux qu'onze à vide.
     */
    private fun goalScore(
        set: SetEntry,
        targetReps: Int?,
        targetWeight: Double?
    ): Triple<Double, Double, Int> {
        val reps = targetReps?.takeIf { it > 0 }?.let { set.reps.toDouble() / it } ?: Double.MAX_VALUE
        val weight = targetWeight?.takeIf { it > 0 }?.let { set.weight / it } ?: Double.MAX_VALUE
        return Triple(minOf(reps, weight), set.weight, set.reps)
    }

    private val ScoreOrder: Comparator<Triple<Double, Double, Int>> =
        compareBy({ it.first }, { it.second }, { it.third })

    /**
     * Les séries d'un exercice, de la plus ancienne à la plus récente. Le jour retenu
     * est celui de la série elle-même, comme partout ailleurs sur l'écran des
     * objectifs : les dates affichées viennent alors toutes de la même source.
     */
    private fun exerciseSets(exerciseId: Long): List<SetEntry> {
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds,
                   s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.exercise_id = ?
            ORDER BY s.performed_at ASC, s.id ASC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(exerciseId.toString())).use { it.mapAll(::readSet) }
    }

    /**
     * La première série à avoir rempli l'objectif — c'est elle qui en donne la date.
     * Les deux conditions valent dans la même série : « 100 kg × 5 » n'est pas
     * décroché par 100 kg à 1 répétition suivis de 60 kg à 5.
     */
    private fun firstSetMeeting(exerciseId: Long, minReps: Int, minWeight: Double): SetEntry? {
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds, s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.exercise_id = ? AND s.reps >= ? AND s.weight >= ?
            ORDER BY s.performed_at ASC, s.id ASC LIMIT 1
        """.trimIndent()
        return db.rawQuery(
            sql,
            arrayOf(exerciseId.toString(), minReps.toString(), minWeight.toString())
        ).use { it.mapAll(::readSet).firstOrNull() }
    }

    /**
     * La série qui approche le plus de l'objectif : on classe par le plus faible des
     * deux taux d'avancement, sans quoi une charge maximale à une répétition passerait
     * pour le meilleur essai sur un objectif qui en demande dix.
     */
    private fun bestSetTowardGoal(exerciseId: Long, targetReps: Int?, targetWeight: Double?): SetEntry? {
        // Les cibles sortent de la base, jamais d'une saisie brute : les écrire dans le
        // SQL évite de faire porter un calcul à un paramètre lié sous forme de texte.
        val repsRatio =
            if (targetReps != null && targetReps > 0) "MIN(1.0, s.reps * 1.0 / $targetReps)" else "1.0"
        val weightRatio =
            if (targetWeight != null && targetWeight > 0) "MIN(1.0, s.weight / $targetWeight)" else "1.0"
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds, s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.exercise_id = ?
            ORDER BY MIN($repsRatio, $weightRatio) DESC, s.weight DESC, s.reps DESC LIMIT 1
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(exerciseId.toString())).use {
            it.mapAll(::readSet).firstOrNull()
        }
    }

    /** La série la plus lourde jamais faite : point de départ pour fixer une charge. */
    fun heaviestSet(exerciseId: Long): SetEntry? = bestSetTowardGoal(exerciseId, null, null)

    /** La série la plus longue jamais faite : point de départ pour fixer des répétitions. */
    fun longestSet(exerciseId: Long): SetEntry? {
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds, s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.exercise_id = ?
            ORDER BY s.reps DESC, s.weight DESC LIMIT 1
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(exerciseId.toString())).use {
            it.mapAll(::readSet).firstOrNull()
        }
    }

    // ----------------------------------------------------------------- VAMEVAL

    /** Tests VAMEVAL, du plus récent au plus ancien. */
    fun vamevalTests(limit: Int = 50): List<VamevalTest> =
        db.rawQuery(
            "SELECT id, day, recorded_at, stage FROM vameval ORDER BY recorded_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { it.mapAll(::readVameval) }

    fun addVamevalTest(stage: Double, day: String = today()): Long =
        db.insert("vameval", Values().apply {
            put("day", day)
            put("recorded_at", nowMillis())
            put("stage", stage)
        })

    fun deleteVamevalTest(id: Long) {
        db.delete("vameval", "id = ?", arrayOf(id.toString()))
    }

    /** L'objectif de palier, avec l'état des tests qui disent où on en est. */
    fun vamevalGoal(): VamevalGoal? {
        val row = db.rawQuery("SELECT target_stage, created_at FROM vameval_goal WHERE id = 1", null)
            .use { c -> if (c.moveToFirst()) c.getDouble(0) to c.getLong(1) else null }
            ?: return null

        val tests = vamevalTests()
        return VamevalGoal(
            targetStage = row.first,
            createdAt = row.second,
            latest = tests.firstOrNull(),
            best = tests.maxByOrNull { it.stage },
            // Le premier test à avoir franchi le palier : c'est lui qui en donne la date.
            achievedBy = tests.filter { it.stage >= row.first }.minByOrNull { it.recordedAt }
        )
    }

    fun saveVamevalGoal(targetStage: Double) {
        db.insertOrReplace("vameval_goal", Values().apply {
                put("id", 1)
                put("target_stage", targetStage)
                put("created_at", nowMillis())
            })
    }

    fun deleteVamevalGoal() {
        db.delete("vameval_goal", "id = 1", emptyArray())
    }

    private fun readVameval(c: Rows) = VamevalTest(
        id = c.getLong(0),
        day = c.getString(1),
        recordedAt = c.getLong(2),
        stage = c.getDouble(3)
    )

    // ------------------------------------------------------------- calendrier

    /** Les journées d'entraînement de la période, indexées par jour ISO. */
    fun trainingDays(from: String, to: String): Map<String, TrainingDay> {
        val refs = strengthRefs()
        return setsBetween(from, to)
            .groupBy({ it.first }, { it.second })
            .mapValues { (day, sets) ->
                TrainingDay(
                    day = day,
                    setCount = sets.size,
                    volumeKg = sets.sumOf { it.reps * it.weight },
                    intensity = meanIntensity(sets, refs),
                    exerciseCount = sets.map { it.exerciseId }.distinct().size
                )
            }
    }

    /**
     * Le volume soulevé semaine par semaine sur les [weeks] dernières, la courante
     * comprise. Les semaines sans séance sont présentes à zéro : un trou se voit.
     */
    fun weeklyVolume(weeks: Int = 12): List<WeekVolume> {
        val thisMonday = localToday().mondayOfWeek()
        val firstMonday = thisMonday.minusWeeks((weeks - 1).toLong())
        val bySets = setsBetween(firstMonday.toString(), today().toString())
            .groupBy { LocalDate.parse(it.first).mondayOfWeek().toString() }
        return (0 until weeks).map { i ->
            val monday = firstMonday.plusWeeks(i.toLong()).toString()
            val sets = bySets[monday].orEmpty()
            WeekVolume(
                weekStart = monday,
                volumeKg = sets.sumOf { it.second.reps * it.second.weight },
                setCount = sets.size
            )
        }
    }

    /** Le volume de la période par groupe musculaire, du plus travaillé au moins. */
    fun volumeByMuscle(from: String, to: String): List<MuscleVolume> {
        val sql = """
            SELECT e.muscle, SUM(s.reps * s.weight), COUNT(*)
            FROM set_entry s
            JOIN exercise e ON e.id = s.exercise_id
            JOIN session ses ON ses.id = s.session_id
            WHERE ses.day BETWEEN ? AND ?
            GROUP BY e.muscle
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(from, to)).use {
            it.mapAll { c -> MuscleVolume(muscleOf(c.getString(0)), c.getDouble(1), c.getInt(2)) }
        }.sortedWith(compareByDescending<MuscleVolume> { it.volumeKg }.thenByDescending { it.setCount })
    }

    /**
     * Séries difficiles par muscle entre deux jours inclus, du plus travaillé au moins
     * travaillé. Une série notée « 4 et plus » en réserve ne compte pas.
     */
    fun hardSetsByMuscle(from: String, to: String): List<MuscleSets> {
        val sql = """
            SELECT e.muscle, COUNT(*)
            FROM set_entry s
            JOIN exercise e ON e.id = s.exercise_id
            JOIN session ses ON ses.id = s.session_id
            WHERE ses.day BETWEEN ? AND ? AND e.muscle IS NOT NULL
              AND (s.rir IS NULL OR s.rir <= ${VolumeLandmarks.HARD_RIR_MAX})
            GROUP BY e.muscle
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(from, to)).use {
            it.mapAll { c -> muscleOf(c.getString(0))?.let { m -> MuscleSets(m, c.getInt(1)) } }
        }.filterNotNull().filter { it.muscle != Muscle.AUTRE }.sortedByDescending { it.sets }
    }

    /** Le muscle principal de chaque exercice qui en a un. */
    fun exerciseMuscles(): Map<Long, Muscle> =
        exercisesByUsage().mapNotNull { e -> e.muscle?.let { e.id to it } }.toMap()

    /**
     * Le bilan de la surcharge progressive d'une séance, mouvement par mouvement : la
     * référence avant la première série de la séance, celle d'après, et le seuil qu'il
     * fallait atteindre. Les tenues chronométrées n'y sont pas : leurs « reps » sont
     * des secondes.
     */
    fun overloadChecks(sessionId: Long): List<OverloadCheck> {
        val sets = sessionSets(sessionId)
        if (sets.isEmpty()) return emptyList()
        val start = sets.minOf { it.performedAt }
        val bodyweightIds = bodyweightExerciseIds()
        val bodyWeight = latestWeight()?.weight
        val beforeRefs = strengthRefs(before = start)
        val beforeEstimates = strengthRefs(before = start, includeRecorded = false)
        val afterRefs = strengthRefs()
        return sets.groupBy { it.exerciseId }
            .filterKeys { catalogueKey(it) !in Catalogue.TIMED }
            .map { (id, forExercise) ->
                val load = { s: SetEntry -> systemLoad(s.exerciseId, s.weight, bodyweightIds, bodyWeight) }
                val before = beforeRefs[id]
                val best = Overload.bestSet(forExercise, load)
                OverloadCheck(
                    exerciseId = id,
                    exerciseName = forExercise.first().exerciseName,
                    before = before?.weight,
                    after = afterRefs[id]?.weight,
                    threshold = Overload.threshold(beforeEstimates[id]?.weight, before?.takeIf { it.measured }?.weight),
                    best = best,
                    bestEstimate = best?.let { epley(load(it), it.repsToFailure) },
                    bestLoad = best?.let(load),
                    bodyWeight = bodyWeight.takeIf { id in bodyweightIds }
                )
            }
    }

    /** Le détail d'une journée, exercice par exercice, du plus lourd au plus léger. */
    fun dayExercises(day: String): List<DayExercise> {
        val refs = strengthRefs()
        return setsBetween(day, day)
            .map { it.second }
            .groupBy { it.exerciseId }
            .map { (exerciseId, sets) ->
                DayExercise(
                    exerciseId = exerciseId,
                    name = sets.first().exerciseName,
                    charges = dayCharges(exerciseId, sets),
                    volumeKg = sets.sumOf { it.reps * it.weight },
                    intensity = meanIntensity(sets, refs)
                )
            }
            .sortedByDescending { it.volumeKg }
    }

    /**
     * Les séries d'un exercice rassemblées par charge, de la plus lourde à la plus
     * légère. Une charge tient sur une seule ligne, même si les répétitions ont varié :
     * c'est là qu'on veut lire le total, pas éparpillé sur deux lignes à 80 kg.
     */
    private fun dayCharges(exerciseId: Long, sets: List<SetEntry>): List<ChargeGroup> =
        sets.groupBy { it.weight }
            .map { (weight, atWeight) -> ChargeGroup(exerciseId, weight, atWeight) }
            .sortedByDescending { it.weight }

    /**
     * Charge moyenne rapportée au maximum, en moyenne simple sur les séries.
     * Les séries sans charge ou sans référence de force sont écartées : les compter
     * comme 0 % ferait chuter l'intensité d'une séance à cause du gainage.
     */
    private fun meanIntensity(sets: List<SetEntry>, refs: Map<Long, StrengthRef>): Double? {
        val ratios = sets.mapNotNull { set ->
            val ref = refs[set.exerciseId] ?: return@mapNotNull null
            val load = ref.systemLoad(set.weight)
            if (load <= 0 || ref.weight <= 0) null else load / ref.weight
        }
        return if (ratios.isEmpty()) null else ratios.average()
    }

    /** Les séries de la période, chacune avec le jour de sa séance. */
    private fun setsBetween(from: String, to: String): List<Pair<String, SetEntry>> {
        val sql = """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds,
                   s.performed_at, s.rir, ses.day
            FROM set_entry s
            JOIN exercise e ON e.id = s.exercise_id
            JOIN session ses ON ses.id = s.session_id
            WHERE ses.day BETWEEN ? AND ?
            ORDER BY ses.day ASC, s.performed_at ASC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(from, to)).use {
            it.mapAll { c -> c.getString(9) to readSet(c) }
        }
    }

    // ------------------------------------------------- référence de force

    /**
     * La force maximale de référence d'un exercice : la plus élevée entre le dernier
     * 1RM enregistré et la meilleure estimation tirée des séries passées.
     *
     * Attendre un 1RM testé serait absurde — quelqu'un qui a poussé 90 kg à 4 reps a
     * déjà dit l'essentiel de sa force. L'estimation vaut donc référence par défaut,
     * et la provenance est affichée partout où la valeur sert.
     */
    fun strengthRef(exerciseId: Long): StrengthRef? = strengthRefs(exerciseId)[exerciseId]

    /** Références de force par exercice — [only] pour n'en calculer qu'une. */
    /** Les exercices au poids du corps (tractions, dips…) : leur charge réelle inclut le corps. */
    fun bodyweightExerciseIds(): Set<Long> =
        db.rawQuery("SELECT id FROM exercise WHERE equipment = ?", arrayOf(Equipment.CORPS.name))
            .use { it.mapAll { c -> c.getLong(0) } }.toSet()

    fun isBodyweight(exerciseId: Long): Boolean = exerciseId in bodyweightExerciseIds()

    /** Les exercices à la barre : c'est pour eux qu'on compte les disques. */
    fun barbellExerciseIds(): Set<Long> =
        db.rawQuery("SELECT id FROM exercise WHERE equipment = ?", arrayOf(Equipment.BARRE.name))
            .use { it.mapAll { c -> c.getLong(0) } }.toSet()

    /**
     * Charge système d'une série : le lest plus le corps sur un exercice au poids du
     * corps, la charge seule sinon. C'est elle qu'Epley doit voir : 25 kg de lest sur
     * une traction, c'est 111 kg soulevés, pas 25.
     */
    private fun systemLoad(exerciseId: Long, added: Double, bodyweightIds: Set<Long>, bodyWeight: Double?): Double =
        if (exerciseId in bodyweightIds && bodyWeight != null) added + bodyWeight else added

    /**
     * Le jour avec ses compléments tournés pour le cycle en cours ([Variation]) : un
     * geste de la même famille, qui n'est ni un objectif, ni un mouvement principal du
     * programme, ni déjà dans le jour.
     */
    fun rotatedDay(day: ProgramDay, program: Program, cycle: Int): ProgramDay {
        val goalIds = goals().filter { !it.reached }.map { it.exerciseId }.toSet()
        val mainIds = program.days.flatMap { it.items }.filter { it.loadKind != LoadKind.LIBRE }.map { it.exerciseId }.toSet()
        val byKey = exercisesByUsage().filter { it.key != null }.associateBy { it.key!! }
        val alternatives = { item: ProgramItem, taken: Set<Long> ->
            Variation.siblings(item.exerciseKey)
                .mapNotNull { byKey[it] }
                .filter { it.id !in taken && it.id !in goalIds && it.id !in mainIds }
                .take(Variation.MAX_OPTIONS)
        }
        val catalogue = exercisesByUsage()
        val muscles = catalogue.mapNotNull { e -> e.muscle?.let { e.id to it } }.toMap()
        // Pour un muscle qui manque : les compléments des mouvements du jour d'abord (le
        // développé militaire pour le couché), puis les exercices les plus pratiqués.
        // Jamais un mouvement visé, un grand mouvement ou sa variante, ni une tenue.
        val pick = { muscle: Muscle, taken: Set<Long> ->
            val dayKeys = day.items.mapNotNull { it.exerciseKey }
            val complements = (dayKeys + dayKeys.mapNotNull { Variation.liftOf(it) })
                .flatMap { Coach.COMPLEMENTS[it].orEmpty() }.mapNotNull { byKey[it] }
            (complements + catalogue).firstOrNull {
                it.muscle == muscle && it.id !in taken && it.id !in goalIds && it.id !in mainIds &&
                    Variation.liftOf(it.key) == null && it.key !in Variation.LIFT_VARIANTS.keys && it.key !in Catalogue.TIMED
            }
        }
        val splitOf = { item: ProgramItem ->
            Prilepin.splitOf(Prilepin.PlanExercise(item.exerciseId, item.exerciseName, muscles[item.exerciseId], key = item.exerciseKey))
        }
        val rotated = Variation.rotate(day, cycle, goalIds, alternatives, ::strengthRef)
        return Variation.balance(rotated, goalIds, muscles::get, splitOf, pick, ::strengthRef)
    }

    /**
     * Le jour tel que la séance le montre : le jour retenu ([dayId], sinon celui que
     * l'app propose), lu dans la phase en cours, ses compléments tournés, une série de
     * plus sur ce qui stagne, les exercices remplacés aujourd'hui, puis les supersets.
     * L'écran de séance, l'accueil, le widget et la notification lisent tous celui-ci.
     */
    fun plannedDay(program: Program, dayId: Long? = null): ProgramDay? {
        val phase = phaseFor(program)
        var day = (dayId?.let { programDay(it) } ?: suggestedProgramDay(program))
            ?.inPhase(phase, returnFactor()) ?: return null
        // Les compléments tournent d'un bloc de cycles à l'autre (principe de variation).
        if (program.periodized) day = rotatedDay(day, program, cycleIndex(program))
        // Un mouvement visé qui stagne depuis deux cycles : une série de plus aux compléments.
        day = Individualization.boost(day, stalledLifts(program), phase)
        day = applySwaps(day)
        if (profile().supersets) {
            val goalIds = goals().filter { !it.reached }.map { it.exerciseId }.toSet()
            day = Supersets.pair(day, goalIds, exerciseMuscles()::get)
        }
        return day
    }

    /**
     * « Pourquoi cette séance ? » pour [day], le jour tel que [plannedDay] le compose :
     * les principes qu'il met en œuvre, chiffres du jour à l'appui. [hasWarmup] : un
     * échauffement est proposé avant.
     */
    fun sessionReasons(program: Program, day: ProgramDay, hasWarmup: Boolean): List<SessionReason> {
        val today = localToday()
        val taper = taperAttempt()
        return SessionReasons.build(
            day = day, program = program, cycle = cycleIndex(program), phase = phaseFor(program),
            taper = taper, taperDaysLeft = taper?.let { Taper.daysLeft(today, it.day) },
            comeback = comeback(),
            skippedDeload = skippedDeload(program),
            rested = restedPick(program)?.takeIf { it.day.id == day.id },
            weekSets = hardSetsByMuscle(today.minusDays(7).toString(), today.minusDays(1).toString())
                .associate { it.muscle to it.sets },
            muscleOf = exerciseMuscles()::get,
            goalIds = goals().filter { !it.reached }.map { it.exerciseId }.toSet(),
            hasWarmup = hasWarmup,
            nameOf = ::exerciseName
        )
    }

    // ------------------------------------------------ exercices remplacés du jour

    /** Les remplacements d'un jour : ligne du programme → exercice choisi à sa place. */
    fun swaps(day: String = today()): Map<Long, Long> =
        db.rawQuery("SELECT item_id, exercise_id FROM day_swap WHERE day = ?", arrayOf(day))
            .use { c -> c.mapAll { it.getLong(0) to it.getLong(1) }.toMap() }

    /** Remplace la ligne [itemId] par [exerciseId] pour aujourd'hui ; null revient à l'exercice prévu. */
    fun swapExercise(itemId: Long, exerciseId: Long?, day: String = today()) {
        db.execSQL("DELETE FROM day_swap WHERE day = ? AND item_id = ?", arrayOf<Any?>(day, itemId))
        if (exerciseId != null) db.execSQL(
            "INSERT INTO day_swap (day, item_id, exercise_id) VALUES (?, ?, ?)",
            arrayOf<Any?>(day, itemId, exerciseId)
        )
        com.fonte.platform.refreshWidgets()
    }

    /**
     * Le jour avec les remplacements d'aujourd'hui. La ligne garde sa prescription
     * (séries, reps, %) ; la charge suit la force connue du remplaçant, et ses séries
     * comptent pour lui : la progression de l'exercice prévu n'est pas faussée.
     */
    fun applySwaps(day: ProgramDay): ProgramDay {
        val swaps = swaps()
        if (swaps.isEmpty()) return day
        val byId = exercisesByUsage().associateBy { it.id }
        return day.copy(items = day.items.map { item ->
            val ex = swaps[item.id]?.let { byId[it] } ?: return@map item
            item.copy(
                exerciseId = ex.id,
                exerciseName = ex.name,
                exerciseKey = ex.key,
                strength = strengthRef(ex.id),
                swappedFrom = item.exerciseName,
                rotatedFrom = null
            )
        })
    }

    /**
     * Les remplaçants proposés pour une ligne : la même famille de mouvements, les
     * variantes du même grand mouvement, ses compléments, puis le même muscle. Jamais
     * un exercice déjà dans le jour.
     */
    fun swapOptions(item: ProgramItem, day: ProgramDay, limit: Int = 6): List<Exercise> {
        val catalogue = exercisesByUsage()
        val byKey = catalogue.filter { it.key != null }.associateBy { it.key!! }
        val key = item.exerciseKey
        val lift = Variation.liftOf(key)
        val keys = Variation.siblings(key) +
            Variation.LIFT_VARIANTS[key].orEmpty() +
            listOfNotNull(lift) + lift?.let { Variation.LIFT_VARIANTS[it] }.orEmpty() +
            key?.let { Coach.COMPLEMENTS[it] }.orEmpty()
        val muscle = catalogue.firstOrNull { it.id == item.exerciseId }?.muscle
        val sameMuscle = muscle?.let { m -> catalogue.filter { it.muscle == m } }.orEmpty()
        val taken = day.items.map { it.exerciseId }.toSet() + item.exerciseId
        // L'exercice prévu se retrouve par « Revenir à… », pas dans la liste.
        return (keys.mapNotNull { byKey[it] } + sameMuscle)
            .distinctBy { it.id }
            .filter { it.id !in taken && it.name != item.swappedFrom }
            .take(limit)
    }

    // ------------------------------------------------ série suivante, depuis la notification

    /**
     * La charge proposée d'une ligne : celle du programme ; à charge libre, celle de la
     * série précédente de la séance, sinon la suggestion, sinon la dernière connue, et
     * le corps seul au poids du corps. Null quand rien ne permet de la proposer.
     */
    fun proposedWeight(item: ProgramItem, sessionSets: List<SetEntry>, bodyweightIds: Set<Long> = bodyweightExerciseIds()): Double? =
        when (item.loadKind) {
            LoadKind.LIBRE -> sessionSets.lastOrNull { it.exerciseId == item.exerciseId }?.weight
                ?: item.suggestedFreeLoad
                ?: lastSetFor(item.exerciseId)?.weight
                ?: (if (item.exerciseId in bodyweightIds) 0.0 else null)
            else -> item.resolvedWeight ?: lastSetFor(item.exerciseId)?.weight
        }

    /** La récup prévue après une série de [item], hors superset. */
    fun plannedRest(item: ProgramItem): Int =
        item.restSeconds ?: restSuggestions(item.exerciseId).firstOrNull()?.value?.toInt() ?: Duration.DEFAULT_REST_SECONDS

    /** La prochaine série de la séance du jour, ou null sans séance, sans programme, ou tout fait. */
    fun nextSet(): NextSet? {
        val sessionId = sessionFor() ?: return null
        val program = activeProgram() ?: return null
        val day = plannedDay(program, sessionProgramDayId(sessionId)) ?: return null
        val sets = sessionSets(sessionId)
        val bodyweightIds = bodyweightExerciseIds()
        return SessionFlow.next(day, sets) { proposedWeight(it, sets, bodyweightIds) }
    }

    /** Une série validée depuis la notification : la série faite, sa récup, et la suivante. */
    data class LoggedSet(val done: NextSet, val restSeconds: Int, val next: NextSet?)

    /**
     * « Série faite » depuis la notification : enregistre la prochaine série telle que
     * prévue (charge et reps proposées). Rien quand elle demande un choix : série au
     * max, ou charge inconnue ; elle se saisit alors dans l'app.
     */
    fun logNextSet(): LoggedSet? {
        val sessionId = sessionFor() ?: return null
        val program = activeProgram() ?: return null
        val dayId = sessionProgramDayId(sessionId)
        val day = plannedDay(program, dayId) ?: return null
        val bodyweightIds = bodyweightExerciseIds()
        val before = sessionSets(sessionId)
        val next = SessionFlow.next(day, before) { proposedWeight(it, before, bodyweightIds) } ?: return null
        if (!next.loggable) return null
        // Comme depuis l'écran : la séance n'est rattachée au jour qu'à sa première série.
        if (dayId == null) setSessionProgramDay(sessionId, next.item.dayId)
        val id = addSet(sessionId, next.item.exerciseId, next.item.effectiveReps, next.weight!!, 0)
        val after = sessionSets(sessionId)
        val rest = Supersets.restAfter(next.item, day, after, plannedRest(next.item))
        setRest(id, rest)
        return LoggedSet(next, rest, SessionFlow.next(day, after) { proposedWeight(it, after, bodyweightIds) })
    }

    // ------------------------------------------------ créatine

    fun creatineTaken(day: LocalDate = localToday()): Boolean =
        count("SELECT COUNT(*) FROM creatine_log WHERE day = ?", arrayOf(day.toString())) > 0

    /** Coche ou décoche la prise du jour, et repose le rappel en conséquence. */
    fun setCreatineTaken(taken: Boolean, day: LocalDate = localToday()) {
        if (taken) db.execSQL(
            "INSERT OR REPLACE INTO creatine_log (day, taken_at) VALUES (?, ?)",
            arrayOf<Any?>(day.toString(), nowMillis())
        ) else db.execSQL("DELETE FROM creatine_log WHERE day = ?", arrayOf<Any?>(day.toString()))
        com.fonte.platform.CreatineReminder.refresh()
    }

    /** Les jours de prise, pour la série en cours. */
    fun creatineDays(): Set<LocalDate> =
        db.rawQuery("SELECT day FROM creatine_log", null).use { c -> c.mapAll { LocalDate.parse(it.getString(0)) }.toSet() }

    /**
     * Les mouvements visés du programme (en % du 1RM) dont la référence n'a pas monté
     * depuis le début du cycle d'il y a [Individualization.STALL_CYCLES] cycles.
     */
    fun stalledLifts(program: Program): Set<Long> {
        if (!program.periodized || program.days.isEmpty()) return emptySet()
        val cycle = cycleIndex(program)
        if (cycle < Individualization.STALL_CYCLES) return emptySet()
        val since = programSessionStarts(program.id).getOrNull((cycle - Individualization.STALL_CYCLES) * program.days.size)
            ?: return emptySet()
        val then = strengthRefs(before = since)
        val now = strengthRefs()
        return program.days.flatMap { it.items }
            .filter { it.loadKind == LoadKind.POURCENT }
            .map { it.exerciseId }
            .filter { Individualization.stalled(then[it]?.weight, now[it]?.weight) }
            .toSet()
    }

    /** Ce que le widget affiche : le jour du programme, son détail, l'avancement. */
    data class TodaySummary(val title: String, val detail: String, val progress: String)

    /**
     * La séance du jour telle que l'écran de séance la montre (phase, reprise, rotation
     * des compléments, volume ajusté), résumée pour le widget.
     */
    fun todaySummary(): TodaySummary {
        val program = activeProgram()
        val sessionId = sessionFor()
        val sets = sessionId?.let { sessionSets(it) }.orEmpty()
        if (program == null) {
            return TodaySummary(
                S.t("seance_libre"), S.t("widget_sans_programme"),
                if (sets.isEmpty()) S.t("widget_pas_commencee") else "${sets.size} ${S.p("series", sets.size)}"
            )
        }
        val phase = phaseFor(program)
        val cycle = cycleIndex(program)
        val day = plannedDay(program, sessionId?.let { sessionProgramDayId(it) })
            ?: return TodaySummary(program.name, "", S.t("widget_pas_commencee"))
        val done = day.items.sumOf { minOf(it.doneIn(sets), it.effectiveSets) }
        val detail = listOfNotNull(
            program.takeIf { it.periodized }?.let { S.f("cycle", cycle + 1, phase.label) },
            day.durationLabel
        ).joinToString(" · ")
        val progress = when {
            day.setCount > 0 && done >= day.setCount -> S.f("jour_termine", S.f("sur", done, S.p("series", done), day.setCount))
            sets.isEmpty() -> S.f("widget_a_faire", day.setCount)
            else -> S.f("sur", done, S.p("series", done), day.setCount)
        }
        return TodaySummary(day.title, detail, progress)
    }

    /** Les dernières séances sur un exercice, hors la séance [exceptSession] (celle en cours). */
    fun exerciseHistory(exerciseId: Long, exceptSession: Long): List<HistoryDay> =
        ExerciseHistory.summarize(exerciseSets(exerciseId).filter { it.sessionId != exceptSession })

    /** La courbe de progression d'un objectif sur les six derniers mois, s'il y a de quoi la tracer. */
    fun goalCurve(goal: ExerciseGoal): GoalCurve? {
        val since = localToday().minusDays(GOAL_CURVE_DAYS).toString()
        return GoalCurves.build(goal, exerciseSets(goal.exerciseId).filter { it.day >= since }, ::oneRmEstimate)
    }

    private const val GOAL_CURVE_DAYS = 182L

    /** 1RM estimé d'une série, exprimé comme le lest (ou la charge) équivalent. */
    fun oneRmEstimate(set: SetEntry): Double {
        val bodyWeight = latestWeight()?.weight
        val ids = bodyweightExerciseIds()
        val system = epley(systemLoad(set.exerciseId, set.weight, ids, bodyWeight), set.repsToFailure)
        return if (set.exerciseId in ids && bodyWeight != null) Math.round((system - bodyWeight) * 10) / 10.0 else system
    }

    /**
     * [before] : ne compte que ce qui précède cet instant (séries et 1RM enregistrés),
     * pour lire la référence telle qu'elle était avant une séance. [includeRecorded] à
     * false rend la seule chaîne des estimations, sans les 1RM enregistrés.
     */
    private fun strengthRefs(only: Long? = null, before: Long? = null, includeRecorded: Boolean = true): Map<Long, StrengthRef> {
        val filter = (only?.let { "AND s.exercise_id = $it " } ?: "") + (before?.let { "AND s.performed_at < $it" } ?: "")
        val bodyweightIds = bodyweightExerciseIds()
        val bodyWeight = latestWeight()?.weight
        val out = mutableMapOf<Long, StrengthRef>()

        // Meilleure estimation par exercice, sur la charge système ; à égalité, la plus récente.
        db.rawQuery(
            """
            SELECT s.id, s.session_id, s.exercise_id, e.name, s.reps, s.weight, s.rest_seconds, s.performed_at, s.rir
            FROM set_entry s JOIN exercise e ON e.id = s.exercise_id
            WHERE s.reps <= $EPLEY_MAX_REPS $filter
            ORDER BY s.performed_at ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val set = readSet(c)
                // Une série avec sa marge notée vaut une série à l'échec de reps + marge.
                if (set.repsToFailure > EPLEY_MAX_REPS) continue
                val load = systemLoad(set.exerciseId, set.weight, bodyweightIds, bodyWeight)
                if (load <= 0) continue
                val estimate = epley(load, set.repsToFailure)
                val current = out[set.exerciseId]
                // La référence ne bouge que pour un vrai progrès : au moins 2,5 % au-dessus.
                // Une série qui égale l'ancienne (ou la dépasse d'un souffle) ne relève pas
                // toutes les charges du programme sur une bonne journée.
                if (current == null || estimate >= current.weight * Coach.REFERENCE_RAISE_THRESHOLD) {
                    out[set.exerciseId] = StrengthRef(
                        exerciseId = set.exerciseId,
                        exerciseName = set.exerciseName,
                        weight = estimate,
                        measured = false,
                        fromSet = set,
                        at = set.performedAt,
                        bodyWeight = bodyWeight.takeIf { set.exerciseId in bodyweightIds }
                    )
                }
            }
        }

        // Puis le dernier point enregistré (un lest, pour un exercice au poids du
        // corps), qui l'emporte s'il est au moins aussi haut.
        val recorded = mutableMapOf<Long, StrengthRef>()
        db.rawQuery(
            """
            SELECT o.exercise_id, e.name, o.weight, o.recorded_at
            FROM one_rm o JOIN exercise e ON e.id = o.exercise_id
            WHERE 1 = 1 ${only?.let { "AND o.exercise_id = $it" } ?: ""} ${before?.let { "AND o.recorded_at < $it" } ?: ""}
            ORDER BY o.recorded_at ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                recorded[id] = StrengthRef(
                    exerciseId = id,
                    exerciseName = shownName(id, c.getString(1)),
                    weight = systemLoad(id, c.getDouble(2), bodyweightIds, bodyWeight),
                    measured = true,
                    fromSet = null,
                    at = c.getLong(3),
                    bodyWeight = bodyWeight.takeIf { id in bodyweightIds }
                )
            }
        }
        if (!includeRecorded) return out
        for ((id, point) in recorded) {
            val estimate = out[id]
            if (estimate == null || point.weight >= estimate.weight) out[id] = point
        }
        return out
    }

    /**
     * Les exercices dont la force n'est connue que par estimation : ils méritent
     * d'apparaître dans le suivi de force au même titre que les autres.
     */
    fun estimatedOnlyStrength(): List<StrengthRef> {
        val tracked = exercisesWithOneRm().toSet()
        return strengthRefs().values
            .filter { it.exerciseId !in tracked }
            .sortedByDescending { it.at }
    }

    // ------------------------------------------------------------- programmes

    /** Programmes, l'actif en tête. */
    fun programs(): List<Program> =
        db.rawQuery(
            "SELECT id, name, active, created_at, periodized FROM program ORDER BY active DESC, created_at DESC",
            null
        ).use {
            it.mapAll { c -> Program(c.getLong(0), c.getString(1), c.getInt(2) == 1, c.getLong(3), periodized = c.getInt(4) == 1) }
        }.map { it.copy(days = programDays(it.id)) }

    fun program(id: Long): Program? =
        db.rawQuery(
            "SELECT id, name, active, created_at, periodized FROM program WHERE id = ?",
            arrayOf(id.toString())
        ).use { c ->
            if (!c.moveToFirst()) null
            else Program(c.getLong(0), c.getString(1), c.getInt(2) == 1, c.getLong(3), periodized = c.getInt(4) == 1)
        }?.let { it.copy(days = programDays(it.id)) }

    fun setPeriodized(id: Long, periodized: Boolean) {
        db.update("program", Values().apply { put("periodized", if (periodized) 1 else 0) }, "id = ?", arrayOf(id.toString()))
    }

    /**
     * Instants de début des séances qui ont suivi ce programme avant aujourd'hui, dans
     * l'ordre : la séance du jour ne compte pas encore dans le cycle.
     */
    private fun programSessionStarts(programId: Long): List<Long> =
        db.rawQuery(
            """
            SELECT s.started_at FROM session s JOIN program_day d ON d.id = s.program_day_id
            WHERE d.program_id = ? AND s.day < ? AND EXISTS (SELECT 1 FROM set_entry e WHERE e.session_id = s.id) ORDER BY s.started_at ASC
            """.trimIndent(),
            arrayOf(programId.toString(), localToday().toString())
        ).use { it.mapAll { c -> c.getLong(0) } }

    /** Jours des séances qui ont suivi ce programme. */
    private fun programSessionDays(programId: Long): List<String> =
        db.rawQuery(
            """
            SELECT s.day FROM session s JOIN program_day d ON d.id = s.program_day_id
            WHERE d.program_id = ? AND EXISTS (SELECT 1 FROM set_entry e WHERE e.session_id = s.id)
            """.trimIndent(),
            arrayOf(programId.toString())
        ).use { it.mapAll { c -> c.getString(0) } }

    /** Cycle en cours (0 = premier), stable toute la journée : voir [Coach.cycleIndex]. */
    fun cycleIndex(program: Program): Int =
        Coach.cycleIndex(programSessionDays(program.id), localToday().toString(), program.days.size)

    /** Phase du cycle en cours ; force tant que le programme n'est pas périodisé. */
    /** Les semaines tenues d'affilée (au moins 2 séances), jusqu'à aujourd'hui. */
    fun weeksKept(): Int {
        val today = localToday()
        val withToday = pastTrainingDays() + listOfNotNull(today.takeIf { sessionFor()?.let { id -> sessionSets(id).isNotEmpty() } == true })
        return Regularity.weeksKept(withToday, today)
    }

    /** Les jours où au moins une série a été faite, avant aujourd'hui. */
    fun pastTrainingDays(): List<LocalDate> =
        db.rawQuery(
            """
            SELECT DISTINCT ses.day FROM session ses
            WHERE ses.day < ? AND EXISTS (SELECT 1 FROM set_entry s WHERE s.session_id = ses.id)
            ORDER BY ses.day ASC
            """.trimIndent(),
            arrayOf(localToday().toString())
        ).use { it.mapAll { c -> LocalDate.parse(c.getString(0)) } }

    /** La reprise en cours après une pause d'au moins deux semaines, s'il y en a une. */
    fun comeback(): Comeback? = Reversibility.comeback(pastTrainingDays(), localToday())

    /** Part des charges habituelles du jour : moins de 1 en reprise, 1 sinon. */
    fun returnFactor(): Double = comeback()?.factor ?: 1.0

    fun phaseFor(program: Program): Phase = when {
        // Une reprise après une pause passe avant tout : le corps n'a plus ses charges.
        comeback() != null -> Phase.REPRISE
        // Une tentative de record prévue dans la semaine prime sur la phase du cycle.
        taperAttempt() != null -> Phase.AFFUTAGE
        // Une décharge qui saute laisse place à la phase du cycle suivant.
        program.periodized -> cycleIndex(program).let { if (skippedDeload(program) != null) Coach.phaseFor(it + 1) else Coach.phaseFor(it) }
        else -> Phase.FORCE
    }

    /**
     * La décharge du cycle en cours, quand elle saute parce que les deux semaines
     * d'avant ont été légères. Jugée au début du cycle de décharge (sa première séance,
     * ou aujourd'hui avant elle) : la décision ne change pas en cours de cycle.
     */
    fun skippedDeload(program: Program): SkippedDeload? {
        if (!program.periodized) return null
        val cycle = cycleIndex(program)
        if (Coach.phaseFor(cycle) != Phase.DECHARGE) return null
        val today = localToday()
        val anchor = programSessionDays(program.id).map { LocalDate.parse(it) }.filter { it < today }.sorted()
            .getOrNull(cycle * program.days.size) ?: today
        return Deload.skipped(pastTrainingDays(), anchor, program.days.size)
    }

    /**
     * Après une décharge, les mouvements en % du 1RM dont le point de force date d'avant
     * la décharge : c'est le moment de les retester.
     */
    fun retestCandidates(program: Program): List<Long> {
        if (!program.periodized) return emptyList()
        val cycle = cycleIndex(program)
        if (!Coach.isRetestCycle(cycle)) return emptyList()
        val starts = programSessionStarts(program.id)
        val deloadStart = starts.getOrNull((cycle - 1) * program.days.size) ?: return emptyList()
        return program.days.flatMap { it.items }
            .filter { it.loadKind == LoadKind.POURCENT }
            .map { it.exerciseId }.distinct()
            .filter { id -> (latestOneRm(id)?.recordedAt ?: 0L) < deloadStart }
    }

    /** Le programme que l'application suit dans les séances. */
    fun activeProgram(): Program? =
        db.rawQuery("SELECT id FROM program WHERE active = 1 LIMIT 1", null)
            .use { c -> if (c.moveToFirst()) c.getLong(0) else null }
            ?.let { program(it) }

    /**
     * Crée le programme avec son premier jour — un programme sans jour n'a rien à
     * montrer. Le premier programme créé devient l'actif d'office : sans ça, il
     * faudrait l'activer à la main pour qu'il serve à quelque chose.
     */
    fun createProgram(name: String, periodized: Boolean = false): Long {
        val first = count("SELECT COUNT(*) FROM program", emptyArray()) == 0
        val id = db.insert("program", Values().apply {
            put("name", name.trim())
            put("created_at", nowMillis())
            put("active", if (first) 1 else 0)
            put("periodized", if (periodized) 1 else 0)
        })
        addProgramDay(id)
        return id
    }

    /**
     * Programme force type d'après Prilepin : trois jours lourd / léger / moyen, les
     * exercices choisis prescrits en % du 1RM à la dose optimale de chaque zone. Les
     * charges suivront la force de l'usager ; à lui d'ajuster ensuite ligne par ligne.
     */
    /** Le programme force type sur les exercices choisis, tel qu'il sera créé. */
    fun prilepinPreview(
        exerciseIds: List<Long>, layout: List<Prilepin.Split> = emptyList(), targetMinutes: Int? = null,
        waves: Map<Prilepin.Split, Prilepin.Wave> = emptyMap()
    ): CoachPlan =
        Coach.plan(StrengthLevel.INTERMEDIAIRE, planExercises(exerciseIds), ::substituteFor, layout, targetMinutes, waves, ::fallbackFor, ::assistanceFor)

    /** Les autres exercices de la même famille, les plus pratiqués d'abord : de quoi remplir une séance longue. */
    fun fallbackFor(main: Prilepin.PlanExercise): List<Prilepin.PlanExercise> {
        val split = Prilepin.splitOf(main)
        return exercisesByUsage()
            .map { Prilepin.PlanExercise(it.id, it.name, it.muscle, key = it.key) }
            .filter { it.id != main.id && Prilepin.splitOf(it) == split }
    }

    /** Les objectifs en cours qui ne sont pas dans la sélection : à proposer plutôt qu'à reléguer en complément. */
    fun pendingGoalExerciseIds(): Set<Long> = goals().filter { !it.reached }.map { it.exerciseId }.toSet()

    fun createPrilepinProgram(
        exerciseIds: List<Long>, layout: List<Prilepin.Split> = emptyList(), targetMinutes: Int? = null,
        waves: Map<Prilepin.Split, Prilepin.Wave> = emptyMap(), name: String? = null
    ): Long = prilepinPreview(exerciseIds, layout, targetMinutes, waves).let { saveCoachPlan(it, name ?: autoName(it)) }

    /**
     * Le nom d'un programme généré : ses mouvements principaux et la date, pour que
     * deux programmes de la même famille se distinguent dans la liste.
     */
    fun autoName(plan: CoachPlan): String {
        val mains = plan.days.flatMap { d -> d.items.filter { it.percent != null || it.bodyweightOnly }.map { it.exercise.name } }.distinct()
        val lifts = when {
            mains.isEmpty() -> S.t("force_prilepin")
            mains.size <= 3 -> mains.joinToString(", ")
            else -> mains.take(2).joinToString(", ") + " +${mains.size - 2}"
        }
        return "$lifts · ${localToday().formatFr("d MMM")}"
    }

    /**
     * Compléments d'un mouvement : la table des mouvements de force quand elle le
     * connaît, sinon l'exercice le plus pratiqué du même muscle. Deux au plus.
     */
    fun assistanceFor(main: Prilepin.PlanExercise): List<Prilepin.PlanExercise> {
        val catalogue = exercisesByUsage()
        val byKey = catalogue.filter { it.key != null }.associateBy { it.key!! }
        val named = main.key?.let { Coach.COMPLEMENTS[it] }.orEmpty().mapNotNull { byKey[it] }
        val sameMuscle = main.muscle?.let { muscle -> catalogue.filter { it.muscle == muscle && it.id != main.id } }.orEmpty()
        return (named + sameMuscle).distinctBy { it.id }.filter { it.id != main.id }.take(2)
            .map { Prilepin.PlanExercise(it.id, it.name, it.muscle, key = it.key) }
    }

    /** La variante du jour léger, si elle existe au catalogue (soulevé de terre roumain). */
    fun substituteFor(main: Prilepin.PlanExercise): Prilepin.PlanExercise? =
        main.key?.let { Coach.LIGHT_DAY_VARIANT[it] }?.let { variant ->
            exercisesByUsage().firstOrNull { it.key == variant }
                ?.let { Prilepin.PlanExercise(it.id, it.name, it.muscle, key = it.key) }
        }

    /** L'état du parcours « Bien démarrer », relu dans les données. */
    fun onboarding(): OnboardingState = Onboarding.evaluate(
        profile = profile(),
        hasWeight = latestWeight() != null,
        goalCount = goals().size,
        hasActiveProgram = activeProgram() != null
    )

    fun dismissOnboarding() {
        saveProfile(profile().copy(onboardingDismissed = true))
    }

    /** Nombre de séances distinctes où l'exercice a été travaillé. */
    fun exerciseSessionCount(exerciseId: Long): Int =
        count("SELECT COUNT(DISTINCT session_id) FROM set_entry WHERE exercise_id = ?", arrayOf(exerciseId.toString()))

    /** Niveau estimé sur un exercice : standards de force quand ils existent, sinon l'expérience. */
    fun levelFor(exerciseId: Long): LevelEstimate =
        Coach.level(
            key = catalogueKey(exerciseId),
            oneRm = strengthRef(exerciseId)?.weight,
            bodyWeight = latestWeight()?.weight,
            sex = profile().sex,
            sessions = exerciseSessionCount(exerciseId)
        )

    /** Le réalisme de chaque objectif de charge en cours, dans l'ordre des objectifs. */
    fun outlooks(): List<Outlook> {
        val muscles = exercisesByUsage().associateBy { it.id }
        val bodyweightIds = bodyweightExerciseIds()
        val latest = latestWeight()?.weight
        val bodyWeight = latest ?: 0.0
        val sex = profile().sex
        return goals().filter { !it.reached }.mapNotNull { goal ->
            val exercise = muscles[goal.exerciseId]
            val plan = Prilepin.PlanExercise(goal.exerciseId, goal.exerciseName, exercise?.muscle, key = exercise?.key)
            Coach.outlook(
                goal = goal,
                currentOneRm = strengthRef(goal.exerciseId)?.weight,
                level = levelFor(goal.exerciseId),
                lower = Prilepin.isLowerBody(plan),
                systemOffset = if (goal.exerciseId in bodyweightIds) bodyWeight else 0.0,
                bodyWeight = latest,
                sex = sex,
                key = exercise?.key
            )
        }
    }

    /**
     * Le programme qui vise les objectifs en cours : les mouvements visés en
     * principal, un exercice d'assistance du même muscle (le plus pratiqué) chacun.
     */
    fun goalPlan(layout: List<Prilepin.Split> = emptyList(), targetMinutes: Int? = null, waves: Map<Prilepin.Split, Prilepin.Wave> = emptyMap()): CoachPlan {
        val exercises = exercisesByUsage()
        val byId = exercises.associateBy { it.id }
        val pending = goals().filter { !it.reached }
        val bodyweightIds = bodyweightExerciseIds()
        val mains = pending.map {
            Prilepin.PlanExercise(
                it.exerciseId, it.exerciseName, byId[it.exerciseId]?.muscle,
                repsGoal = it.targetReps?.takeIf { _ -> it.targetWeight == null && it.exerciseId in bodyweightIds },
                key = byId[it.exerciseId]?.key
            )
        }
        val mainIds = mains.map { it.id }.toSet()
        val level = Coach.overallLevel(pending.map { levelFor(it.exerciseId).level })
        return Coach.plan(level, mains, ::substituteFor, layout, targetMinutes, waves, ::fallbackFor, ::assistanceFor)
    }

    /** Le programme en texte avec ses objectifs et la force de départ, prêt à coller. */
    fun programText(program: Program): String = ProgramText.build(
        program = program,
        goals = goals(),
        outlooks = outlooks(),
        refs = strengthRefs(),
        bodyWeight = latestWeight()?.weight,
        cycle = cycleIndex(program),
        phase = phaseFor(program),
        returnFactor = returnFactor()
    )

    fun createGoalProgram(plan: CoachPlan, name: String? = null): Long =
        saveCoachPlan(plan, name ?: autoName(plan))

    private fun saveCoachPlan(plan: CoachPlan, name: String): Long {
        val id = createProgram(name, periodized = true)
        val firstDay = programDays(id).first().id
        plan.days.forEachIndexed { index, day ->
            val dayId = if (index == 0) firstDay.also { renameProgramDay(it, day.name) } else addProgramDay(id, day.name)
            day.items.forEach { item ->
                saveProgramItem(
                    dayId = dayId, itemId = null, exerciseId = item.exercise.id,
                    sets = item.sets, reps = item.reps, percent = item.percent,
                    // Une ligne « au poids du corps » se prescrit comme une masse fixe de 0 kg.
                    weight = if (item.bodyweightOnly) 0.0 else null,
                    restSeconds = item.restSeconds, amrap = item.amrap
                )
            }
        }
        return id
    }

    /** Les exercices demandés, avec leur muscle, dans l'ordre du catalogue. */
    fun planExercises(exerciseIds: List<Long>): List<Prilepin.PlanExercise> {
        val wanted = exerciseIds.toSet()
        return exercisesByUsage()
            .filter { it.id in wanted }
            .map { Prilepin.PlanExercise(it.id, it.name, it.muscle, key = it.key) }
    }

    /** Les exercices du catalogue de clés [keys] qui existent en base, dans l'ordre demandé. */
    fun exerciseIdsByKey(keys: List<String>): List<Long> = keys.mapNotNull { exerciseIdByKey(it) }

    fun renameProgram(id: Long, name: String) {
        db.update("program", Values().apply { put("name", name.trim()) }, "id = ?", arrayOf(id.toString()))
    }

    fun setActiveProgram(id: Long) {
        db.execSQL("UPDATE program SET active = 0")
        db.execSQL("UPDATE program SET active = 1 WHERE id = ?", arrayOf(id))
    }

    fun deleteProgram(id: Long) {
        db.delete("program", "id = ?", arrayOf(id.toString()))
    }

    fun addProgramDay(programId: Long, name: String? = null): Long {
        val next = count(
            "SELECT COALESCE(MAX(position), 0) FROM program_day WHERE program_id = ?",
            arrayOf(programId.toString())
        ) + 1
        return db.insert("program_day", Values().apply {
            put("program_id", programId)
            put("position", next)
            put("name", name?.trim()?.takeIf { it.isNotEmpty() })
        })
    }

    fun renameProgramDay(dayId: Long, name: String?) {
        db.update(
            "program_day",
            Values().apply { put("name", name?.trim()?.takeIf { it.isNotEmpty() }) },
            "id = ?",
            arrayOf(dayId.toString())
        )
    }

    /** Supprime le jour et renumérote les suivants : « jour 3 » ne doit pas subsister sans jour 2. */
    fun deleteProgramDay(dayId: Long) {
        val programId = db.rawQuery(
            "SELECT program_id FROM program_day WHERE id = ?",
            arrayOf(dayId.toString())
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else return }

        db.delete("program_day", "id = ?", arrayOf(dayId.toString()))
        renumberDays(programId)
    }

    private fun renumberDays(programId: Long) {
        val ids = db.rawQuery(
            "SELECT id FROM program_day WHERE program_id = ? ORDER BY position ASC",
            arrayOf(programId.toString())
        ).use { it.mapAll { c -> c.getLong(0) } }
        ids.forEachIndexed { index, id ->
            db.execSQL("UPDATE program_day SET position = ? WHERE id = ?", arrayOf<Any>(index + 1, id))
        }
    }

    fun programDay(dayId: Long): ProgramDay? =
        db.rawQuery(
            "SELECT id, program_id, position, name FROM program_day WHERE id = ?",
            arrayOf(dayId.toString())
        ).use { c ->
            if (!c.moveToFirst()) null
            else ProgramDay(c.getLong(0), c.getLong(1), c.getInt(2), c.getString(3))
        }?.let { it.copy(items = programItems(it.id, strengthRefs())) }

    private fun programDays(programId: Long): List<ProgramDay> {
        val refs = strengthRefs()
        return db.rawQuery(
            "SELECT id, program_id, position, name FROM program_day WHERE program_id = ? ORDER BY position ASC",
            arrayOf(programId.toString())
        ).use {
            it.mapAll { c -> ProgramDay(c.getLong(0), c.getLong(1), c.getInt(2), c.getString(3)) }
        }.map { it.copy(items = programItems(it.id, refs)) }
    }

    private fun programItems(dayId: Long, refs: Map<Long, StrengthRef>): List<ProgramItem> {
        val sql = """
            SELECT i.id, i.day_id, i.exercise_id, e.name, i.position, i.sets, i.reps, i.percent_1rm, i.weight,
                   i.rest_seconds, i.amrap, i.remedy, i.remedy_until
            FROM program_item i JOIN exercise e ON e.id = i.exercise_id
            WHERE i.day_id = ? ORDER BY i.position ASC
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(dayId.toString())).use {
            it.mapAll { c ->
                val exerciseId = c.getLong(2)
                ProgramItem(
                    id = c.getLong(0),
                    dayId = c.getLong(1),
                    exerciseId = exerciseId,
                    exerciseName = shownName(exerciseId, c.getString(3)),
                    exerciseKey = catalogueKey(exerciseId),
                    position = c.getInt(4),
                    sets = c.getInt(5),
                    reps = c.getInt(6),
                    percentOneRm = if (c.isNull(7)) null else c.getDouble(7),
                    weight = if (c.isNull(8)) null else c.getDouble(8),
                    strength = refs[exerciseId],
                    restSeconds = if (c.isNull(9)) null else c.getInt(9),
                    amrap = c.getInt(10) == 1,
                    remedy = c.getStringOrNull(11),
                    remedyUntil = if (c.isNull(12)) null else c.getInt(12)
                )
            }
        }
    }


    fun programItem(id: Long): ProgramItem? {
        val dayId = db.rawQuery("SELECT day_id FROM program_item WHERE id = ?", arrayOf(id.toString()))
            .use { c -> if (c.moveToFirst()) c.getLong(0) else return null }
        return programItems(dayId, strengthRefs()).firstOrNull { it.id == id }
    }

    /**
     * Enregistre une ligne. [percent] et [weight] s'excluent : une charge se prescrit
     * en pourcentage du maximum ou en kilos, jamais dans les deux à la fois.
     */
    fun saveProgramItem(
        dayId: Long,
        itemId: Long?,
        exerciseId: Long,
        sets: Int,
        reps: Int,
        percent: Double?,
        weight: Double?,
        restSeconds: Int? = null,
        amrap: Boolean = false,
        remedy: String? = null,
        remedyUntil: Int? = null
    ): Long {
        require(percent == null || weight == null) { "charge prescrite deux fois" }
        val values = Values().apply {
            put("exercise_id", exerciseId)
            put("sets", sets)
            put("reps", reps)
            put("percent_1rm", percent)
            put("weight", weight)
            put("rest_seconds", restSeconds?.takeIf { it > 0 })
            put("amrap", if (amrap) 1 else 0)
            put("remedy", remedy)
            put("remedy_until", remedyUntil)
        }
        if (itemId != null) {
            db.update("program_item", values, "id = ?", arrayOf(itemId.toString()))
            return itemId
        }
        val next = count(
            "SELECT COALESCE(MAX(position), 0) FROM program_item WHERE day_id = ?",
            arrayOf(dayId.toString())
        ) + 1
        values.put("day_id", dayId)
        values.put("position", next)
        return db.insert("program_item", values)
    }

    fun deleteProgramItem(id: Long) {
        db.delete("program_item", "id = ?", arrayOf(id.toString()))
    }

    /**
     * Déplace la ligne d'un cran. En bout de liste elle change de jour plutôt que de
     * rester bloquée : descendre depuis le bas d'un jour la met en tête du jour
     * suivant, monter depuis le haut la met en fin du jour précédent. Réorganiser un
     * programme, c'est surtout déplacer des exercices d'une séance à l'autre.
     *
     * Sans effet aux deux extrémités du programme : il n'y a pas de jour au-delà.
     */
    fun moveProgramItem(id: Long, up: Boolean) {
        val item = programItem(id) ?: return
        val neighbour = db.rawQuery(
            if (up) "SELECT id, position FROM program_item WHERE day_id = ? AND position < ? ORDER BY position DESC LIMIT 1"
            else "SELECT id, position FROM program_item WHERE day_id = ? AND position > ? ORDER BY position ASC LIMIT 1",
            arrayOf(item.dayId.toString(), item.position.toString())
        ).use { c -> if (c.moveToFirst()) c.getLong(0) to c.getInt(1) else null }

        if (neighbour != null) {
            db.execSQL("UPDATE program_item SET position = ? WHERE id = ?", arrayOf<Any>(neighbour.second, item.id))
            db.execSQL("UPDATE program_item SET position = ? WHERE id = ?", arrayOf<Any>(item.position, neighbour.first))
            return
        }

        val target = adjacentDay(item.dayId, up) ?: return
        // Position 0 = « avant tout le monde » ; la renumérotation remet la suite d'aplomb.
        val position = if (up) {
            count(
                "SELECT COALESCE(MAX(position), 0) FROM program_item WHERE day_id = ?",
                arrayOf(target.toString())
            ) + 1
        } else {
            0
        }
        db.execSQL(
            "UPDATE program_item SET day_id = ?, position = ? WHERE id = ?",
            arrayOf<Any>(target, position, item.id)
        )
        renumberItems(target)
        renumberItems(item.dayId)
    }

    /** Le jour qui précède ou suit [dayId] dans le même programme. */
    private fun adjacentDay(dayId: Long, previous: Boolean): Long? {
        val sql = """
            SELECT n.id FROM program_day d JOIN program_day n ON n.program_id = d.program_id
            WHERE d.id = ? AND n.position ${if (previous) "<" else ">"} d.position
            ORDER BY n.position ${if (previous) "DESC" else "ASC"} LIMIT 1
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(dayId.toString()))
            .use { c -> if (c.moveToFirst()) c.getLong(0) else null }
    }

    private fun renumberItems(dayId: Long) {
        val ids = db.rawQuery(
            "SELECT id FROM program_item WHERE day_id = ? ORDER BY position ASC",
            arrayOf(dayId.toString())
        ).use { it.mapAll { c -> c.getLong(0) } }
        ids.forEachIndexed { index, id ->
            db.execSQL("UPDATE program_item SET position = ? WHERE id = ?", arrayOf<Any>(index + 1, id))
        }
    }

    // ------------------------------------------------ programme et séance

    /**
     * Le jour à proposer : celui qui suit le dernier jour effectivement suivi, en
     * boucle. Seules les séances rattachées à un jour comptent, donc s'entraîner
     * hors programme ne fait pas avancer le cycle.
     */
    /**
     * Le jour proposé : le jour lourd après une courte pause ([restedPick]), sinon
     * celui qui suit le dernier jour fait.
     */
    fun suggestedProgramDay(program: Program): ProgramDay? =
        restedPick(program)?.day ?: nextProgramDay(program)

    /**
     * Après 3 à 13 jours sans séance, le prochain jour lourd plutôt que le jour suivant.
     * Ni pendant une reprise (plus de deux semaines d'arrêt), ni avant une tentative
     * prévue : l'affûtage décide alors de la séance.
     */
    fun restedPick(program: Program): RestedPick? {
        if (comeback() != null || taperAttempt() != null) return null
        val normal = nextProgramDay(program) ?: return null
        return Freshness.pick(pastTrainingDays(), localToday(), program.days, normal)
    }

    /**
     * Le jour qui suit le dernier jour fait (avec au moins une série) avant aujourd'hui,
     * dans l'ordre du programme. La séance du jour n'en fait pas partie : sa première
     * série ne doit pas déplacer le jour proposé (ni le choix « reposé ») en pleine séance.
     */
    fun nextProgramDay(program: Program): ProgramDay? {
        if (program.days.isEmpty()) return null
        val sql = """
            SELECT d.position FROM session s JOIN program_day d ON d.id = s.program_day_id
            WHERE d.program_id = ? AND s.day < ? AND EXISTS (SELECT 1 FROM set_entry e WHERE e.session_id = s.id)
            ORDER BY s.started_at DESC LIMIT 1
        """.trimIndent()
        val last = db.rawQuery(sql, arrayOf(program.id.toString(), localToday().toString()))
            .use { c -> if (c.moveToFirst()) c.getInt(0) else null }
            ?: return program.days.first()
        return program.days.firstOrNull { it.position == last % program.days.size + 1 }
            ?: program.days.first()
    }

    fun sessionProgramDayId(sessionId: Long): Long? =
        db.rawQuery("SELECT program_day_id FROM session WHERE id = ?", arrayOf(sessionId.toString()))
            .use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    fun setSessionProgramDay(sessionId: Long, dayId: Long?) {
        val values = Values()
        if (dayId == null) values.putNull("program_day_id") else values.put("program_day_id", dayId)
        db.update("session", values, "id = ?", arrayOf(sessionId.toString()))
    }

    /** « Jour 2 · Tirage » de la séance, pour le rapport. */
    fun sessionProgramLabel(sessionId: Long): String? {
        val sql = """
            SELECT p.name, d.position, d.name FROM session s
            JOIN program_day d ON d.id = s.program_day_id
            JOIN program p ON p.id = d.program_id
            WHERE s.id = ?
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(sessionId.toString())).use { c ->
            if (!c.moveToFirst()) null
            else {
                val dayName = c.getStringOrNull(2)?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                S.f("jour_3", c.getString(0), c.getInt(1), dayName)
            }
        }
    }

    // ----------------------------------------------------------------- helpers

    private fun readSet(c: Rows) = SetEntry(
        id = c.getLong(0),
        sessionId = c.getLong(1),
        exerciseId = c.getLong(2),
        exerciseName = shownName(c.getLong(2), c.getString(3)),
        reps = c.getInt(4),
        weight = c.getDouble(5),
        restSeconds = c.getInt(6),
        performedAt = c.getLong(7),
        rir = if (c.isNull(8)) null else c.getInt(8)
    )

    private fun readOneRm(c: Rows) = OneRm(
        id = c.getLong(0),
        exerciseId = c.getLong(1),
        exerciseName = shownName(c.getLong(1), c.getString(2)),
        day = c.getString(3),
        recordedAt = c.getLong(4),
        weight = c.getDouble(5),
        estimated = c.getInt(6) == 1
    )

    private fun readWeight(c: Rows) = WeightEntry(
        id = c.getLong(0),
        day = c.getString(1),
        measuredAt = c.getLong(2),
        weight = c.getDouble(3)
    )

    private fun readMealEntry(c: Rows) = MealEntry(
        id = c.getLong(0),
        mealId = c.getLong(1),
        name = c.getString(2),
        calories = c.getInt(3),
        protein = c.getDouble(4),
        refQuantity = c.getDouble(5),
        unit = unitOf(c.getString(6)),
        amount = c.getDouble(7),
        day = c.getString(8),
        consumedAt = c.getLong(9),
        fat = c.doubleOrNull(10),
        carbs = c.doubleOrNull(11)
    )

    private fun Rows.doubleOrNull(index: Int): Double? = if (isNull(index)) null else getDouble(index)

    private fun frenchDay(day: LocalDate): String = day.formatFr("d MMMM")

    private fun unitOf(name: String?): MealUnit =
        MealUnit.entries.firstOrNull { it.name == name } ?: MealUnit.UNITE

    private fun muscleOf(name: String?): Muscle? = Muscle.entries.firstOrNull { it.name == name }

    private fun equipmentOf(name: String?): Equipment? = Equipment.entries.firstOrNull { it.name == name }

    private fun count(sql: String, args: Array<out Any?>): Int =
        db.rawQuery(sql, args).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    private inline fun <T> Rows.mapAll(read: (Rows) -> T): List<T> {
        val out = mutableListOf<T>()
        while (moveToNext()) out += read(this)
        return out
    }
}
