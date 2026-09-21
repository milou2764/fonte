package com.fonte.data

import com.fonte.i18n.S

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Ce que java.time donnait et que kotlinx-datetime écrit autrement : les quelques
 * opérations de calendrier de Fonte, avec des noms qui ne changent pas.
 */
fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** Jour local d'un instant en millisecondes epoch. */
fun localDateOf(epochMillis: Long): LocalDate =
    Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date

fun LocalDate.plusDays(n: Long): LocalDate = plus(n.toInt(), DateTimeUnit.DAY)
fun LocalDate.minusDays(n: Long): LocalDate = minus(n.toInt(), DateTimeUnit.DAY)
fun LocalDate.plusWeeks(n: Long): LocalDate = plus(n.toInt(), DateTimeUnit.WEEK)
fun LocalDate.minusWeeks(n: Long): LocalDate = minus(n.toInt(), DateTimeUnit.WEEK)
fun LocalDate.plusMonths(n: Long): LocalDate = plus(n.toInt(), DateTimeUnit.MONTH)
fun LocalDate.toEpochDay(): Long = toEpochDays().toLong()
fun LocalDate.withDayOfMonth(day: Int): LocalDate = LocalDate(year, month, day)
fun LocalDate.isBefore(other: LocalDate): Boolean = this < other
fun LocalDate.isAfter(other: LocalDate): Boolean = this > other

/** Le lundi de la semaine du jour. */
fun LocalDate.mondayOfWeek(): LocalDate = minusDays((dayOfWeek.isoDayNumber - 1).toLong())

/** Années révolues entre deux dates (un âge). */
fun yearsBetween(from: LocalDate, to: LocalDate): Int {
    var years = to.year - from.year
    if (to.month.number < from.month.number || (to.month == from.month && to.day < from.day)) years--
    return years
}

fun daysBetween(from: LocalDate, to: LocalDate): Long = to.toEpochDay() - from.toEpochDay()

/** Un mois d'une année, ce que java.time appelait YearMonth. */
data class YearMonth(val year: Int, val month: Int) : Comparable<YearMonth> {
    val monthValue: Int get() = month
    fun atDay(day: Int): LocalDate = LocalDate(year, month, day)
    fun lengthOfMonth(): Int = atDay(1).plusMonths(1).minusDays(1).day
    fun atEndOfMonth(): LocalDate = atDay(lengthOfMonth())
    fun plusMonths(n: Long): YearMonth = from(atDay(1).plusMonths(n))
    fun minusMonths(n: Long): YearMonth = plusMonths(-n)
    override fun compareTo(other: YearMonth): Int = compareValuesBy(this, other, { it.year }, { it.month })

    companion object {
        fun from(date: LocalDate): YearMonth = YearMonth(date.year, date.month.number)
        fun now(): YearMonth = from(today())
    }
}

private val MONTHS_FR = listOf(
    "janvier", S.t("fevrier"), "mars", "avril", "mai", "juin",
    "juillet", S.t("aout"), "septembre", "octobre", "novembre", S.t("decembre")
)
private val MONTHS_SHORT_FR = listOf(
    S.t("janv"), S.t("fevr"), "mars", S.t("avr"), "mai", "juin",
    S.t("juil"), S.t("aout"), S.t("sept"), S.t("oct"), S.t("nov"), S.t("dec")
)
private val DAYS_FR = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

fun Month.frenchName(): String = MONTHS_FR[number - 1]
fun DayOfWeek.frenchName(): String = DAYS_FR[isoDayNumber - 1]

/**
 * Formatage à la française pour les motifs que Fonte emploie :
 * EEEE (jour en lettres), MMMM / LLLL (mois en lettres), MMM (abrégé),
 * dd / d, MM / M, yyyy.
 */
fun LocalDate.formatFr(pattern: String): String {
    val sb = StringBuilder()
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        if (c.isLetter()) {
            var j = i
            while (j < pattern.length && pattern[j] == c) j++
            val n = j - i
            sb.append(
                when (c) {
                    'E' -> if (n >= 4) dayOfWeek.frenchName() else dayOfWeek.frenchName().take(3)
                    'M', 'L' -> when {
                        n >= 4 -> month.frenchName()
                        n == 3 -> MONTHS_SHORT_FR[month.number - 1]
                        n == 2 -> month.number.toString().padStart(2, '0')
                        else -> month.number.toString()
                    }
                    'd' -> if (n >= 2) day.toString().padStart(2, '0') else day.toString()
                    'y' -> if (n <= 2) (year % 100).toString().padStart(2, '0') else year.toString()
                    else -> pattern.substring(i, j)
                }
            )
            i = j
        } else {
            sb.append(c)
            i++
        }
    }
    return sb.toString()
}

fun YearMonth.formatFr(pattern: String): String = atDay(1).formatFr(pattern)

/** « JJ/MM/AAAA » → date, ou null si ce n'en est pas une. */
fun parseFrDate(text: String): LocalDate? {
    val parts = text.split('/')
    if (parts.size != 3) return null
    val d = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val y = parts[2].toIntOrNull() ?: return null
    if (parts[2].length != 4) return null
    return runCatching { LocalDate(y, m, d) }.getOrNull()
}

/** Date ISO (« 2026-09-11 ») → date, ou null. */
fun parseIsoDate(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
