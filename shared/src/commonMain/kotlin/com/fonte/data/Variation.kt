package com.fonte.data

/**
 * La variation des compléments : d'un bloc de cycles à l'autre, un complément cède
 * sa place à un autre exercice du même muscle, puis revient. Fonseca et al. (2014) :
 * varier les exercices fait plus progresser que varier seulement les charges. Les
 * mouvements visés, eux, ne bougent jamais : la spécificité passe avant.
 *
 * Deux cycles par variante : assez pour progresser sur un exercice avant d'en changer.
 */
object Variation {
    const val CYCLES_PER_VARIANT = 2

    /** Remplaçants au plus par complément : l'original et deux variantes, six cycles pour un tour. */
    const val MAX_OPTIONS = 2

    /**
     * Les familles de mouvements : une variante remplace un complément par un geste de la
     * même famille, jamais par un autre geste du même muscle (un shrug ne remplace pas un
     * rowing). L'ordre de chaque famille est celui des variantes proposées.
     */
    val FAMILIES: List<List<String>> = listOf(
        listOf(Catalogue.BARBELL_ROW, Catalogue.DUMBBELL_ROW, Catalogue.SEATED_ROW),
        listOf(Catalogue.LAT_PULLDOWN, Catalogue.PULL_UPS),
        listOf(Catalogue.INCLINE_BENCH_PRESS, Catalogue.DUMBBELL_BENCH_PRESS, Catalogue.DIPS, Catalogue.PUSH_UPS),
        listOf(Catalogue.TRICEPS_PUSHDOWN, Catalogue.SKULL_CRUSHER, Catalogue.CLOSE_GRIP_BENCH_PRESS),
        listOf(Catalogue.BARBELL_CURL, Catalogue.DUMBBELL_CURL, Catalogue.HAMMER_CURL, Catalogue.CABLE_CURL),
        listOf(Catalogue.LEG_PRESS, Catalogue.LUNGES, Catalogue.LEG_EXTENSION),
        listOf(Catalogue.ROMANIAN_DEADLIFT, Catalogue.HIP_THRUST, Catalogue.LEG_CURL),
        listOf(Catalogue.REAR_DELT_FLY, Catalogue.FACE_PULL),
        listOf(Catalogue.CRUNCH, Catalogue.LEG_RAISE)
    )

    /** Les autres gestes de la famille de [key], dans l'ordre de la famille ; vide hors famille. */
    fun siblings(key: String?): List<String> {
        val family = FAMILIES.firstOrNull { key in it } ?: return emptyList()
        val start = family.indexOf(key)
        return (1 until family.size).map { family[(start + it) % family.size] }
    }

    /** L'exercice à faire au cycle [cycle] parmi l'original (0) et [options] remplaçants. */
    fun variantIndex(cycle: Int, options: Int): Int =
        if (options <= 0) 0 else (cycle.coerceAtLeast(0) / CYCLES_PER_VARIANT) % (options + 1)

    /**
     * Une ligne qui peut tourner : un complément à charge libre, ni remède, ni série au
     * max, ni tenue chronométrée, ni objectif de l'usager.
     */
    fun rotatable(item: ProgramItem, goalIds: Set<Long>): Boolean =
        item.loadKind == LoadKind.LIBRE && !item.isRemedy && !item.amrap && !item.timed && item.exerciseId !in goalIds

    /**
     * Le jour avec ses compléments tournés pour le cycle [cycle]. [alternativesFor] donne
     * les remplaçants possibles d'une ligne, dans un ordre stable ; [strengthOf] la force
     * de référence d'un exercice, pour que la charge suggérée suive le remplaçant.
     */
    fun rotate(
        day: ProgramDay,
        cycle: Int,
        goalIds: Set<Long>,
        alternativesFor: (ProgramItem, Set<Long>) -> List<Exercise>,
        strengthOf: (Long) -> StrengthRef?
    ): ProgramDay {
        val taken = day.items.map { it.exerciseId }.toMutableSet()
        val items = day.items.map { item ->
            if (!rotatable(item, goalIds)) return@map item
            val options = alternativesFor(item, taken)
            val k = variantIndex(cycle, options.size)
            if (k == 0) return@map item
            val swap = options[k - 1]
            taken += swap.id
            item.copy(
                exerciseId = swap.id,
                exerciseName = swap.name,
                exerciseKey = swap.key,
                strength = strengthOf(swap.id),
                rotatedFrom = item.exerciseName
            )
        }
        return day.copy(items = items)
    }

    /**
     * Les variantes de chaque grand mouvement : le même geste, chargé lourd. Le couché
     * suivi d'un couché avec pause puis d'un couché prise serrée, c'est trois fois la
     * même fatigue : la seconde variante n'a sa place que si rien d'autre ne manque.
     */
    val LIFT_VARIANTS: Map<String, List<String>> = mapOf(
        Catalogue.BENCH_PRESS to listOf(
            Catalogue.PAUSED_BENCH_PRESS, Catalogue.CLOSE_GRIP_BENCH_PRESS,
            Catalogue.INCLINE_BENCH_PRESS, Catalogue.DUMBBELL_BENCH_PRESS
        ),
        Catalogue.SQUAT to listOf(Catalogue.PAUSED_SQUAT),
        Catalogue.DEADLIFT to listOf(Catalogue.ROMANIAN_DEADLIFT, Catalogue.PAUSED_DEADLIFT, Catalogue.RACK_PULL),
        Catalogue.PULL_UPS to listOf(Catalogue.PAUSED_PULL_UP, Catalogue.NEGATIVE_PULL_UP)
    )

