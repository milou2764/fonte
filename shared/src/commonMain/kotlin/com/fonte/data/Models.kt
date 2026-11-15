package com.fonte.data

import com.fonte.i18n.S

import kotlinx.datetime.LocalDate

/** Groupe musculaire principal d'un exercice — un seul, celui qu'on vise en le faisant. */
enum class Muscle(val label: String) {
    PECTORAUX(S.t("pectoraux")),
    DOS(S.t("dos")),
    EPAULES(S.t("epaules")),
    BICEPS(S.t("biceps")),
    TRICEPS(S.t("triceps")),
    QUADRICEPS(S.t("quadriceps")),
    ISCHIOS(S.t("ischios")),
    FESSIERS(S.t("fessiers")),
    MOLLETS(S.t("mollets")),
    ABDOS(S.t("abdos")),
    AUTRE(S.t("autre"))
}

/** Matériel avec lequel l'exercice se fait. */
enum class Equipment(val label: String) {
    BARRE(S.t("barre")),
    HALTERES(S.t("halteres")),
    POULIE(S.t("poulie")),
    MACHINE(S.t("machine")),
    CORPS(S.t("poids_du_corps")),
    AUTRE(S.t("autre"))
}

data class Exercise(
    val id: Long,
    val name: String,
    /** Nombre de séances distinctes où l'exercice apparaît. */
    val sessionCount: Int = 0,
    val lastUsedAt: Long = 0L,
    val lastWeight: Double? = null,
    val lastReps: Int? = null,
    val muscle: Muscle? = null,
    val equipment: Equipment? = null,
    /** Clé du catalogue ([Catalogue]) ; null pour un exercice créé par l'usager. */
    val key: String? = null
) {
    /** « 80 kg × 5 », rappel de la dernière série faite sur cet exercice. */
    val lastSetLabel: String?
        get() = if (lastReps == null) null else "${fmtLoad(lastWeight ?: 0.0)} × $lastReps"
}

data class SetEntry(
    val id: Long,
    val sessionId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val reps: Int,
    val weight: Double,
    val restSeconds: Int,
    val performedAt: Long,
    /** Répétitions en réserve notées après la série (RIR) ; null quand rien n'a été noté. */
    val rir: Int? = null
) {
    /**
     * Les répétitions qu'aurait faites la série menée à l'échec : les faites plus la
     * marge notée, plafonnée à [Rir.MAX] (« 4 et plus » compte pour 4, une borne basse).
     * Sans marge notée, la série est prise comme allée au bout, comme avant.
     */
    val repsToFailure: Int get() = reps + (rir?.coerceIn(0, Rir.MAX) ?: 0)

    /** « 80 kg × 5 », « poids du corps × 5 », « assistance 12 kg × 5 ». */
    val label: String
        get() = "${fmtLoad(weight)} × $reps"

    /** Jour de la série (« 2026-08-11 »), déduit de l'instant d'enregistrement. */
    val day: String
        get() = localDateOf(performedAt).toString()
}

/** Séries consécutives identiques, regroupées pour l'affichage : « Squat — 3×10 — 80 kg — 2 min ». */
data class SetGroup(
    val exerciseId: Long,
    val exerciseName: String,
    val count: Int,
    val reps: Int,
    val weight: Double,
    val restSeconds: Int,
    val setIds: List<Long>
)

/**
 * Les séries d'un exercice dans une séance, les identiques rassemblées sur une ligne.
 *
 * Une séance alterne souvent deux exercices ; les lire mélangés dans l'ordre
 * chronologique oblige à recomposer mentalement ce qu'on a fait sur chacun.
 */
data class ExerciseSets(
    val exerciseId: Long,
    val exerciseName: String,
    /** Une entrée par charge, dans l'ordre où les charges ont été abordées. */
    val charges: List<ChargeGroup>
) {
    val setCount: Int get() = charges.sumOf { it.count }
    val volumeKg: Double get() = charges.sumOf { it.volumeKg }
}

/**
 * Les séries d'un exercice à une même charge : « 80 kg · 3 × 5 reps », ou
 * « 80 kg · 5 + 5 + 4 reps » quand les répétitions ont varié.
 *
 * C'est la charge qui rassemble, pas la série exacte : une barre montée à 80 kg puis
 * tenue trois fois raconte une seule chose, même si la dernière série a cédé d'une
 * répétition.
 */
data class ChargeGroup(
    val exerciseId: Long,
    val weight: Double,
    /** Les séries faites à cette charge, de la première à la dernière. */
    val sets: List<SetEntry>
) {
    val count: Int get() = sets.size
    val setIds: List<Long> get() = sets.map { it.id }
    val totalReps: Int get() = sets.sumOf { it.reps }
    val volumeKg: Double get() = sets.sumOf { it.reps * weight }

    /**
     * « 80 kg », ou « poids du corps » quand rien n'est chargé.
     *
     * Les espaces insécables tiennent chaque valeur d'un bloc : une ligne trop longue
     * se coupe alors entre deux informations, jamais entre un nombre et son unité.
     */
    val loadLabel: String
        get() = fmtLoad(weight).nb()

    /**
     * Les répétitions faites à cette charge et leur total : « 6 × 3 = 18 reps », ou
     * « 3+3+3+3+3+2 = 17 reps » quand elles varient. Le total est écrit noir sur blanc :
     * personne n'a envie d'additionner ses séries au milieu d'une séance.
     */
    val repsLabel: String
        get() {
            val reps = sets.map { it.reps }
            val total = totalReps
            val first = reps.first()
            val word = S.p("reps", total)
            return when {
                reps.any { it != first } -> "${reps.joinToString("+")} = ${"$total $word".nb()}"
                count == 1 -> "$total $word".nb()
                else -> "$count × $first = ${"$total $word".nb()}"
            }
        }

    /**
     * « 83 % du 1RM » : la charge rapportée à la force de référence, corps compris
     * pour un exercice au poids du corps. Null sans référence, ou quand la charge
     * système est nulle (assistance égale au corps).
     */
    fun intensityLabel(ref: StrengthRef?): String? {
        if (ref == null || ref.weight <= 0) return null
        val load = ref.systemLoad(weight)
        if (load <= 0) return null
        val pct = Math.round(load / ref.weight * 100)
        return S.f("du", pct, ref.kindLabel).nb()
    }

    /** La récupération, seulement si elle est la même sur toutes les séries de la charge. */
    val restLabel: String?
        get() {
            val rest = sets.first().restSeconds
            return if (sets.any { it.restSeconds != rest }) null else S.f("recup", fmtRest(rest)).nb()
        }
}

