package com.fonte.data

import kotlinx.datetime.LocalDate

/**
 * Niveau de force, au sens des échelles d'adaptation de Rippetoe et Baker
 * (« Practical Programming ») : le débutant progresse de séance en séance,
 * l'intermédiaire de semaine en semaine, l'avancé de cycle en cycle.
 */
enum class StrengthLevel(val label: String, val detail: String) {
    DEBUTANT("Débutant", "progresse d'une séance à l'autre"),
    INTERMEDIAIRE("Intermédiaire", "progresse d'une semaine à l'autre"),
    AVANCE("Avancé", "progresse d'un cycle à l'autre")
}

enum class Verdict(val label: String) {
    REALISTE("Réaliste"),
    AMBITIEUX("Ambitieux"),
    IRREALISTE("Irréaliste")
}

data class LevelEstimate(val level: StrengthLevel, val basis: String)

/** Ce que vaut un objectif de force face au temps qu'on lui laisse. */
data class Outlook(
    val exerciseId: Long,
    val exerciseName: String,
    val level: LevelEstimate,
    val currentOneRm: Double?,
    val goalOneRm: Double,
    val gainKg: Double,
    /** Progression attendue à ce niveau, en kg de 1RM par semaine. */
    val weeklyRate: Double,
    val weeksNeeded: Int,
    val targetDate: LocalDate?,
    val weeksAvailable: Int?,
    /** Null sans date cible ou sans force connue. */
    val verdict: Verdict?,
    val suggestedDate: LocalDate
) {
    val label: String
        get() = when {
            currentOneRm == null -> "Force inconnue : fais une série chargée pour situer l'objectif"
            gainKg <= 0 -> "Déjà à portée d'après ta force de référence"
            verdict == null -> "+${fmtWeight(gainKg)} kg de 1RM · ${fmtWeight(weeklyRate)} kg/sem au départ " +
                "(${level.level.label.lowercase()}, ça ralentit à chaque palier) · ~$weeksNeeded sem"
            else -> "${verdict.label} · +${fmtWeight(gainKg)} kg de 1RM en $weeksAvailable sem, " +
                "il en faut ~$weeksNeeded (${fmtWeight(weeklyRate)} kg/sem au départ, ${level.level.label.lowercase()})"
        }
}

/** Une ligne du programme généré. */
data class PlanItem(
    val exercise: Prilepin.PlanExercise,
    val sets: Int,
    val reps: Int,
    /** Null = charge libre (assistance). */
    val percent: Double?,
    val restSeconds: Int,
    /** Dernière série au maximum de répétitions propres : c'est elle qui fait monter le 1RM estimé. */
    val amrap: Boolean,
    /** Strictement au poids du corps, sans lest : l'endurance de force d'un objectif en reps. */
    val bodyweightOnly: Boolean = false
) {
    val label: String
        get() = "${exercise.name} $sets × $reps" +
            (percent?.let { " à ${fmtWeight(it)} %" } ?: if (bodyweightOnly) " au poids du corps" else " libre") +
            (if (amrap) ", dernière au max" else "")
}

data class CoachDay(val name: String, val items: List<PlanItem>) {
    /** Durée estimée, calculée sur les mêmes règles que le programme enregistré. */
    val estimatedMinutes: Int
        get() = Duration.minutes(
            items.map {
                ProgramItem(
                    id = 0, dayId = 0, exerciseId = it.exercise.id, exerciseName = it.exercise.name, position = 0,
                    sets = it.sets, reps = it.reps, percentOneRm = it.percent, weight = null, restSeconds = it.restSeconds
                )
            }
        )
    val durationLabel: String get() = Duration.label(estimatedMinutes)
}

data class CoachPlan(
    val level: StrengthLevel,
    val days: List<CoachDay>,
    val notes: List<String>,
    val warning: String?
)

object Coach {

    /** Seuils de 1RM rapporté au poids de corps : intermédiaire à partir du premier, avancé du second. */
    data class Standard(val lower: Boolean, val intermediate: Double, val advanced: Double)