    /** Le grand mouvement dont [key] est une variante, ou null. */
    fun liftOf(key: String?): String? = LIFT_VARIANTS.entries.firstOrNull { key in it.value }?.key

    /** Les muscles qu'un jour de chaque famille doit travailler. */
    val WANTED: Map<Prilepin.Split, Set<Muscle>> = mapOf(
        Prilepin.Split.PUSH to setOf(Muscle.PECTORAUX, Muscle.EPAULES, Muscle.TRICEPS),
        Prilepin.Split.PULL to setOf(Muscle.DOS, Muscle.BICEPS),
        Prilepin.Split.LEGS to setOf(Muscle.QUADRICEPS, Muscle.ISCHIOS)
    )

    /**
     * Les muscles visés d'abord. Un jour de programme travaille les muscles de sa
     * famille (push : pectoraux, épaules, triceps ; pull : dos, biceps ; legs :
     * quadriceps, ischios). Quand l'un manque, une ligne cède sa place à un complément
     * pour lui ([pick]) : d'abord une seconde variante du même grand mouvement (le
     * couché avec pause puis le couché prise serrée), puis le dernier doublon (deux
     * compléments du même muscle). Quand tout est couvert, la seconde variante reste :
     * le temps de la séance la prévoyait.
     *
     * Enfin, une variante d'un grand mouvement du jour dont le muscle est déjà travaillé
     * par une autre ligne (le couché avec pause après le couché) devient un bonus : en
     * fin de séance, à faire s'il reste du temps.
     *
     * Ne cèdent jamais leur place : les lignes en %, les remèdes, les objectifs. [splitOf]
     * donne la famille d'une ligne : le jour prend celle de ses lignes en %, et n'est pas
     * touché s'il en mêle plusieurs.
     */
    fun balance(
        day: ProgramDay,
        goalIds: Set<Long>,
        muscleOf: (Long) -> Muscle?,
        splitOf: (ProgramItem) -> Prilepin.Split,
        pick: (Muscle, taken: Set<Long>) -> Exercise?,
        strengthOf: (Long) -> StrengthRef?
    ): ProgramDay {
        val split = day.items.filter { it.loadKind == LoadKind.POURCENT }.map(splitOf).toSet().singleOrNull() ?: return day
        val wanted = WANTED[split].orEmpty()
        val items = day.items.toMutableList()

        // Les lignes qui peuvent céder leur place, dans l'ordre où elles le font.
        val seenLifts = items.filter { !yields(it, goalIds) }.mapNotNull { liftOf(it.exerciseKey) }.toMutableSet()
        val extraVariants = items.indices.filter { i ->
            val lift = liftOf(items[i].exerciseKey)
            yields(items[i], goalIds) && lift != null && !seenLifts.add(lift)
        }
        // Un doublon : une autre ligne du jour travaille déjà ce muscle ; les derniers partent d'abord.
        val duplicates = items.indices.filter { i ->
            val muscle = muscleOf(items[i].exerciseId)
            yields(items[i], goalIds) && muscle != null && i !in extraVariants &&
                items.indices.any { it != i && muscleOf(items[it].exerciseId) == muscle }
        }.reversed()
        val yielding = ArrayDeque(extraVariants + duplicates)

        for (muscle in wanted) {
            if (items.any { muscleOf(it.exerciseId) == muscle }) continue
            val index = yielding.removeFirstOrNull() ?: break
            val exercise = pick(muscle, items.map { it.exerciseId }.toSet()) ?: continue
            val replaced = items[index]
            items[index] = replaced.copy(
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                exerciseKey = exercise.key,
                strength = strengthOf(exercise.id),
                rotatedFrom = null,
                fillsFor = replaced.exerciseName,
                fillsMuscle = muscle
            )
        }

        val dayLifts = items.filter { it.loadKind == LoadKind.POURCENT }.mapNotNull { it.exerciseKey }.toSet()
        val variants = items.indices.filter { i ->
            yields(items[i], goalIds) && liftOf(items[i].exerciseKey) in dayLifts && muscleOf(items[i].exerciseId) != null
        }.toSet()
        val bonus = variants.filter { v ->
            items.indices.any { it !in variants && muscleOf(items[it].exerciseId) == muscleOf(items[v].exerciseId) }
        }.toSet()
        if (bonus.isEmpty()) return day.copy(items = items)
        val main = items.filterIndexed { i, _ -> i !in bonus }
        val extra = items.filterIndexed { i, _ -> i in bonus }.map { it.copy(bonus = true) }
        return day.copy(items = main + extra)
    }

    /** Une ligne qui peut laisser sa place : un complément à charge libre, ni remède, ni objectif. */
    private fun yields(item: ProgramItem, goalIds: Set<Long>): Boolean =
        item.loadKind == LoadKind.LIBRE && !item.isRemedy && item.exerciseId !in goalIds
}