/** Unité dans laquelle se compte un plat. */
enum class MealUnit(val label: String, val short: String, val defaultRef: Double) {
    GRAMME(S.t("grammes"), "g", 100.0),
    CENTILITRE(S.t("centilitres"), "cl", 10.0),
    UNITE(S.t("unites"), S.t("unite"), 1.0)
}

/** « 30 cl », « 150 g », « 2 unités ». */
fun fmtAmount(amount: Double, unit: MealUnit): String = when (unit) {
    MealUnit.UNITE -> "${fmtWeight(amount)} ${S.p("unites", if (amount > 1) 2 else 1)}"
    else -> "${fmtWeight(amount)} ${unit.short}"
}

/**
 * Un plat, avec les valeurs nutritionnelles rapportées à une quantité de référence :
 * 10 cl de lait valent 3,2 g de protéines, pas « un lait ».
 */
data class Meal(
    val id: Long,
    val name: String,
    val calories: Int,
    val protein: Double,
    val refQuantity: Double = 1.0,
    val unit: MealUnit = MealUnit.UNITE,
    val useCount: Int = 0,
    val lastUsedAt: Long = 0L,
    /** Lipides et glucides sont facultatifs : un plat maison n'a pas toujours l'étiquette. */
    val fat: Double? = null,
    val carbs: Double? = null
) {
    /** « pour 10 cl » */
    val refLabel: String get() = fmtAmount(refQuantity, unit)

    /** « 250 kcal · 30 g prot. · 8 g lip. · 40 g gluc. », sans les macros absentes. */
    val nutritionLabel: String get() = macroLabel(calories.toDouble(), protein, fat, carbs)
}

/** Ligne de macros commune aux plats et aux totaux ; les valeurs nulles sont tues. */
fun macroLabel(calories: Double, protein: Double, fat: Double?, carbs: Double?): String =
    buildList {
        add(S.f("kcal", fmtInt(Math.round(calories))))
        add(S.f("g_prot", fmtWeight(round1(protein))))
        fat?.let { add(S.f("g_lip", fmtWeight(round1(it)))) }
        carbs?.let { add(S.f("g_gluc", fmtWeight(round1(it)))) }
    }.joinToString(" · ")

private fun round1(v: Double): Double = Math.round(v * 10.0) / 10.0

/**
 * Ce qui a été consommé d'un plat dans la journée. Une seule ligne par plat et par
 * jour : réappuyer sur « + » cumule la quantité au lieu d'allonger la liste.
 */
data class MealEntry(
    val id: Long,
    val mealId: Long,
    val name: String,
    val calories: Int,
    val protein: Double,
    val refQuantity: Double,
    val unit: MealUnit,
    /** Quantité consommée, exprimée dans l'unité du plat. */
    val amount: Double,
    val day: String,
    val consumedAt: Long,
    val fat: Double? = null,
    val carbs: Double? = null
) {
    private val ratio: Double get() = if (refQuantity > 0) amount / refQuantity else 0.0
    val totalCalories: Double get() = calories * ratio
    val totalProtein: Double get() = protein * ratio
    /** Null quand le plat n'a pas la valeur : un zéro fausserait le total du jour. */
    val totalFat: Double? get() = fat?.let { it * ratio }
    val totalCarbs: Double? get() = carbs?.let { it * ratio }
    val amountLabel: String get() = fmtAmount(amount, unit)
    val nutritionLabel: String get() = macroLabel(totalCalories, totalProtein, totalFat, totalCarbs)
}

data class DayTotals(
    val calories: Int,
    val protein: Double,
    val setCount: Int,
    val volumeKg: Double,
    /** Sommes des plats qui renseignent la valeur ; 0 si aucun. */
    val fat: Double = 0.0,
    val carbs: Double = 0.0
)

/** Une valeur proposée (répétitions, masse, récup) avec sa fréquence d'usage. */
data class Suggestion(val value: Double, val count: Int)

enum class Sex(val label: String) {
    HOMME(S.t("homme")),
    FEMME(S.t("femme")),
    AUTRE(S.t("autre"))
}

/** Le thème choisi par l'usager. */
enum class Appearance(val label: String) {
    SYSTEME(S.t("comme_le_systeme")),
    SOMBRE(S.t("sombre")),
    CLAIR(S.t("clair"))
}