    /**
     * Standards de force usuels (ExRx, d'après Kilgore ; Strength Level), pour un
     * homme ; les seuils sont réduits de 30 % pour une femme. Hors de ces quatre
     * mouvements, le niveau se déduit du nombre de séances.
     */
    val STANDARDS: Map<String, Standard> = mapOf(
        "squat" to Standard(lower = true, intermediate = 1.0, advanced = 1.5),
        "développé couché" to Standard(lower = false, intermediate = 0.75, advanced = 1.25),
        "soulevé de terre" to Standard(lower = true, intermediate = 1.25, advanced = 1.75),
        "développé militaire" to Standard(lower = false, intermediate = 0.5, advanced = 0.75)
    )

    const val FEMALE_FACTOR = 0.7
    const val NOVICE_SESSIONS = 20
    const val INTERMEDIATE_SESSIONS = 60

    /** Niveau d'après les standards de force seuls, ou null si l'exercice n'en a pas. */
    fun levelFromStandards(exerciseName: String, oneRm: Double?, bodyWeight: Double?, sex: Sex?): StrengthLevel? {
        val standard = STANDARDS[exerciseName.trim().lowercase()] ?: return null
        if (oneRm == null || bodyWeight == null || bodyWeight <= 0) return null
        val factor = if (sex == Sex.FEMME) FEMALE_FACTOR else 1.0
        val ratio = oneRm / bodyWeight
        return when {
            ratio >= standard.advanced * factor -> StrengthLevel.AVANCE
            ratio >= standard.intermediate * factor -> StrengthLevel.INTERMEDIAIRE
            else -> StrengthLevel.DEBUTANT
        }
    }

    fun level(exerciseName: String, oneRm: Double?, bodyWeight: Double?, sex: Sex?, sessions: Int): LevelEstimate {
        val fromStandards = levelFromStandards(exerciseName, oneRm, bodyWeight, sex)
        if (fromStandards != null) {
            val ratio = oneRm!! / bodyWeight!!
            return LevelEstimate(fromStandards, "1RM à ${fmtWeight(Math.round(ratio * 100) / 100.0)} × le poids de corps")
        }
        val level = when {
            sessions < NOVICE_SESSIONS -> StrengthLevel.DEBUTANT
            sessions < INTERMEDIATE_SESSIONS -> StrengthLevel.INTERMEDIAIRE
            else -> StrengthLevel.AVANCE
        }
        return LevelEstimate(level, "$sessions ${if (sessions > 1) "séances" else "séance"} sur l'exercice")
    }

    /**
     * Gain de 1RM attendu par semaine, en kg. Débutant : la progression linéaire de
     * Rippetoe (+2,5 kg par séance sur les jambes, +1,25 en haut) ramenée à la semaine
     * avec les ratés ; intermédiaire : le petit disque par semaine ; avancé : quelques
     * kilos par cycle de 8 à 12 semaines (ACSM 2009 pour les ordres de grandeur).
     */
    fun weeklyGainKg(level: StrengthLevel, lower: Boolean): Double = when (level) {
        StrengthLevel.DEBUTANT -> if (lower) 2.5 else 1.25
        StrengthLevel.INTERMEDIAIRE -> if (lower) 1.25 else 0.5
        StrengthLevel.AVANCE -> if (lower) 0.6 else 0.25
    }

    /** Le 1RM que représente l'objectif : la charge visée, portée par Epley si des reps sont visées. */
    fun goalOneRm(targetReps: Int?, targetWeight: Double?): Double? =
        targetWeight?.takeIf { it > 0 }?.let { epley(it, targetReps ?: 1) }

