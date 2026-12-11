package com.fonte.data

/**
 * Les disques à mettre de chaque côté de la barre pour une charge donnée. Une barre
 * olympique de 20 kg et les disques d'une salle courante ; on prend les plus lourds
 * d'abord, ce qui donne aussi le moins de disques à manipuler.
 */
object Plates {
    const val BAR = 20.0
    val SIZES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /**
     * Les disques d'un côté pour [total] kg barre comprise, du plus lourd au plus léger ;
     * vide pour la barre seule, null en dessous de la barre. Ce qui ne tombe pas juste
     * (moins de 1,25 kg par côté) est laissé de côté : la charge se lit alors arrondie.
     */
    fun perSide(total: Double, bar: Double = BAR): List<Double>? {
        if (total < bar) return null
        var side = (total - bar) / 2
        val out = mutableListOf<Double>()
        for (plate in SIZES) {
            while (side >= plate - 1e-9) {
                out += plate
                side -= plate
            }
        }
        return out
    }

    /** « 20 + 5 + 1,25 », ou « barre seule ». */
    fun label(plates: List<Double>): String = plates.joinToString(" + ") { fmtWeight(it) }
}