data class Profile(
    val birthDate: LocalDate? = null,
    val sex: Sex? = null,
    val calorieGoal: Int? = null,
    val proteinGoal: Double? = null,
    val fatGoal: Double? = null,
    val carbsGoal: Double? = null,
    val heightCm: Double? = null,
    /** Masse grasse en %, facultative : elle permet Katch-McArdle. */
    val bodyFat: Double? = null,
    val activity: ActivityLevel? = null,
    val massGoal: MassGoal? = null,
    /** Vitesse choisie, en % du poids par semaine (signée) ; null = maintien. */
    val ratePct: Double? = null,
    /** Écart libre en kcal/jour, qui prime sur la vitesse quand il est donné. */
    val customDelta: Int? = null,
    val goalWeight: Double? = null,
    /** Formule ou observation pour la maintenance ; null = observée dès qu'elle est fiable. */
    val maintenanceMode: MaintenanceMode? = null,
    /** Jour ISO du dernier changement de cible calorique : le bilan ne juge que la suite. */
    val targetUpdatedAt: LocalDate? = null,
    /** Répartition choisie ; null = celle recommandée pour l'objectif. */
    val macroSplit: MacroSplit? = null,
    /** L'usager a demandé à ne plus voir la carte « Bien démarrer » sur l'accueil. */
    val onboardingDismissed: Boolean = false,
    /** Sombre, clair, ou comme le système. */
    val appearance: Appearance = Appearance.SYSTEME,
    /** Couleurs tirées du fond d'écran (Android 12+), à la place de l'orange de Fonte. */
    val dynamicColors: Boolean = false,
    /** Mettre en pause podcasts et musique à la fin de la récup, les relancer à la série suivante. */
    val pauseMedia: Boolean = true,
    /** Jours du rappel de séance, « 1,3,5 » (1 = lundi) ; null sans rappel. */
    val reminderDays: String? = null,
    /** Heure du rappel de séance. */
    val reminderHour: Int = Reminder.DEFAULT_HOUR,
    /** Garder l'écran allumé tant que la séance du jour est affichée et pas finie. */
    val keepScreenOn: Boolean = true,
    /** Enchaîner en superset les compléments qui ne se gênent pas. */
    val supersets: Boolean = true,
    /** Suivre la prise de créatine, avec un rappel le soir si elle manque. */
    val creatine: Boolean = true,
    /** Heure du rappel de créatine. */
    val creatineHour: Int = Creatine.DEFAULT_HOUR
) {
    val age: Int?
        get() = birthDate?.let { yearsBetween(it, today()) }
}

data class WeightEntry(
    val id: Long,
    val day: String,
    val measuredAt: Long,
    val weight: Double
)

/** Un point de mesure de la force maximale sur un exercice. */
data class OneRm(
    val id: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val day: String,
    val recordedAt: Long,
    val weight: Double,
    /** true = estimé depuis une série (Epley), false = testé en salle. */
    val estimated: Boolean
)

/** Dernier point de 1RM d'un exercice, avec le précédent pour la tendance. */
data class OneRmSummary(
    val exerciseId: Long,
    val exerciseName: String,
    val latest: OneRm,
    val previous: OneRm?,
    val pointCount: Int
) {
    val delta: Double? get() = previous?.let { latest.weight - it.weight }
}

/**
 * Un cap fixé sur un exercice : un nombre de répétitions, une charge, ou les deux —
 * auquel cas les deux doivent tenir dans la même série (« 100 kg × 5 »).
 *
 * L'atteinte n'est pas un drapeau qu'on coche : elle se relit dans les séries, donc
 * un objectif déjà dépassé avant d'être fixé apparaît atteint, à sa vraie date.
 */
data class ExerciseGoal(
    val exerciseId: Long,
    val exerciseName: String,
    val targetReps: Int?,
    val targetWeight: Double?,
    val createdAt: Long,
    /** Première série à avoir rempli l'objectif, s'il est atteint. */
    val achievedBy: SetEntry?,
    /** Série qui s'en approche le plus, pour situer le chemin restant. */
    val bestSet: SetEntry?,
    /** Le record sur cet objectif et ce qui s'est passé depuis. */
    val record: GoalRecord? = null,
    /** Date à laquelle on veut y être, facultative : elle permet de juger le réalisme. */
    val targetDate: LocalDate? = null
) {
    val reached: Boolean get() = achievedBy != null

    /** « 100 kg × 5 », « 100 kg », « 12 répétitions ». */
    val targetLabel: String
        get() = when {
            targetWeight != null && targetReps != null -> S.f("kg_7", fmtWeight(targetWeight), targetReps)
            targetWeight != null -> "${fmtWeight(targetWeight)} kg"
            targetReps != null -> "$targetReps ${S.p("repetitions", targetReps)}"
            else -> "—"
        }

    /**
     * Avancement de 0 à 1, borné par la moitié la moins remplie de l'objectif : une
     * charge atteinte mais à trop peu de répétitions ne fait pas un objectif rempli.
     */
    val progress: Float
        get() {
            if (reached) return 1f
            val set = bestSet ?: return 0f
            val reps = targetReps?.let { minOf(1.0, set.reps.toDouble() / it) } ?: 1.0
            val weight = targetWeight?.let { minOf(1.0, set.weight / it) } ?: 1.0
            return minOf(reps, weight).toFloat()
        }
}

/**
 * Le record d'un objectif et ce qui s'est passé depuis.
 *
 * Le record, c'est la meilleure série jamais faite vers cet objectif. La refaire à
 * l'identique ne le bat pas, mais compte comme une tentative : c'est ce jour-là que
 * le compteur repart. [sessionsSince] dit alors combien de séances de l'exercice ont
 * suivi sans nouvelle attaque du record — un jour où l'exercice a été travaillé,
 * fût-ce d'une seule série, compte pour une séance.
 */
data class GoalRecord(
    val recordDay: String,
    val lastAttemptDay: String,
    val sessionsSince: Int
) {
    /** Le record a été égalé après le jour où il a été établi. */
    val equalled: Boolean get() = lastAttemptDay != recordDay
}

// ----------------------------------------------------------------- VAMEVAL

/**
 * Vitesse du palier VAMEVAL, protocole Cazorla : départ à 8 km/h, puis 0,5 km/h de
 * plus à chaque palier d'une minute. Le palier atteint donne donc directement la VMA.
 */