    fun outlook(
        goal: ExerciseGoal,
        currentOneRm: Double?,
        level: LevelEstimate,
        lower: Boolean,
        today: LocalDate = today(),
        /** Poids de corps à ajouter au lest visé pour un exercice au poids du corps. */
        systemOffset: Double = 0.0,
        /** Avec le poids de corps, la progression ralentit à chaque palier de niveau franchi. */
        bodyWeight: Double? = null,
        sex: Sex? = null
    ): Outlook? {
        val target = goalOneRm(goal.targetReps, goal.targetWeight?.plus(systemOffset)) ?: return null
        val rate = weeklyGainKg(level.level, lower)
        val gain = currentOneRm?.let { Math.round((target - it) * 10) / 10.0 } ?: target
        val weeksNeeded = when {
            currentOneRm == null || gain <= 0 -> 0
            else -> weeksToReach(goal.exerciseName, currentOneRm, target, level.level, lower, bodyWeight, sex)
        }
        val available = goal.targetDate?.let { daysBetween(today, it).toInt() / 7 }?.coerceAtLeast(1)
        val verdict = when {
            currentOneRm == null || available == null -> null
            weeksNeeded <= available -> Verdict.REALISTE
            weeksNeeded <= available * 1.5 -> Verdict.AMBITIEUX
            else -> Verdict.IRREALISTE
        }
        return Outlook(
            exerciseId = goal.exerciseId,
            exerciseName = goal.exerciseName,
            level = level,
            currentOneRm = currentOneRm,
            goalOneRm = target,
            gainKg = gain,
            weeklyRate = rate,
            weeksNeeded = weeksNeeded,
            targetDate = goal.targetDate,
            weeksAvailable = available,
            verdict = verdict,
            suggestedDate = today.plusWeeks(weeksNeeded.toLong())
        )
    }

    /**
     * Compléments d'un mouvement de force, dans l'ordre de préférence : ce qui manque au
     * mouvement pour progresser (le squat au soulevé de terre, les triceps et épaules au
     * développé couché, le dos et les biceps aux tractions). Ce qui existe au catalogue
     * est retenu, deux au plus.
     */
    val COMPLEMENTS: Map<String, List<String>> = mapOf(
        "soulevé de terre" to listOf("Squat", "Soulevé de terre roumain", "Hip thrust", "Leg curl"),
        "squat" to listOf("Presse à cuisses", "Fentes", "Leg extension", "Soulevé de terre roumain"),
        "développé couché" to listOf("Développé couché avec pause", "Développé couché prise serrée (close-grip bench)", "Développé militaire", "Dips", "Développé haltères", "Extension triceps poulie"),
        "développé militaire" to listOf("Élévations latérales", "Développé haltères", "Barre au front"),
        "tractions" to listOf("Rowing barre", "Rowing haltère", "Tirage horizontal", "Curl haltères")
    )

    /** La variante qui remplace un mouvement son jour léger, quand il ne se récupère pas vite. */
    val LIGHT_DAY_VARIANT: Map<String, String> = mapOf("soulevé de terre" to "Soulevé de terre roumain")

    fun isDeadlift(name: String): Boolean = name.trim().lowercase() == "soulevé de terre"

    /** Un mouvement de tirage : tractions et tirages, dont le complément utile est un rowing. */
    fun isPull(name: String): Boolean = name.trim().lowercase().let { it.startsWith("traction") || it.startsWith("tirage") }

    /**
     * Les phases d'un programme périodisé, cycle après cycle : trois cycles de volume
     * pour construire du muscle, une décharge, trois cycles de force, une décharge
     * suivie d'un retest. Puis on recommence.
     */
    val PHASES: List<Phase> = listOf(
        Phase.VOLUME, Phase.VOLUME, Phase.VOLUME, Phase.DECHARGE,
        Phase.FORCE, Phase.FORCE, Phase.FORCE, Phase.DECHARGE
    )

    fun phaseFor(cycle: Int): Phase = PHASES[cycle.coerceAtLeast(0) % PHASES.size]

    /** Vrai si le cycle [cycle] suit une décharge : le moment de retester la force. */
    fun isRetestCycle(cycle: Int): Boolean = cycle > 0 && phaseFor(cycle - 1) == Phase.DECHARGE

