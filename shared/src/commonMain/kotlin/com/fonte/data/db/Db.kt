package com.fonte.data.db

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.fonte.platform.Lock

/**
 * Petite surface d'accès à SQLite, calquée sur ce que le code faisait avec
 * android.database : rawQuery / insert / update / delete / execSQL. Dessous, le
 * pilote SQLite embarqué d'androidx, le même sur Android et iOS, qui ouvre le
 * fichier fonte.db existant tel quel.
 *
 * Chaque requête est lue en entier sous verrou puis rendue en mémoire : la
 * connexion n'est jamais partagée entre deux threads, et les tables restent petites.
 */
class Db(private val connection: SQLiteConnection, private val lock: Lock) {

    fun rawQuery(sql: String, args: Array<out Any?>? = null): Rows = lock.withLock {
        val stmt = connection.prepare(sql)
        try {
            bindAll(stmt, args)
            val count = stmt.getColumnCount()
            val rows = ArrayList<Array<Any?>>()
            while (stmt.step()) {
                rows += Array(count) { i -> cell(stmt, i) }
            }
            Rows(rows)
        } finally {
            stmt.close()
        }
    }

    fun execSQL(sql: String, args: Array<out Any?>? = null) = lock.withLock {
        val stmt = connection.prepare(sql)
        try {
            bindAll(stmt, args)
            stmt.step()
        } finally {
            stmt.close()
        }
    }

    fun insert(table: String, values: Values): Long = write(
        "INSERT INTO $table (${values.columns()}) VALUES (${values.marks()})",
        values.args()
    ) { lastRowId() }

    fun insertOrReplace(table: String, values: Values): Long = write(
        "INSERT OR REPLACE INTO $table (${values.columns()}) VALUES (${values.marks()})",
        values.args()
    ) { lastRowId() }

    fun update(table: String, values: Values, where: String, whereArgs: Array<out Any?>): Int = write(
        "UPDATE $table SET ${values.assignments()} WHERE $where",
        arrayOf(*values.args(), *whereArgs)
    ) { changes() }

    fun delete(table: String, where: String, whereArgs: Array<out Any?>): Int =
        write("DELETE FROM $table WHERE $where", whereArgs) { changes() }

    private fun <T> write(sql: String, args: Array<out Any?>, result: () -> T): T = lock.withLock {
        val stmt = connection.prepare(sql)
        try {
            bindAll(stmt, args)
            stmt.step()
        } finally {
            stmt.close()
        }
        result()
    }

    private fun lastRowId(): Long = scalar("SELECT last_insert_rowid()")
    private fun changes(): Int = scalar("SELECT changes()").toInt()

    private fun scalar(sql: String): Long {
        val stmt = connection.prepare(sql)
        try {
            return if (stmt.step()) stmt.getLong(0) else 0L
        } finally {
            stmt.close()
        }
    }

    private fun bindAll(stmt: SQLiteStatement, args: Array<out Any?>?) {
        args?.forEachIndexed { i, arg ->
            val index = i + 1
            when (arg) {
                null -> stmt.bindNull(index)
                is Long -> stmt.bindLong(index, arg)
                is Int -> stmt.bindLong(index, arg.toLong())
                is Boolean -> stmt.bindLong(index, if (arg) 1 else 0)
                is Double -> stmt.bindDouble(index, arg)
                is Float -> stmt.bindDouble(index, arg.toDouble())
                is ByteArray -> stmt.bindBlob(index, arg)
                else -> stmt.bindText(index, arg.toString())
            }
        }
    }

    private fun cell(stmt: SQLiteStatement, i: Int): Any? = when (stmt.getColumnType(i)) {
        androidx.sqlite.SQLITE_DATA_NULL -> null
        androidx.sqlite.SQLITE_DATA_INTEGER -> stmt.getLong(i)
        androidx.sqlite.SQLITE_DATA_FLOAT -> stmt.getDouble(i)
        androidx.sqlite.SQLITE_DATA_BLOB -> stmt.getBlob(i)
        else -> stmt.getText(i)
    }
}

/** Colonnes à écrire, dans l'ordre de saisie — l'équivalent de ContentValues. */
class Values {
    private val map = LinkedHashMap<String, Any?>()
    fun put(column: String, value: Any?) { map[column] = value }
    fun putNull(column: String) { map[column] = null }
    internal fun columns() = map.keys.joinToString(", ")
    internal fun marks() = map.keys.joinToString(", ") { "?" }
    internal fun assignments() = map.keys.joinToString(", ") { "$it = ?" }
    internal fun args(): Array<Any?> = map.values.toTypedArray()
}

/**
 * Le résultat d'une requête, lu comme un curseur : moveToFirst / moveToNext puis
 * getXxx(colonne). Les conversions suivent SQLite : un entier se lit en Double,
 * un réel en Long tronqué, tout se lit en texte.
 */
class Rows(private val rows: List<Array<Any?>>) {
    private var index = -1
    val count: Int get() = rows.size

    fun moveToFirst(): Boolean { index = 0; return rows.isNotEmpty() }
    fun moveToNext(): Boolean { index++; return index < rows.size }
    fun close() {}

    private fun cell(i: Int): Any? = rows[index][i]
    fun isNull(i: Int): Boolean = cell(i) == null
    fun getLong(i: Int): Long = when (val v = cell(i)) {
        null -> 0L
        is Long -> v
        is Double -> v.toLong()
        is String -> v.toLongOrNull() ?: v.toDoubleOrNull()?.toLong() ?: 0L
        else -> 0L
    }
    fun getInt(i: Int): Int = getLong(i).toInt()
    fun getDouble(i: Int): Double = when (val v = cell(i)) {
        null -> 0.0
        is Double -> v
        is Long -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: 0.0
        else -> 0.0
    }
    /** Texte de la colonne, chaîne vide pour NULL — comme le faisait le code Android. */
    fun getString(i: Int): String = cell(i)?.toString() ?: ""
    fun getStringOrNull(i: Int): String? = cell(i)?.toString()

    inline fun <T> use(block: (Rows) -> T): T = try { block(this) } finally { close() }
}