fun vamevalSpeed(stage: Double): Double = 8.0 + 0.5 * (stage - 1)

const val VAMEVAL_FIRST_SPEED = 8.0

/** « palier 13 · 14 km/h » */
fun fmtStage(stage: Double): String =
    S.f("palier_km_h_2", fmtWeight(stage), fmtWeight(vamevalSpeed(stage)))

/** Un test VAMEVAL passé. */
data class VamevalTest(
    val id: Long,
    val day: String,
    val recordedAt: Long,
    val stage: Double
) {
    val speed: Double get() = vamevalSpeed(stage)
}

/**
 * Le palier visé au VAMEVAL. Comme les objectifs de force, l'atteinte se relit dans
 * les tests enregistrés plutôt que d'être cochée à la main.
 */
data class VamevalGoal(
    val targetStage: Double,
    val createdAt: Long,
    /** Test le plus récent, celui qui dit où on en est aujourd'hui. */
    val latest: VamevalTest?,
    /** Meilleur palier atteint, tous tests confondus. */
    val best: VamevalTest?,
    /** Premier test à avoir atteint le palier visé. */
    val achievedBy: VamevalTest?
) {
    val reached: Boolean get() = achievedBy != null

    val targetLabel: String get() = fmtStage(targetStage)

    /** Avancement, rapporté au palier visé comme les objectifs de charge. */
    val progress: Float
        get() {
            if (reached) return 1f
            val current = best?.stage ?: return 0f
            if (targetStage <= 0) return 0f
            return minOf(1.0, current / targetStage).toFloat()
        }
}

/**
 * Charge d'une journée d'entraînement, telle que la lit le calendrier.
 *
 * [intensity] est la charge moyenne rapportée à la force maximale de l'exercice, de 0
 * à 1. Elle n'existe que si la journée contient des séries chargées sur des exercices
 * dont la force de référence est connue — une séance de tractions au poids du corps
 * n'a pas d'intensité relative, et l'inventer n'aurait pas de sens.
 */
data class TrainingDay(
    val day: String,
    val setCount: Int,
    val volumeKg: Double,
    val intensity: Double?,
    val exerciseCount: Int
)

/** Ce qu'un exercice a pesé dans une journée, charge par charge. */
data class DayExercise(
    val exerciseId: Long,
    val name: String,
    /** Une entrée par charge soulevée, de la plus lourde à la plus légère. */
    val charges: List<ChargeGroup>,
    val volumeKg: Double,
    val intensity: Double?
) {
    val setCount: Int get() = charges.sumOf { it.count }
    val totalReps: Int get() = charges.sumOf { it.totalReps }
}

/** Le volume soulevé une semaine donnée ; [weekStart] est le lundi, en jour ISO. */
data class WeekVolume(
    val weekStart: String,
    val volumeKg: Double,
    val setCount: Int
)

/** Le volume d'une période rapporté à un groupe musculaire ; null = exercices non classés. */
data class MuscleVolume(
    val muscle: Muscle?,
    val volumeKg: Double,
    val setCount: Int
) {
    val label: String get() = muscle?.label ?: S.t("non_classe")
}

/** « 72 % » ou « — » quand la charge n'est pas rapportable à un maximum. */
fun fmtIntensity(intensity: Double?): String =
    intensity?.let { "${Math.round(it * 100)} %" } ?: "—"

/** Au-delà de ce seuil de charge relative, la journée compte comme lourde. */
const val HEAVY_INTENSITY = 0.80

// -------------------------------------------------------------- programmes

/** Façon dont la charge d'une ligne de programme est prescrite. */
enum class LoadKind { LIBRE, POURCENT, MASSE }

/**
 * Phase d'un programme périodisé, déduite du nombre de cycles faits : la même ligne
 * se lit plus légère et plus longue en volume, allégée en décharge, telle quelle en force.
 */
enum class Phase(val label: String, val detail: String) {
    FORCE("force", S.t("charges_et_series_telles_que_prescrites")),
    VOLUME("volume", S.t("memes_charges_une_serie_de_plus")),
    DECHARGE(S.t("decharge"), S.t("decharge_detail")),
    /** Les jours avant une tentative de record prévue : prime sur la phase du cycle. */
    AFFUTAGE(S.t("affutage"), S.t("affutage_detail")),
    /** Les premières séances après une pause : charges allégées, remontée progressive. */
    REPRISE(S.t("reprise"), S.t("reprise_detail"))
}

/**
 * Une ligne de programme : « Développé couché — 5 × 4 à 85 % du 1RM ».
 *
 * [strength] est la force maximale de référence au moment de la lecture ; c'est elle
 * qui convertit un pourcentage en kilos. Elle n'a pas besoin d'un 1RM testé : une
 * série passée suffit à l'estimer.
 */
