package com.fonte.data

/**
 * Les supersets : deux compléments enchaînés, une série de l'un puis une série de
 * l'autre, une seule récup par tour. À volume égal, la séance raccourcit nettement
 * sans perte de charge, tant que les deux muscles ne se gênent pas : des antagonistes
 * (pectoraux et dos, biceps et triceps, quadriceps et ischios) ou des muscles qui ne
 * travaillent pas ensemble (Robbins 2010 ; Weakley 2017).
 *
 * Seuls les compléments à charge libre s'y prêtent : ni mouvement visé, ni remède, ni
 * série au max, ni tenue chronométrée ; une variante lourde, seulement avec son antagoniste.
 */
object Supersets {
    /** Le passage d'une ligne à l'autre dans un superset : le temps de changer de poste. */
    const val SWITCH_SECONDS = 15

    private val ANTAGONISTS = setOf(
        setOf(Muscle.PECTORAUX, Muscle.DOS),
        setOf(Muscle.BICEPS, Muscle.TRICEPS),
        setOf(Muscle.QUADRICEPS, Muscle.ISCHIOS)
    )
    private val UPPER = setOf(Muscle.PECTORAUX, Muscle.DOS, Muscle.EPAULES, Muscle.BICEPS, Muscle.TRICEPS)
    private val LOWER = setOf(Muscle.QUADRICEPS, Muscle.ISCHIOS, Muscle.FESSIERS, Muscle.MOLLETS)

    fun antagonists(a: Muscle, b: Muscle): Boolean = setOf(a, b) in ANTAGONISTS

    /**
     * Deux muscles qui peuvent s'enchaîner sans que l'un fatigue l'autre : des
     * antagonistes, le haut et le bas du corps, les abdos ou les mollets avec un autre
     * muscle, les épaules avec les bras (élévations et triceps, pas les pectoraux, que
     * les épaules aident à pousser).
     */
    fun compatible(a: Muscle, b: Muscle): Boolean = when {
        a == b || a == Muscle.AUTRE || b == Muscle.AUTRE -> false
        antagonists(a, b) -> true
        a == Muscle.ABDOS || b == Muscle.ABDOS || a == Muscle.MOLLETS || b == Muscle.MOLLETS -> true
        (a in UPPER && b in LOWER) || (a in LOWER && b in UPPER) -> true
        setOf(a, b).let { Muscle.EPAULES in it && (Muscle.BICEPS in it || Muscle.TRICEPS in it) } -> true
        else -> false
    }

    /** Une ligne qui peut entrer dans un superset : un complément, jamais un grand mouvement. */
    fun eligible(item: ProgramItem, goalIds: Set<Long>): Boolean =
        item.loadKind == LoadKind.LIBRE && !item.isRemedy && !item.amrap && !item.timed && !item.bonus &&
            item.exerciseId !in goalIds && item.exerciseKey !in Variation.LIFT_VARIANTS.keys

    /**
     * Une variante lourde d'un grand mouvement (roumain, couché avec pause…) : elle
     * n'entre en superset qu'avec son antagoniste, qui ne lui prend rien.
     */
    fun heavy(item: ProgramItem): Boolean = Variation.liftOf(item.exerciseKey) != null

    /**
     * Le jour avec ses supersets : les antagonistes d'abord (variantes lourdes
     * comprises, le roumain avec le leg extension), puis les autres paires compatibles
     * entre compléments légers, dans l'ordre du jour. La seconde ligne d'une paire
     * vient juste après la première ; les deux portent la même lettre.
     */
    fun pair(day: ProgramDay, goalIds: Set<Long>, muscleOf: (Long) -> Muscle?): ProgramDay {
        val candidates = day.items.filter { eligible(it, goalIds) && muscleOf(it.exerciseId) != null }
        val partner = mutableMapOf<Long, Long>()
        fun muscle(item: ProgramItem) = muscleOf(item.exerciseId)!!
        fun match(pool: List<ProgramItem>, accept: (ProgramItem, ProgramItem) -> Boolean) {
            for (a in pool) {
                if (a.id in partner) continue
                val b = pool.firstOrNull { it.id != a.id && it.id !in partner && accept(a, it) } ?: continue
                partner[a.id] = b.id
                partner[b.id] = a.id
            }
        }
        match(candidates) { a, b -> antagonists(muscle(a), muscle(b)) }
        match(candidates.filter { !heavy(it) }) { a, b ->
            compatible(muscle(a), muscle(b)) && !pressWithHelpers(a, muscle(b)) && !pressWithHelpers(b, muscle(a))
        }
        if (partner.isEmpty()) return day

        val byId = day.items.associateBy { it.id }
        val ordered = mutableListOf<ProgramItem>()
        var letter = 'A'
        for (item in day.items) {
            if (ordered.any { it.id == item.id }) continue
            val other = partner[item.id]?.let { byId[it] }
            if (other == null) {
                ordered += item
            } else {
                ordered += item.copy(superset = letter)
                ordered += other.copy(superset = letter)
                letter++
            }
        }
        return day.copy(items = ordered)
    }

    /** Les développés : ils font travailler ensemble pectoraux, épaules et triceps. */
    private val PRESSES = setOf(Catalogue.OVERHEAD_PRESS, Catalogue.DIPS, Catalogue.PUSH_UPS, Catalogue.PAUSED_PUSH_UP)
    private val PRESS_HELPERS = setOf(Muscle.PECTORAUX, Muscle.EPAULES, Muscle.TRICEPS)

    /**
     * Un développé avec un exercice des muscles qui l'aident : le développé militaire
     * et le triceps poulie se fatiguent l'un l'autre, les élévations latérales et le
     * triceps poulie non.
     */
    private fun pressWithHelpers(item: ProgramItem, other: Muscle): Boolean =
        item.exerciseKey in PRESSES && other in PRESS_HELPERS

    /** L'autre ligne du superset de [item], ou null. */
    fun partnerOf(item: ProgramItem, day: ProgramDay): ProgramItem? =
        item.superset?.let { s -> day.items.firstOrNull { it.superset == s && it.id != item.id } }

    /**
     * La récup après une série de [item], [sets] comprenant cette série : le simple
     * passage à l'autre ligne quand elle est en retard dans le superset, la récup
     * prévue sinon ([normal]).
     */
    fun restAfter(item: ProgramItem, day: ProgramDay, sets: List<SetEntry>, normal: Int): Int {
        val other = partnerOf(item, day) ?: return normal
        val otherDone = other.doneIn(sets)
        return if (otherDone < other.effectiveSets && otherDone < item.doneIn(sets)) SWITCH_SECONDS else normal
    }
}
