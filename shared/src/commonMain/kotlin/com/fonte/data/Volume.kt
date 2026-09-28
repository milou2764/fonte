package com.fonte.data

import com.fonte.i18n.S

/** Où tombe un volume hebdomadaire par rapport aux repères. */
enum class VolumeZone(private val key: String) {
    TRES_BAS("vol_zone_tres_bas"),
    BAS("vol_zone_bas"),
    UTILE("vol_zone_utile"),
    HAUT("vol_zone_haut");

    val label: String get() = S.t(key)
}

/** Les séries difficiles d'un muscle sur une semaine glissante. */
data class MuscleSets(val muscle: Muscle, val sets: Int) {
    val zone: VolumeZone get() = VolumeLandmarks.zone(sets)
}

/**
 * Les repères de volume : le nombre de séries difficiles par muscle et par semaine.
 * Schoenfeld et al. (2017) trouvent plus de gain musculaire à 10 séries ou plus
 * qu'en dessous de 5 ; Baz-Valle et al. (2022) situent l'essentiel du bénéfice
 * entre 12 et 20, sans gain net au-delà pour la plupart des gens. D'où une zone
 * utile de 10 à 20 : en dessous on laisse du progrès, au-dessus on paie en fatigue.
 */
object VolumeLandmarks {
    /** Sous ce nombre, le volume est très bas. */
    const val LOW = 5
    /** Le bas de la zone utile. */
    const val MIN = 10
    /** Le haut de la zone utile : au-delà, la plupart ne récupèrent plus. */
    const val MAX = 20

    /**
     * Une série « difficile » : menée près de l'échec. Sans marge notée, on la
     * compte ; avec « 4 et plus » en réserve, elle ne pèse pas assez pour compter.
     */
    const val HARD_RIR_MAX = 3

    fun isHard(set: SetEntry): Boolean = set.rir == null || set.rir <= HARD_RIR_MAX

    fun zone(sets: Int): VolumeZone = when {
        sets < LOW -> VolumeZone.TRES_BAS
        sets < MIN -> VolumeZone.BAS
        sets <= MAX -> VolumeZone.UTILE
        else -> VolumeZone.HAUT
    }
}