data class ProgramItem(
    val id: Long,
    val dayId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    /** Clé du catalogue de l'exercice, s'il en vient : ce que le code compare. */
    val exerciseKey: String? = null,
    val position: Int,
    val sets: Int,
    val reps: Int,
    val percentOneRm: Double?,
    val weight: Double?,
    val strength: StrengthRef? = null,
    /** Récupération prescrite entre les séries ; null = celle que l'app suggère. */
    val restSeconds: Int? = null,
    /** Dernière série au maximum de répétitions propres. */
    val amrap: Boolean = false,
    /** Phase du cycle en cours ; elle module séries, reps et charge sans toucher la ligne stockée. */
    val phase: Phase = Phase.FORCE,
    /** Ligne posée en remède après une tentative de record : « cause|exercice visé ». */
    val remedy: String? = null,
    /** Cycle (index) à partir duquel le remède arrive à terme. */
    val remedyUntil: Int? = null,
    /** En reprise, la part des charges habituelles (0,7 à 1). */
    val returnFactor: Double = 1.0,
    /** Variante du cycle : le nom du complément d'origine qu'elle remplace. */
    val rotatedFrom: String? = null,
    /** Une série ajoutée parce que ce mouvement visé stagne : son nom. */
    val boostedFor: String? = null,
    /** Remplacé pour aujourd'hui par l'usager : le nom de l'exercice prévu. */
    val swappedFrom: String? = null,
    /** La lettre du superset (« A », « B »…) qui lie cette ligne à sa voisine ; null seule. */
    val superset: Char? = null,
    /** Mise là pour un muscle visé qui manquait au jour : la ligne qu'elle remplace… */
    val fillsFor: String? = null,
    /** … et le muscle qu'elle couvre. */
    val fillsMuscle: Muscle? = null,
    /** Un bonus, en fin de séance : à faire s'il reste du temps, hors de l'avancement. */
    val bonus: Boolean = false
) {
    fun inPhase(phase: Phase, returnFactor: Double = 1.0): ProgramItem = copy(phase = phase, returnFactor = returnFactor)

    val isRemedy: Boolean get() = remedy != null
    val remedyFailure: FailureType? get() = remedy?.substringBefore('|')?.let { FailureType.fromKey(it) }
    val remedyTargetId: Long? get() = remedy?.substringAfter('|', "")?.toLongOrNull()

    /**
     * La série au max n'a de sens que sur une charge qui compte : sous 70 % du 1RM,
     * un « max » à RIR 1–2 ferait quinze reps sans rien dire de la force. Elle
     * s'éteint donc quand la phase fait descendre la ligne sous ce seuil.
     */
    val effectiveAmrap: Boolean
        get() = amrap && phase != Phase.AFFUTAGE && phase != Phase.REPRISE && phase != Phase.DECHARGE && (effectivePercent?.let { it >= AMRAP_MIN_PERCENT } ?: true)

    /**
     * En phase volume, une ligne en % du 1RM garde sa charge et gagne une série, tant
     * que le total reste dans la fourchette Prilepin de sa zone. Baisser l'intensité,
     * comme on le faisait, rapprochait tous les jours du même pourcentage et défaisait
     * la vague choisie ; le volume vient des séries, la barre ne bouge pas. Null hors
     * phase volume, sans %, ou quand la fourchette est déjà pleine.
     */
    private val volumePrescription: Prescription?
        get() {
            if (phase != Phase.VOLUME || percentOneRm == null) return null
            val zone = Prilepin.zone(percentOneRm) ?: return null
            val extra = Prescription(sets + 1, reps)
            return if (extra.total <= zone.totalMax) extra else null
        }

    /**
     * Séries à faire dans la phase : la moitié en décharge ; en volume, la dose de la
     * zone pour une ligne en %, et une série de moins (min 2) pour un complément à
     * charge libre — la récupération va aux mouvements visés.
     */
    val effectiveSets: Int
        get() = when {
            // L'affûtage passe avant tout, remèdes compris : on arrive frais à la tentative.
            phase == Phase.AFFUTAGE -> Taper.sets(sets, loaded = loadKind != LoadKind.LIBRE && !isRemedy)
            // La reprise : deux tiers des séries, remèdes compris.
            phase == Phase.REPRISE -> maxOf(1, (sets * 2 + 2) / 3)
            // Un remède se fait tel quel : sa dose est celle qui soigne la cause.
            isRemedy -> sets
            else -> when (phase) {
            Phase.FORCE -> sets
            Phase.VOLUME -> volumePrescription?.sets ?: if (loadKind == LoadKind.LIBRE && !amrap) maxOf(2, sets - 1) else sets
            Phase.DECHARGE -> Deload.sets(sets)
            Phase.AFFUTAGE, Phase.REPRISE -> sets
            }
        }

    /** Vrai si la « répétition » est une seconde de tenue (suspension, gainage). */
    val timed: Boolean get() = exerciseKey in Catalogue.TIMED

    /**
     * Répétitions par série dans la phase : celles de la dose de la zone en volume,
     * plafonnées à [DEADLIFT_MAX_REPS] sur le soulevé de terre, dont chaque rep coûte
     * bien plus qu'au couché.
     */
    val effectiveReps: Int
        get() {
            val base = if (phase == Phase.VOLUME) volumePrescription?.reps ?: reps else reps
            return if (Coach.isDeadlift(exerciseKey)) minOf(base, DEADLIFT_MAX_REPS) else base
        }

    /** Pourcentage du 1RM dans la phase : × [Deload.LOAD] en décharge, au demi-point. */
    val effectivePercent: Double?
        get() = percentOneRm?.let {
            when (phase) {
                Phase.FORCE -> it
                // La phase volume ne touche pas à la charge : seule la décharge l'allège.
                Phase.VOLUME -> it
                Phase.DECHARGE -> Math.round(it * Deload.LOAD * 2) / 2.0
                // L'affûtage garde l'intensité : seul le volume baisse.
                Phase.AFFUTAGE -> it
                // En reprise, la part des charges habituelles, au demi-point.
                Phase.REPRISE -> Math.round(it * returnFactor * 2) / 2.0
            }
        }

    /** Masse fixe dans la phase : allégée en décharge, sauf le poids du corps qui reste tel quel. */
    val effectiveWeight: Double?
        get() = weight?.let {
            when {
                it <= 0 -> it
                phase == Phase.DECHARGE -> plateRound(it * Deload.LOAD)
                phase == Phase.REPRISE -> plateRound(it * returnFactor)
                else -> it
            }
        }

    /** « récup 3 min », ou null quand rien n'est prescrit. */
    val restLabel: String? get() = restSeconds?.takeIf { it > 0 }?.let { S.f("recup", fmtRest(it)) }

    /** « 5 × 4 · 85 % du 1RM ≈ 80 kg · récup 3 min · dernière au max » */
    val prescriptionLabel: String
        get() = (if (phase != Phase.FORCE && (!isRemedy || phase == Phase.AFFUTAGE || phase == Phase.REPRISE)) "${phase.label} · " else "") +
            "$volumeLabel · $loadLabel" + (restLabel?.let { " · $it" } ?: "") +
            (if (effectiveAmrap) S.t("derniere_au_max_rir_12") else "") +
            (if (loadKind == LoadKind.POURCENT && strength?.systemBased == true) S.t("corps_compris_suit_tes_pesees") else "")

    val loadKind: LoadKind
        get() = when {
            percentOneRm != null -> LoadKind.POURCENT
            weight != null -> LoadKind.MASSE
            else -> LoadKind.LIBRE
        }

    /** « 5 × 4 », dans la phase en cours ; « 3 × 30 s » pour une tenue. */
    val volumeLabel: String get() = "$effectiveSets × $effectiveReps" + if (timed) " s" else ""

    /** La masse à charger, quand elle est connue (négative = assistance, 0 = poids du corps). */
    /**
     * La charge suggérée d'une ligne à charge libre : celle qui laisse environ
     * [Rir.FREE_TARGET] répétitions en réserve sur les reps prescrites, d'après la
     * référence de force (Epley à l'envers) ; allégée en décharge et en reprise comme
     * les autres lignes. Au poids du corps, c'est le lest (négatif = assistance), et
     * 0 quand le corps seul suffit. Null sans référence, ou sur une tenue chronométrée.
     */
    val suggestedFreeLoad: Double?
        get() {
            if (loadKind != LoadKind.LIBRE || timed) return null
            val ref = strength ?: return null
            val system = ref.weight / (1 + (effectiveReps + Rir.FREE_TARGET) / 30.0)
            val factor = when (phase) {
                Phase.DECHARGE -> Deload.LOAD
                Phase.REPRISE -> returnFactor
                else -> 1.0
            }
            val raw = system * factor - (ref.bodyWeight ?: 0.0)
            // Moins d'un disque de lest ou d'assistance : le corps seul.
            return if (ref.bodyWeight != null && kotlin.math.abs(raw) < 2.5) 0.0 else plateRound(raw)
        }

    val resolvedWeight: Double?
        get() = when (loadKind) {
            LoadKind.MASSE -> effectiveWeight
            LoadKind.POURCENT -> strength?.loadFor(effectivePercent!!)
            LoadKind.LIBRE -> null
        }

    /** « 85 % du 1RM ≈ 80 kg », « 85 % du 1RM ≈ assistance 12 kg », « 60 kg », « charge libre ». */
    val loadLabel: String
        get() = when (loadKind) {
            LoadKind.MASSE -> fmtLoad(effectiveWeight!!)
            LoadKind.LIBRE -> suggestedFreeLoad?.let { S.f("charge_suggeree", fmtLoad(it)) } ?: S.t("charge_libre")
            LoadKind.POURCENT -> {
                val pct = S.f("du", fmtWeight(effectivePercent!!), strength?.kindLabel ?: "1RM")
                resolvedWeight?.let { "$pct ≈ ${fmtLoad(it)}" }
                    ?: S.f("aucune_reference_de_force", pct)
            }
        }

    /** « Développé couché — 5 × 4 · 85 % du 1RM ≈ 80 kg · récup 3 min » */
    val fullLabel: String get() = "$exerciseName — $prescriptionLabel"

    /**
     * Avancement sur la ligne, en séries équivalentes : le total des répétitions
     * faites à la charge prescrite, divisé par les répétitions d'une série, plafonné
     * au nombre de séries. 3 × 3 puis 3 × 2 valent donc bien 5 × 3 : c'est le volume
     * qui compte, pas la façon de le découper.
     *
     * La charge n'entre en jeu que si elle est prescrite — sinon deux lignes du même
     * exercice se partageraient le décompte. Pour un pourcentage, on tolère 10 % en
     * dessous : la référence de force peut monter en cours de séance (dernière série
     * au max) et déplacer la charge.
     */
    fun doneIn(sets: List<SetEntry>): Int {
        val reps = effectiveReps
        if (reps <= 0) return 0
        val target = resolvedWeight
        val floor = target?.let { if (loadKind == LoadKind.POURCENT) it * 0.9 else it }
        val totalReps = sets
            .filter { it.exerciseId == exerciseId && (floor == null || it.weight >= floor - 0.01) }
            .sumOf { it.reps }
        return (totalReps / reps).coerceAtMost(effectiveSets)
    }
}