    /** Compléments : 3 × 8 à charge libre, en gardant 1 à 3 reps de marge (RIR). */
    const val ASSIST_SETS = 3
    const val ASSIST_REPS = 8

    /**
     * La référence ne monte que si l'estimation dépasse l'ancienne d'au moins 2,5 % :
     * une bonne journée à +1 rep ne doit pas relever toutes les charges du programme.
     */
    const val REFERENCE_RAISE_THRESHOLD = 1.025

    val PROGRESSION_RULES: List<String> = listOf(
        "Dernière série « au max » : au maximum de répétitions propres en gardant 1 à 2 en réserve (RIR 1–2), jamais à l'échec. Si l'estimation de force qui en sort dépasse la référence d'au moins 2,5 %, la référence monte et les charges suivent ; une bonne journée à +1 rep ne change rien.",
        "Échec deux séances de suite sur un mouvement : sa référence baisse de 10 % (remise à zéro de Wendler et Rippetoe).",
        "Compléments (3 × 8 à charge libre, 2 × 8 pendant les cycles de volume) : 1 à 3 reps en réserve ; on monte la charge quand toutes les séries sont propres, pas besoin de chercher l'échec. Ils soutiennent les mouvements visés, ils ne sont pas des objectifs.",
        "Jour léger à 70 % au bas de la zone : sous 70 %, un intermédiaire ne gagne plus de force (Schoenfeld 2017). Une famille qui récupère bien peut passer en lourd / moyen / moyen.",
        "Blocs : 3 cycles de volume (mêmes charges, une série de plus sur les lignes en % tant que la fourchette Prilepin le permet), une décharge (charges × 0,7, un tiers de séries en moins), 3 cycles de force (prescription telle quelle), une décharge, puis retest du 1RM sur les mouvements visés.",
        "Soulevé de terre : jamais plus de 4 reps par série ni de série au max (trop coûteux : sa référence progresse par les retests), bas de la fourchette de Prilepin le jour lourd, 3 × 4 le jour moyen, roumain à charge libre le jour léger.",
        "La série au max s'éteint sous 70 % du 1RM : sur un jour léger elle ne dirait rien de la force.",
        "Exercices au poids du corps (tractions, dips) : la référence et les pourcentages sont calculés corps compris ; le lest ou l'assistance prescrits suivent donc tes pesées."
    )

    const val PRILEPIN_CAVEAT: String =
        "Le tableau de Prilepin vient de l'haltérophilie soviétique (arraché, épaulé-jeté) ; pour le " +
            "développé couché ou le soulevé de terre c'est une heuristique raisonnable, pas une donnée validée."

    /**
     * Semaines pour aller de [from] à [target] kg de 1RM. Quand les standards de force
     * s'appliquent, la vitesse est celle du niveau courant, réévaluée chaque semaine :
     * on avance en débutant, puis en intermédiaire, puis en avancé, et ça ralentit.
     * Sans standard, la vitesse du niveau estimé reste constante. Plafond : dix ans.
     */
    fun weeksToReach(
        exerciseName: String, from: Double, target: Double, level: StrengthLevel, lower: Boolean,
        bodyWeight: Double?, sex: Sex?
    ): Int {
        if (target <= from) return 0
        if (levelFromStandards(exerciseName, from, bodyWeight, sex) == null) {
            return Math.ceil((target - from) / weeklyGainKg(level, lower)).toInt()
        }
        var current = from
        var weeks = 0
        while (current < target && weeks < MAX_WEEKS) {
            val now = levelFromStandards(exerciseName, current, bodyWeight, sex) ?: level
            current += weeklyGainKg(now, lower)
            weeks++
        }
        return weeks
    }

    private const val MAX_WEEKS = 520

    /** Le niveau qui gouverne le programme : le plus bas des mouvements visés, par prudence. */
    fun overallLevel(levels: List<StrengthLevel>): StrengthLevel =
        levels.minByOrNull { it.ordinal } ?: StrengthLevel.DEBUTANT

