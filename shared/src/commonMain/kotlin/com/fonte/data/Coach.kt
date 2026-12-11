package com.fonte.data

import com.fonte.i18n.S

import kotlinx.datetime.LocalDate

/**
 * Niveau de force, au sens des échelles d'adaptation de Rippetoe et Baker
 * (« Practical Programming ») : le débutant progresse de séance en séance,
 * l'intermédiaire de semaine en semaine, l'avancé de cycle en cycle.
 */
enum class StrengthLevel(val label: String, val detail: String) {
    DEBUTANT(S.t("debutant"), S.t("progresse_d_une_seance_a_l")),
    INTERMEDIAIRE(S.t("intermediaire"), S.t("progresse_d_une_semaine_a_l")),
    AVANCE(S.t("avance"), S.t("progresse_d_un_cycle_a_l"))
}

enum class Verdict(val label: String) {
    REALISTE(S.t("realiste")),
    AMBITIEUX(S.t("ambitieux")),
    IRREALISTE(S.t("irrealiste"))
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
            currentOneRm == null -> S.t("force_inconnue_fais_une_serie_chargee")
            gainKg <= 0 -> S.t("deja_a_portee_d_apres_ta")
            verdict == null -> S.f("kg_de_1rm_kg_sem_au", fmtWeight(gainKg), fmtWeight(weeklyRate)) +
                S.f("ca_ralentit_a_chaque_palier_sem", level.level.label.lowercase(), weeksNeeded)
            else -> S.f("kg_de_1rm_en_sem", verdict.label, fmtWeight(gainKg), weeksAvailable) +
                S.f("il_en_faut_kg_sem_au", weeksNeeded, fmtWeight(weeklyRate), level.level.label.lowercase())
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
            (percent?.let { " à ${fmtWeight(it)} %" } ?: if (bodyweightOnly) S.t("au_poids_du_corps") else S.t("libre_2")) +
            (if (amrap) S.t("derniere_au_max") else "")
}