data class ProgramDay(
    val id: Long,
    val programId: Long,
    val position: Int,
    val name: String?,
    val items: List<ProgramItem> = emptyList()
) {
    /** « Jour 2 » ou « Jour 2 · Tirage ». */
    val title: String get() = S.f("jour_2", position) + (name?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")

    /** Les lignes à faire : les bonus, en fin de séance s'il reste du temps, n'en sont pas. */
    val required: List<ProgramItem> get() = items.filter { !it.bonus }

    val setCount: Int get() = required.sumOf { it.effectiveSets }

    /** Séries faites sur les lignes à faire, sans compter au-delà du prévu de chacune. */
    fun doneIn(sets: List<SetEntry>): Int = required.sumOf { minOf(it.doneIn(sets), it.effectiveSets) }

    /** Durée estimée de la séance, bonus non compris, en minutes ; 0 pour un jour vide. */
    val estimatedMinutes: Int get() = Duration.minutes(required)

    /** « ~55 min », ou « ~1 h 10 ». */
    val durationLabel: String get() = Duration.label(estimatedMinutes)

    fun inPhase(phase: Phase, returnFactor: Double = 1.0): ProgramDay = copy(items = items.map { it.inPhase(phase, returnFactor) })
}

/** Sous ce pourcentage, pas de série au max : la charge ne dit plus rien de la force. */
const val AMRAP_MIN_PERCENT = 70.0


/** Le soulevé de terre ne dépasse pas 4 reps par série, quelle que soit la phase. */
const val DEADLIFT_MAX_REPS = 4

/**
 * Estimation de la durée d'une séance à partir des lignes du jour. Une série
 * dure à peu près 3 secondes par répétition plus la mise en place ; entre deux
 * séries on récupère ce qui est prescrit, sinon 90 s ; entre deux exercices on
 * change de poste ; et on s'échauffe avant de commencer.
 */
object Duration {
    const val WARMUP_SECONDS = 600
    const val SECONDS_PER_REP = 3
    const val SETUP_SECONDS_PER_SET = 15
    const val TRANSITION_SECONDS = 120
    const val DEFAULT_REST_SECONDS = 90

    fun setSeconds(item: ProgramItem): Int = item.effectiveReps * SECONDS_PER_REP + SETUP_SECONDS_PER_SET

    /** Secondes d'une ligne : ses séries, et les récupérations entre elles (pas après la dernière). */
    fun itemSeconds(item: ProgramItem): Int {
        val sets = item.effectiveSets
        if (sets <= 0) return 0
        val rest = item.restSeconds?.takeIf { it > 0 } ?: DEFAULT_REST_SECONDS
        return sets * setSeconds(item) + (sets - 1) * rest
    }

    /**
     * Secondes d'un superset : les séries des deux lignes, le passage de l'une à
     * l'autre ([Supersets.SWITCH_SECONDS]), et une seule récup par tour, celle de la
     * seconde ligne. C'est là que le superset fait gagner du temps.
     */
    fun pairSeconds(a: ProgramItem, b: ProgramItem): Int {
        val rounds = maxOf(a.effectiveSets, b.effectiveSets)
        if (rounds <= 0) return 0
        val rest = b.restSeconds?.takeIf { it > 0 } ?: DEFAULT_REST_SECONDS
        return a.effectiveSets * setSeconds(a) + b.effectiveSets * setSeconds(b) +
            minOf(a.effectiveSets, b.effectiveSets) * Supersets.SWITCH_SECONDS + (rounds - 1) * rest
    }

    fun minutes(items: List<ProgramItem>): Int {
        if (items.isEmpty()) return 0
        // Les lignes d'un même superset forment un seul poste.
        val stations = mutableListOf<List<ProgramItem>>()
        for (item in items) {
            val last = stations.lastOrNull()
            if (item.superset != null && last != null && last.size == 1 && last[0].superset == item.superset) {
                stations[stations.lastIndex] = last + item
            } else stations += listOf(item)
        }
        val work = stations.sumOf { if (it.size == 2) pairSeconds(it[0], it[1]) else itemSeconds(it[0]) } +
            (stations.size - 1) * TRANSITION_SECONDS
        return Math.round((WARMUP_SECONDS + work) / 60.0).toInt()
    }

    fun label(minutes: Int): String = when {
        minutes <= 0 -> "—"
        minutes < 60 -> S.f("min", minutes)
        minutes % 60 == 0 -> "~${minutes / 60} h"
        else -> "~${minutes / 60} h ${pad2(minutes % 60)}"
    }
}

data class Program(
    val id: Long,
    val name: String,
    val active: Boolean,
    val createdAt: Long,
    val days: List<ProgramDay> = emptyList(),
    /** Blocs volume / force et décharges déduits du nombre de cycles faits. */
    val periodized: Boolean = false
) {
    /**
     * Le programme en texte, à coller dans une note, un message ou une IA : un titre,
     * puis chaque jour avec ses lignes telles qu'elles se lisent en séance (charge
     * résolue depuis la force du moment, récup, dernière série au max).
     */
    fun toText(phase: Phase = Phase.FORCE, returnFactor: Double = 1.0): String = buildString {
        appendLine(name)
        val days = days.map { it.inPhase(phase, returnFactor) }
        val filled = days.filter { it.items.isNotEmpty() }
        val average = if (filled.isEmpty()) 0 else filled.sumOf { it.estimatedMinutes } / filled.size
        appendLine(
            "${days.size} ${S.p("jours", days.size)} · " +
                S.f("series_par_cycle", days.sumOf { it.setCount }) +
                (if (average > 0) S.f("par_seance", Duration.label(average)) else "") +
                S.t("exporte_depuis_fonte")
        )
        days.forEach { day ->
            appendLine()
            appendLine(day.title + if (day.items.isNotEmpty()) " · ${day.durationLabel}" else "")
            if (day.items.isEmpty()) appendLine(S.t("aucun_exercice_2"))
            day.items.forEach { item -> appendLine("- ${item.exerciseName} : ${item.prescriptionLabel}") }
        }
    }.trimEnd()
}

/**
 * Force maximale de référence sur un exercice.
 *
 * Elle vaut soit un 1RM réellement enregistré, soit l'estimation tirée de la meilleure
 * série passée : quatre répétitions à 90 kg disent déjà quelque chose du maximum, même
 * si ce n'est pas le maximum exact. La provenance voyage avec la valeur, pour que
 * l'affichage n'annonce jamais une estimation comme une mesure.
 */
data class StrengthRef(
    val exerciseId: Long,
    val exerciseName: String,
    /**
     * Le maximum, en kg. Pour un exercice au poids du corps (tractions, dips), c'est
     * la charge système — corps + lest — car c'est elle que les muscles déplacent ;
     * [bodyWeight] est alors renseigné et [addedLoad] rend le lest seul.
     */
    val weight: Double,
    /** true = 1RM enregistré, false = estimé depuis [fromSet]. */
    val measured: Boolean,
    /** Série d'où sort l'estimation ; null quand la valeur est enregistrée. */
    val fromSet: SetEntry?,
    val at: Long,
    val bodyWeight: Double? = null
) {
    val systemBased: Boolean get() = bodyWeight != null

    /** Le lest équivalent au maximum (négatif = assistance) ; la charge elle-même sinon. */
    val addedLoad: Double get() = Math.round((weight - (bodyWeight ?: 0.0)) * 10) / 10.0

    /** Charge système d'une série à [added] kg de lest sur cet exercice. */
    fun systemLoad(added: Double): Double = added + (bodyWeight ?: 0.0)

    /** Le lest (ou la charge) à mettre pour [percent] % du maximum, arrondi aux 2,5 kg. */
    fun loadFor(percent: Double): Double = plateRound(weight * percent / 100.0 - (bodyWeight ?: 0.0))

    /** « 1RM » ou « 1RM estimé ». */
    val kindLabel: String get() = if (measured) "1RM" else S.t("1rm_estime")

    /** « 96,3 kg », ou « lest 34 kg (120 kg corps compris) ». */
    val valueLabel: String
        get() = if (!systemBased) "${fmtWeight(weight)} kg"
        else S.f("kg_corps_compris", fmtLoad(addedLoad), fmtWeight(weight))

    /** « 1RM enregistré », « estimé d'après 70 kg × 8 ». */
    val originLabel: String
        get() = if (measured) S.t("1rm_enregistre")
        else S.f("estime_d_apres", fromSet?.label ?: S.t("tes_series")) + (if (systemBased) S.t("corps_compris_2") else "")
}

/** « 80 kg », « poids du corps », « assistance 12 kg » : une charge sur un exercice. */
fun fmtLoad(weight: Double): String = when {
    weight > 0.0 -> "${fmtWeight(weight)} kg"
    weight < 0.0 -> S.f("assistance_kg", fmtWeight(-weight))
    else -> S.t("poids_du_corps_2")
}

/**
 * Au-delà d'une douzaine de répétitions, Epley surestime nettement : les séries plus
 * longues sont écartées de l'estimation plutôt que de gonfler la référence.
 */
const val EPLEY_MAX_REPS = 12

/**
 * Arrondi aux 2,5 kg : c'est le plus petit saut réellement chargeable sur une barre
 * (un disque de 1,25 kg de chaque côté). Proposer 78,6 kg serait exact et inutile.
 */
fun plateRound(weight: Double): Double = Math.round(weight / 2.5) * 2.5

/**
 * Formule d'Epley : 1RM ≈ masse × (1 + répétitions / 30).
 * Fiable jusqu'à une dizaine de répétitions, au-delà elle surestime.
 *
 * À une seule répétition, la formule renvoie 1,033 × la masse — elle prêterait donc
 * 113,7 kg à quelqu'un qui a soulevé 110 kg une fois. Une série d'une répétition est
 * déjà un maximum soulevé : on la retient telle quelle plutôt que d'inventer des
 * kilos jamais portés.
 */
fun epley(weight: Double, reps: Int): Double =
    if (reps <= 1) weight
    else Math.round(weight * (1 + reps / 30.0) * 10.0) / 10.0

/** Nombre de séances sur un même exercice avant de proposer un point de 1RM. */
const val ONE_RM_SESSION_THRESHOLD = 11

/** Affichage à la française : « 60 », « 62,5 » — jamais « 62.5 » ni « 35,400000001 ». */
fun fmtWeight(w: Double): String {
    val r = Math.round(w * 100) / 100.0
    return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString().replace('.', S.decimal)
}

/**
 * Entier à la française : « 2 600 ». L'espace insécable produite par la locale est
 * remplacée par une espace ordinaire, plus sûre à l'affichage comme au copier-coller.
 */
fun fmtInt(value: Number): String {
    val n = value.toLong()
    val digits = kotlin.math.abs(n).toString()
    val grouped = digits.reversed().chunked(3).joinToString(S.thousands).reversed()
    return if (n < 0) "-$grouped" else grouped
}

/**
 * Un volume soulevé, à la française : « 1 200 kg », « 862,5 kg ». Les milliers sont
 * séparés, sans quoi « 10508 » se déchiffre au lieu de se lire.
 */
fun fmtVolume(kg: Double): String {
    val tenths = Math.round(kg * 10)
    val decimal = tenths % 10
    return fmtInt(tenths / 10) + if (decimal == 0L) "" else "${S.decimal}$decimal"
}

/** Rend la chaîne insécable : les espaces deviennent des espaces insécables. */
private fun String.nb(): String = replace(' ', '\u00A0')

/**
 * Temps écoulé, tel qu'on le lit entre deux séries : « 45 s », « 2 min 05 », « 1 h 12 ».
 * Les secondes tiennent sur deux chiffres pour que le compteur ne change pas de largeur
 * à chaque seconde.
 */
fun fmtElapsed(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    val minutes = seconds / 60
    return when {
        seconds < 60 -> "$seconds s"
        minutes < 60 -> S.f("min_2", minutes, pad2(seconds % 60))
        else -> "${minutes / 60} h ${pad2(minutes % 60)}"
    }
}

fun fmtRest(seconds: Int): String = when {
    seconds <= 0 -> "—"
    seconds < 60 -> "${seconds}s"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> S.f("min_2", seconds / 60, seconds % 60)
}