    /**
     * Programme pour atteindre les objectifs.
     *
     * Débutant : deux jours en alternance, 3 × 5 à 75 % avec la dernière série au
     * maximum — c'est elle qui fait monter le 1RM estimé, donc les charges, séance
     * après séance (progression linéaire). Intermédiaire et avancé : la vague
     * lourd / léger / moyen de Prilepin en alternant les groupes, dernière série au
     * maximum le jour lourd. L'assistance travaille le même muscle à charge libre.
     */
    fun plan(
        level: StrengthLevel,
        mains: List<Prilepin.PlanExercise>,
        substituteFor: (Prilepin.PlanExercise) -> Prilepin.PlanExercise? = { null },
        /** L'ordre des jours voulu par l'usager (« pull, push, legs, push ») ; vide = par défaut. */
        layout: List<Prilepin.Split> = emptyList(),
        /** Durée visée par séance, en minutes ; null = la dose minimale. */
        targetMinutes: Int? = null,
        /** La vague de chaque famille ; absente = classique (lourd / léger / moyen). */
        waves: Map<Prilepin.Split, Prilepin.Wave> = emptyMap(),
        /** D'autres exercices de la même famille, pour remplir une séance longue. */
        fallbackFor: (Prilepin.PlanExercise) -> List<Prilepin.PlanExercise> = { emptyList() },
        assistanceFor: (Prilepin.PlanExercise) -> List<Prilepin.PlanExercise>
    ): CoachPlan {
        if (mains.isEmpty()) return CoachPlan(level, emptyList(), emptyList(), "Aucun objectif de force en cours.")

        // Les mouvements par famille, puis les jours dans l'ordre demandé. Une famille
        // sans mouvement n'a pas de jour ; chaque passage d'une famille prend la vague
        // suivante (lourd, puis léger, puis moyen). Une famille qui ne passe qu'une ou
        // deux fois ne fait que les premières vagues.
        val bySplit = mains.groupBy { Prilepin.splitOf(it) }
        val requested = (layout.ifEmpty { Prilepin.DEFAULT_LAYOUT }).filter { it in bySplit.keys }
        val order = if (requested.isEmpty()) Prilepin.DEFAULT_LAYOUT.filter { it in bySplit.keys } else requested
        val passes = mutableMapOf<Prilepin.Split, Int>()
        val schedule = order.mapNotNull { split ->
            val pass = passes.getOrElse(split) { 0 }
            if (level != StrengthLevel.DEBUTANT && pass >= Prilepin.FORCE_TEMPLATE.size) return@mapNotNull null
            if (level == StrengthLevel.DEBUTANT && pass >= 1) return@mapNotNull null
            passes[split] = pass + 1
            split to pass
        }
        val consecutive = schedule.zipWithNext().any { (a, b) -> a.first == b.first }
        val missing = bySplit.keys.filter { it !in order }
        val warning = when {
            consecutive -> "Deux jours de suite sur la même famille : laisse un jour de repos entre eux."
            missing.isNotEmpty() -> "Aucun jour pour ${missing.joinToString(" et ") { it.short }} : ces mouvements ne seront pas programmés."
            layout.isNotEmpty() && layout.size > schedule.size -> "Une famille revient plus de trois fois : les passages en trop sont ignorés."
            else -> null
        }

        val mainIds = mains.map { it.id }.toSet()
        // Compléments : 3 × 8 à charge libre, à 1–3 reps de la limite, jamais un mouvement
        // qui est déjà un objectif — il a sa propre dose, et le doubler en 3 × 10 le fatigue
        // sans le faire progresser.
        /**
         * Compléments d'un jour : un seul par mouvement visé. Ni un objectif, ni un
         * exercice déjà dans le jour : le roumain qui remplace le soulevé de terre ne
         * revient pas en complément dessous. Le jour léger prend le premier complément
         * de chaque mouvement, le jour moyen le second : deux fois les mêmes, c'est de
         * la fatigue sans force. Pour un mouvement de tirage, le complément est toujours
         * un tirage horizontal quand il en existe un : c'est ce qui manque aux tractions,
         * un tirage vertical en plus n'apporte rien.
         */
        fun assistance(members: List<Prilepin.PlanExercise>, rest: Int, already: List<PlanItem>, slot: Int): List<PlanItem> {
            val taken = (mainIds + already.map { it.exercise.id }).toMutableSet()
            val picked = mutableListOf<Prilepin.PlanExercise>()
            members.forEach { main ->
                val candidates = assistanceFor(main).filter { it.id !in taken }
                val rows = candidates.filter { it.name.startsWith("Rowing", ignoreCase = true) }
                val chosen = if (isPull(main.name) && rows.isNotEmpty()) rows.getOrNull(slot) ?: rows.first()
                else candidates.getOrNull(slot) ?: candidates.firstOrNull()
                if (chosen != null && taken.add(chosen.id)) picked += chosen
            }
            return picked.map { PlanItem(it, sets = ASSIST_SETS, reps = ASSIST_REPS, percent = null, restSeconds = rest, amrap = false) }
        }

        // Le soulevé de terre se dose au bas de la fourchette le jour lourd, en 3 × 4 le
        // jour moyen, et cède sa place à une variante en charge libre le jour léger :
        // sa référence ne dit rien du roumain, et douze séries lourdes par semaine, c'est trop.
        fun mainItems(exercise: Prilepin.PlanExercise, wave: Prilepin.TemplateDay, amrap: Boolean): List<PlanItem> {
            val deadlift = isDeadlift(exercise.name)
            if (deadlift && wave.name == "Léger") {
                val variant = substituteFor(exercise)
                if (variant != null && variant.id !in mainIds) {
                    return listOf(PlanItem(variant, sets = 3, reps = 8, percent = null, restSeconds = wave.restSeconds, amrap = false))
                }
            }
            val prescription = when {
                deadlift && wave.name == "Lourd" -> Prilepin.lowSuggestion(wave.percent) ?: wave.prescription
                deadlift && wave.name == "Moyen" -> Prescription(3, 4)
                else -> wave.prescription
            }
            // Pas de série au max sur le soulevé de terre : trop coûteux ; sa référence
            // progresse par les retests, et une limite RIR stricte s'applique.
            return listOf(PlanItem(exercise, prescription.sets, prescription.reps, wave.percent, wave.restSeconds, amrap = amrap && !deadlift))
        }

        // Un objectif en répétitions (« 20 tractions ») se travaille aussi sans lest :
        // des séries au poids du corps, la dernière au maximum.
        fun enduranceLines(members: List<Prilepin.PlanExercise>): List<PlanItem> =
            members.filter { it.repsGoal != null }.map {
                PlanItem(it, sets = 3, reps = maxOf(3, it.repsGoal!! / 2), percent = null, restSeconds = 120, amrap = true, bodyweightOnly = true)
            }

        /**
         * Remplit un jour jusqu'à la durée visée : d'autres compléments des mêmes
         * mouvements en 3 × 8, puis les mouvements de la famille eux-mêmes en 3 × 8 à
         * charge libre (variantes), tant qu'il reste des minutes. Jamais un jour lourd
         * à plus de compléments qu'il n'en faut : la fatigue va aux mouvements visés.
         */
        fun fill(day: CoachDay, members: List<Prilepin.PlanExercise>, rest: Int, light: Boolean = false): CoachDay {
            // Un jour léger doit rester court : on ne le remplit qu'à la moitié de la cible.
            val target = targetMinutes?.let { if (light) it / 2 else it } ?: return day
            var items = day.items
            val pool = (members.flatMap { assistanceFor(it) } + members.flatMap { fallbackFor(it) })
                .distinctBy { it.id }
                .filter { c -> c.id !in mainIds && items.none { it.exercise.id == c.id } }
            for (candidate in pool) {
                val extra = PlanItem(candidate, ASSIST_SETS, ASSIST_REPS, null, rest, amrap = false)
                val next = CoachDay(day.name, items + extra)
                // On s'arrête quand ajouter dépasserait la cible de plus qu'on n'y manque.
                if (next.estimatedMinutes - target > target - CoachDay(day.name, items).estimatedMinutes) break
                items = next.items
                if (CoachDay(day.name, items).estimatedMinutes >= target) break
            }
            return CoachDay(day.name, items)
        }

        val days = schedule.map { (split, pass) ->
            val members = bySplit.getValue(split)
            if (level == StrengthLevel.DEBUTANT) {
                val mains = members.map { PlanItem(it, 3, 5, 75.0, 150, amrap = !isDeadlift(it.name)) } + enduranceLines(members)
                CoachDay("${split.label} · 3 × 5", mains + assistance(members, 90, mains, slot = 0))
            } else {
                val wave = Prilepin.waveDays(waves[split] ?: Prilepin.Wave.CLASSIQUE)[pass]
                val heavy = wave.name == "Lourd"
                val mains = members.flatMap { mainItems(it, wave, amrap = heavy) } +
                    (if (heavy) emptyList() else enduranceLines(members))
                val slot = if (wave.name == "Léger") 0 else 1
                // Un jour lourd à un seul mouvement (soulevé de terre seul en legs) ferait
                // dix reps et retour au vestiaire : il reçoit son complément principal en 3 × 6.
                val extras = when {
                    !heavy -> assistance(members, 90, mains, slot)
                    members.size == 1 -> assistance(members, 120, mains, 0).map { it.copy(sets = 3, reps = 6) }
                    else -> emptyList()
                }
                fill(CoachDay("${split.label} · ${wave.name.lowercase()}", mains + extras), members, 90, light = wave.name == "Léger")
            }
        }
        val shortDays = targetMinutes?.let { t -> days.filter { !it.name.endsWith("léger") && it.estimatedMinutes < t - 10 } }.orEmpty()

        val durationWarning = if (shortDays.isNotEmpty())
            "Pas assez de compléments au catalogue pour remplir ${shortDays.joinToString(", ") { it.name }} jusqu'à $targetMinutes min : ajoute des exercices, ou accepte des séances plus courtes."
        else null

        val notes = buildList {
            add(
                "La dernière série marquée « au max » se fait au maximum de répétitions propres en " +
                    "gardant 1 à 2 en réserve : si l'estimation qui en sort dépasse ta référence d'au " +
                    "moins 2,5 %, la référence monte et les charges suivent."
            )
            when (level) {
                StrengthLevel.DEBUTANT -> add("Débutant : la même dose à chaque séance, la charge monte d'elle-même. Quand deux séances de suite n'y arrivent plus, passe au programme intermédiaire.")
                StrengthLevel.INTERMEDIAIRE -> add("Intermédiaire : lourd, léger, moyen. Toutes les 4 semaines, une semaine à 60 % pour récupérer (décharge).")
                StrengthLevel.AVANCE -> add("Avancé : les gains se comptent par cycle de 8 à 12 semaines. Décharge toutes les 3 à 4 semaines, et teste ton 1RM en fin de cycle.")
            }
            add("Si un mouvement rate deux séances de suite, baisse sa référence de 10 % (règle de remise à zéro de Wendler et Rippetoe).")
        }
        return CoachPlan(level, days, notes, warning ?: durationWarning)
    }

    val SOURCES: List<String> = listOf(
        "Rippetoe M, Baker A. « Practical Programming for Strength Training » : niveaux débutant / intermédiaire / avancé et progression linéaire.",
        "ACSM position stand « Progression models in resistance training for healthy adults », Med Sci Sports Exerc, 2009.",
        "Kilgore L. standards de force (ExRx « Weightlifting Strength Standards ») : 1RM rapporté au poids de corps.",
        "Wendler J. « 5/3/1 » : dernière série au maximum et remise à zéro à −10 % après échec.",
        "Prilepin A.S., tableau des doses par intensité (voir l'écran Programmes)."
    )
}