data class CoachDay(val name: String, val items: List<PlanItem>, val light: Boolean = false) {
    /** Durée estimée, calculée sur les mêmes règles que le programme enregistré. */
    val estimatedMinutes: Int
        get() = Duration.minutes(
            items.map {
                ProgramItem(
                    id = 0, dayId = 0, exerciseId = it.exercise.id, exerciseName = it.exercise.name, exerciseKey = it.exercise.key, position = 0,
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
        Catalogue.SQUAT to Standard(lower = true, intermediate = 1.0, advanced = 1.5),
        Catalogue.BENCH_PRESS to Standard(lower = false, intermediate = 0.75, advanced = 1.25),
        Catalogue.DEADLIFT to Standard(lower = true, intermediate = 1.25, advanced = 1.75),
        Catalogue.OVERHEAD_PRESS to Standard(lower = false, intermediate = 0.5, advanced = 0.75)
    )

    const val FEMALE_FACTOR = 0.7
    const val NOVICE_SESSIONS = 20
    const val INTERMEDIATE_SESSIONS = 60

    /** Niveau d'après les standards de force seuls, ou null si l'exercice n'en a pas. */
    fun levelFromStandards(key: String?, oneRm: Double?, bodyWeight: Double?, sex: Sex?): StrengthLevel? {
        val standard = key?.let { STANDARDS[it] } ?: return null
        if (oneRm == null || bodyWeight == null || bodyWeight <= 0) return null
        val factor = if (sex == Sex.FEMME) FEMALE_FACTOR else 1.0
        val ratio = oneRm / bodyWeight
        return when {
            ratio >= standard.advanced * factor -> StrengthLevel.AVANCE
            ratio >= standard.intermediate * factor -> StrengthLevel.INTERMEDIAIRE
            else -> StrengthLevel.DEBUTANT
        }
    }

    fun level(key: String?, oneRm: Double?, bodyWeight: Double?, sex: Sex?, sessions: Int): LevelEstimate {
        val fromStandards = levelFromStandards(key, oneRm, bodyWeight, sex)
        if (fromStandards != null) {
            val ratio = oneRm!! / bodyWeight!!
            return LevelEstimate(fromStandards, S.f("1rm_a_le_poids_de_corps", fmtWeight(Math.round(ratio * 100) / 100.0)))
        }
        val level = when {
            sessions < NOVICE_SESSIONS -> StrengthLevel.DEBUTANT
            sessions < INTERMEDIATE_SESSIONS -> StrengthLevel.INTERMEDIAIRE
            else -> StrengthLevel.AVANCE
        }
        return LevelEstimate(level, S.f("sur_l_exercice", sessions, S.p("seances", sessions)))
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
        sex: Sex? = null,
        /** Clé du catalogue du mouvement : les standards de force ne valent que pour ceux-là. */
        key: String? = null
    ): Outlook? {
        val target = goalOneRm(goal.targetReps, goal.targetWeight?.plus(systemOffset)) ?: return null
        val rate = weeklyGainKg(level.level, lower)
        val gain = currentOneRm?.let { Math.round((target - it) * 10) / 10.0 } ?: target
        val weeksNeeded = when {
            currentOneRm == null || gain <= 0 -> 0
            else -> weeksToReach(key, currentOneRm, target, level.level, lower, bodyWeight, sex)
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
        Catalogue.DEADLIFT to listOf(Catalogue.SQUAT, Catalogue.ROMANIAN_DEADLIFT, Catalogue.HIP_THRUST, Catalogue.LEG_CURL),
        Catalogue.SQUAT to listOf(Catalogue.LEG_PRESS, Catalogue.LUNGES, Catalogue.LEG_EXTENSION, Catalogue.ROMANIAN_DEADLIFT),
        Catalogue.BENCH_PRESS to listOf(Catalogue.PAUSED_BENCH_PRESS, Catalogue.CLOSE_GRIP_BENCH_PRESS, Catalogue.OVERHEAD_PRESS, Catalogue.DIPS, Catalogue.DUMBBELL_BENCH_PRESS, Catalogue.TRICEPS_PUSHDOWN),
        Catalogue.OVERHEAD_PRESS to listOf(Catalogue.LATERAL_RAISE, Catalogue.DUMBBELL_BENCH_PRESS, Catalogue.SKULL_CRUSHER),
        Catalogue.PULL_UPS to listOf(Catalogue.BARBELL_ROW, Catalogue.DUMBBELL_ROW, Catalogue.SEATED_ROW, Catalogue.DUMBBELL_CURL)
    )

    /** La variante qui remplace un mouvement son jour léger, quand il ne se récupère pas vite. */
    val LIGHT_DAY_VARIANT: Map<String, String> = mapOf(Catalogue.DEADLIFT to Catalogue.ROMANIAN_DEADLIFT)

    fun isDeadlift(key: String?): Boolean = key == Catalogue.DEADLIFT

    /** Un mouvement de tirage : tractions et tirages, dont le complément utile est un rowing. */
    fun isPull(key: String?): Boolean = key == Catalogue.PULL_UPS || key == Catalogue.LAT_PULLDOWN || key == Catalogue.SEATED_ROW

    /** Un rowing : le complément qui manque à un mouvement de tirage. */
    fun isRow(key: String?): Boolean = key == Catalogue.BARBELL_ROW || key == Catalogue.DUMBBELL_ROW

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

    /**
     * Le cycle en cours (0 = premier) : les séances du programme faites les jours
     * précédents, divisées par le nombre de jours. La séance du jour n'y compte pas :
     * sinon, la première série qui la rattache au programme pourrait faire basculer
     * le cycle, et la phase avec, en pleine séance.
     */
    fun cycleIndex(sessionDays: List<String>, today: String, programDays: Int): Int =
        if (programDays <= 0) 0 else sessionDays.count { it < today } / programDays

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
        S.t("derniere_serie_au_max_au_maximum"),
        S.t("echec_deux_seances_de_suite_sur"),
        S.t("complements_3_8_a_charge_libre"),
        S.t("jour_leger_a_70_au_bas"),
        S.t("blocs_3_cycles_de_volume_memes"),
        S.t("souleve_de_terre_jamais_plus_de"),
        S.t("la_serie_au_max_s_eteint"),
        S.t("exercices_au_poids_du_corps_tractions")
    )

    val PRILEPIN_CAVEAT: String =
        S.t("le_tableau_de_prilepin_vient_de") +
            S.t("developpe_couche_ou_le_souleve_de")

    /**
     * Semaines pour aller de [from] à [target] kg de 1RM. Quand les standards de force
     * s'appliquent, la vitesse est celle du niveau courant, réévaluée chaque semaine :
     * on avance en débutant, puis en intermédiaire, puis en avancé, et ça ralentit.
     * Sans standard, la vitesse du niveau estimé reste constante. Plafond : dix ans.
     */
    fun weeksToReach(
        key: String?, from: Double, target: Double, level: StrengthLevel, lower: Boolean,
        bodyWeight: Double?, sex: Sex?
    ): Int {
        if (target <= from) return 0
        if (levelFromStandards(key, from, bodyWeight, sex) == null) {
            return Math.ceil((target - from) / weeklyGainKg(level, lower)).toInt()
        }
        var current = from
        var weeks = 0
        while (current < target && weeks < MAX_WEEKS) {
            val now = levelFromStandards(key, current, bodyWeight, sex) ?: level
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
        if (mains.isEmpty()) return CoachPlan(level, emptyList(), emptyList(), S.t("aucun_objectif_de_force_en_cours"))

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
            consecutive -> S.t("deux_jours_de_suite_sur_la")
            missing.isNotEmpty() -> S.f("aucun_jour_pour_ces_mouvements_ne", missing.joinToString(" et ") { it.short })
            layout.isNotEmpty() && layout.size > schedule.size -> S.t("une_famille_revient_plus_de_trois")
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
            // Une variante au plus par mouvement : pas de couché avec pause puis prise serrée.
            val lifts = already.mapNotNull { Variation.liftOf(it.exercise.key) }.toMutableSet()
            members.forEach { main ->
                val candidates = assistanceFor(main).filter { it.id !in taken && Variation.liftOf(it.key) !in lifts }
                val rows = candidates.filter { isRow(it.key) }
                val chosen = if (isPull(main.key) && rows.isNotEmpty()) rows.getOrNull(slot) ?: rows.first()
                else candidates.getOrNull(slot) ?: candidates.firstOrNull()
                if (chosen != null && taken.add(chosen.id)) {
                    picked += chosen
                    Variation.liftOf(chosen.key)?.let { lifts += it }
                }
            }
            return picked.map { PlanItem(it, sets = ASSIST_SETS, reps = ASSIST_REPS, percent = null, restSeconds = rest, amrap = false) }
        }

        // Le soulevé de terre se dose au bas de la fourchette le jour lourd, en 3 × 4 le
        // jour moyen, et cède sa place à une variante en charge libre le jour léger :
        // sa référence ne dit rien du roumain, et douze séries lourdes par semaine, c'est trop.
        fun mainItems(exercise: Prilepin.PlanExercise, wave: Prilepin.TemplateDay, amrap: Boolean): List<PlanItem> {
            val deadlift = isDeadlift(exercise.key)
            if (deadlift && wave.kind == Prilepin.DayKind.LEGER) {
                val variant = substituteFor(exercise)
                if (variant != null && variant.id !in mainIds) {
                    return listOf(PlanItem(variant, sets = 3, reps = 8, percent = null, restSeconds = wave.restSeconds, amrap = false))
                }
            }
            val prescription = when {
                deadlift && wave.kind == Prilepin.DayKind.LOURD -> Prilepin.lowSuggestion(wave.percent) ?: wave.prescription
                deadlift && wave.kind == Prilepin.DayKind.MOYEN -> Prescription(3, 4)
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
                // Une variante au plus par mouvement dans la journée.
                val lift = Variation.liftOf(candidate.key)
                if (lift != null && items.any { Variation.liftOf(it.exercise.key) == lift }) continue
                val extra = PlanItem(candidate, ASSIST_SETS, ASSIST_REPS, null, rest, amrap = false)
                val next = day.copy(items = items + extra)
                // On s'arrête quand ajouter dépasserait la cible de plus qu'on n'y manque.
                if (next.estimatedMinutes - target > target - day.copy(items = items).estimatedMinutes) break
                items = next.items
                if (day.copy(items = items).estimatedMinutes >= target) break
            }
            return day.copy(items = items)
        }

        val days = schedule.map { (split, pass) ->
            val members = bySplit.getValue(split)
            if (level == StrengthLevel.DEBUTANT) {
                val mains = members.map { PlanItem(it, 3, 5, 75.0, 150, amrap = !isDeadlift(it.key)) } + enduranceLines(members)
                CoachDay("${split.label} · 3 × 5", mains + assistance(members, 90, mains, slot = 0))
            } else {
                val wave = Prilepin.waveDays(waves[split] ?: Prilepin.Wave.CLASSIQUE)[pass]
                val heavy = wave.kind == Prilepin.DayKind.LOURD
                val light = wave.kind == Prilepin.DayKind.LEGER
                val mains = members.flatMap { mainItems(it, wave, amrap = heavy) } +
                    (if (heavy) emptyList() else enduranceLines(members))
                val slot = if (light) 0 else 1
                // Un jour lourd à un seul mouvement (soulevé de terre seul en legs) ferait
                // dix reps et retour au vestiaire : il reçoit son complément principal en 3 × 6.
                val extras = when {
                    !heavy -> assistance(members, 90, mains, slot)
                    members.size == 1 -> assistance(members, 120, mains, 0).map { it.copy(sets = 3, reps = 6) }
                    else -> emptyList()
                }
                fill(CoachDay("${split.label} · ${wave.name.lowercase()}", mains + extras, light = light), members, 90, light = light)
            }
        }
        val shortDays = targetMinutes?.let { t -> days.filter { !it.light && it.estimatedMinutes < t - 10 } }.orEmpty()

        val durationWarning = if (shortDays.isNotEmpty())
            S.f("pas_assez_de_complements_au_catalogue", shortDays.joinToString(", ") { it.name }, targetMinutes)
        else null

        val notes = buildList {
            add(
                S.t("la_derniere_serie_marquee_au_max") +
                    S.t("gardant_1_a_2_en_reserve") +
                    S.t("moins_2_5_la_reference_monte")
            )
            when (level) {
                StrengthLevel.DEBUTANT -> add(S.t("debutant_la_meme_dose_a_chaque"))
                StrengthLevel.INTERMEDIAIRE -> add(S.t("intermediaire_lourd_leger_moyen_toutes_les"))
                StrengthLevel.AVANCE -> add(S.t("avance_les_gains_se_comptent_par"))
            }
            add(S.t("si_un_mouvement_rate_deux_seances"))
        }
        return CoachPlan(level, days, notes, warning ?: durationWarning)
    }

    val SOURCES: List<String> = listOf(
        S.t("rippetoe_m_baker_a_practical_programming"),
        S.t("acsm_position_stand_progression_models_in"),
        S.t("kilgore_l_standards_de_force_exrx"),
        S.t("wendler_j_5_3_1_derniere"),
        S.t("prilepin_a_s_tableau_des_doses")
    )
}
