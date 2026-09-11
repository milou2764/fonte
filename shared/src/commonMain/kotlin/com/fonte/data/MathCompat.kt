package com.fonte.data

import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Les quelques fonctions de java.lang.Math que le code appelait, en Kotlin commun,
 * pour que le calcul soit le même sur Android et iOS sans réécrire chaque appel.
 */
object Math {
    const val PI: Double = kotlin.math.PI
    fun round(v: Double): Long = v.roundToLong()
    fun round(v: Float): Int = kotlin.math.round(v).toInt()
    fun abs(v: Double): Double = kotlin.math.abs(v)
    fun abs(v: Int): Int = kotlin.math.abs(v)
    fun abs(v: Long): Long = kotlin.math.abs(v)
    fun ceil(v: Double): Double = kotlin.math.ceil(v)
    fun floor(v: Double): Double = kotlin.math.floor(v)
    fun pow(a: Double, b: Double): Double = a.pow(b)
    fun log10(v: Double): Double = kotlin.math.log10(v)
    fun signum(v: Double): Double = kotlin.math.sign(v)
    fun max(a: Double, b: Double): Double = kotlin.math.max(a, b)
    fun min(a: Double, b: Double): Double = kotlin.math.min(a, b)
}

/** « %.0f » à la française : l'entier le plus proche, sans décimale. */
fun fmt0(v: Double): String = v.roundToLong().toString()

/** « %02d ». */
fun pad2(v: Long): String = v.toString().padStart(2, '0')
fun pad2(v: Int): String = v.toString().padStart(2, '0')
