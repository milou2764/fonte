package com.fonte.data

import kotlinx.datetime.LocalDate

/**
 * La maintenance telle que les données la montrent : ce qu'on a mangé, corrigé par
 * ce que la balance a fait. Aucune formule ne bat ça une fois qu'il y a assez de jours.
 */
data class Observation(
    val days: Int,
    val loggedDays: Int,
    val avgIntake: Int,
    val weighIns: Int,
    /** Pente des pesées, en kg par semaine (signée). */
    val trendKgPerWeek: Double,
    val maintenance: Int,
    val reliable: Boolean,
    /** Pourquoi on ne s'y fie pas encore, ou null. */
    val caveat: String?
)

/** Bilan d'une période sous objectif : la balance suit-elle la vitesse visée ? */
data class Checkin(
    val days: Int,
    val weighIns: Int,
    val expectedKgPerWeek: Double,
    val actualKgPerWeek: Double,
    /** Correction proposée sur la cible, en kcal/jour ; 0 = on ne touche à rien. */
    val suggestedDelta: Int,
    val newTarget: Int,
    val message: String
) {
    val adjust: Boolean get() = suggestedDelta != 0
}

/** Le poids visé, ce qu'il reste à faire, et la date d'arrivée si la cible est tenue. */
data class GoalWeightArrival(val goalKg: Double, val currentKg: Double, val weeks: Int, val date: kotlinx.datetime.LocalDate) {
    val remainingKg: Double get() = Math.round((goalKg - currentKg) * 10) / 10.0

    /** « 76 kg vers le 23 octobre 2026 (−3,1 kg) » */
    val label: String
        get() = "${fmtWeight(goalKg)} kg vers le ${date.formatFr("d MMMM yyyy")} " +
            "(${if (remainingKg > 0) "+" else ""}${fmtWeight(remainingKg)} kg)"
}

/** Ce qui alimente la maintenance : la formule, ou l'observation quand elle est fiable. */
enum class MaintenanceMode(val label: String) { FORMULE("Formule"), OBSERVEE("Observée") }

/**
 * Niveau d'activité HORS entraînement. Les facteurs classiques (FAO/OMS/UNU 2001)
 * incluent le sport ; comme les séances sont comptées à part depuis les séries
 * enregistrées, ces facteurs sont volontairement plus bas pour ne rien compter deux fois.
 */
enum class ActivityLevel(val label: String, val detail: String, val factor: Double) {
    ASSIS("Assis", "Bureau, voiture, peu de marche", 1.2),
    DEBOUT("Debout", "Debout ou en marche une bonne partie de la journée", 1.4),
    PHYSIQUE("Physique", "Port de charges, chantier, livraison", 1.6)
}

enum class MassGoal(val label: String) {
    PERDRE("Perdre du poids"),
    MAINTENIR("Maintenir"),
    PRENDRE("Prendre du poids")
}

/**
 * Vitesses de perte et de prise, en % du poids de corps par semaine.
 *
 * Perte : 0,5 à 1 % par semaine préserve le muscle (Helms, Aragon et Fitschen 2014) ;
 * Garthe et al. 2011 ont mesuré qu'une perte lente (0,7 %) garde mieux la masse maigre
 * qu'une perte rapide (1,4 %). Prise : 0,25 à 0,5 % par semaine pour un pratiquant
 * intermédiaire, davantage chez le débutant (Iraki et al. 2019).
 */
enum class RatePreset(val goal: MassGoal, val label: String, val pctPerWeek: Double, val note: String?) {
    PERTE_LENTE(MassGoal.PERDRE, "Lente", -0.5, "Préserve au mieux muscle et force"),
    PERTE_MODEREE(MassGoal.PERDRE, "Modérée", -0.75, null),
    PERTE_RAPIDE(MassGoal.PERDRE, "Rapide", -1.0, "Risque de perte de muscle ; incompatible avec un objectif de force"),
    PRISE_LENTE(MassGoal.PRENDRE, "Lente", 0.25, "Prise de gras minimale"),
    PRISE_MODEREE(MassGoal.PRENDRE, "Modérée", 0.5, null),
    PRISE_RAPIDE(MassGoal.PRENDRE, "Rapide", 1.0, "Une bonne part sera du gras, sauf chez un débutant");

    companion object {
        fun forGoal(goal: MassGoal): List<RatePreset> = entries.filter { it.goal == goal }
    }
}

/** Ce qu'il faut manger par jour pour tenir la cible. */
data class Macros(val calories: Int, val protein: Double, val fat: Double, val carbs: Double) {
    /** Part de chaque macro dans les calories, en % (4-4-9 kcal/g). */
    val proteinPct: Int get() = pct(protein * 4)
    val fatPct: Int get() = pct(fat * 9)
    val carbsPct: Int get() = pct(carbs * 4)
    private fun pct(kcal: Double): Int = if (calories <= 0) 0 else Math.round(kcal / calories * 100).toInt()
}

/**
 * Répartitions des calories entre protéines, lipides et glucides, chacune adossée à
 * une étude. Les pourcentages sont un point de départ : les planchers en g/kg
 * (protéines, lipides) s'appliquent toujours, et les glucides absorbent le reste.
 */
enum class MacroSplit(
    val label: String,
    val proteinPct: Int,
    val fatPct: Int,
    val carbsPct: Int,
    /** L'objectif pour lequel elle est recommandée d'office ; null = alternative. */
    val recommendedFor: MassGoal?,
    val rationale: String,
    val source: String
) {
    EQUILIBREE(
        "Équilibrée", 25, 30, 45, MassGoal.MAINTENIR,
        "Dans les fourchettes de référence : protéines 10–35 %, lipides 20–35 %, glucides 45–65 %.",
        "IOM « Dietary Reference Intakes », 2005 (AMDR) ; Thomas et al., position ACSM / AND / DC, 2016."
    ),
    PERFORMANCE(
        "Performance", 25, 20, 55, MassGoal.PRENDRE,
        "Glucides en tête (4 à 7 g/kg) pour tenir le volume d'entraînement et prendre du muscle.",
        "Kerksick et al., position ISSN « Diet and body composition », 2017 ; Slater & Phillips, J Sports Sci, 2011."
    ),
    PROTEINEE(
        "Riche en protéines", 35, 30, 35, MassGoal.PERDRE,
        "En déficit, plus de protéines préserve le muscle et coupe la faim : 2,4 g/kg contre 1,2 a donné plus de masse maigre et plus de perte de gras.",
        "Longland et al., Am J Clin Nutr, 2016 ; Helms, Aragon & Fitschen, JISSN, 2014."
    ),
    PAUVRE_EN_GLUCIDES(
        "Pauvre en glucides", 30, 50, 20, null,
        "À calories et protéines égales, la perte de gras est la même qu'avec moins de lipides ; " +
            "mais les efforts intenses peuvent en souffrir.",
        "Hall & Guo, Gastroenterology, 2017 (méta-analyse) ; Gardner et al., JAMA, 2018 (DIETFITS) ; Burke et al., J Physiol, 2017."
    );

    companion object {
        fun recommendedFor(goal: MassGoal): MacroSplit = entries.first { it.recommendedFor == goal }
    }
}

/**
 * Le calcul complet, avec chaque étape visible pour que l'écran puisse l'expliquer.
 */
data class EnergyEstimate(
    val bmr: Int,
    /** « Mifflin-St Jeor » ou « Katch-McArdle ». */
    val bmrMethod: String,
    val activity: ActivityLevel,
    /** Métabolisme × facteur d'activité hors sport. */
    val baseKcal: Int,
    val trainingMinutesPerWeek: Int,
    /** Coût moyen des séances, ramené par jour. */
    val trainingKcalPerDay: Int,
    val maintenance: Int,
    /** Écart demandé (négatif en déficit), avant garde-fou. */
    val requestedDelta: Int,
    val target: Int,
    /** Vrai si la cible a été remontée au plancher. */
    val floored: Boolean,
    val macros: Macros,
    /** Variation de poids attendue, en kg par semaine (signée). */
    val expectedKgPerWeek: Double,
    /** Semaines pour atteindre le poids visé, si c'est cohérent avec la cible. */
    val weeksToGoal: Int?
) {
    val delta: Int get() = target - maintenance
    val deficit: Boolean get() = target < maintenance
    val proteinPerKg: Double get() = if (weightKg > 0) macros.protein / weightKg else 0.0
    internal var weightKg: Double = 0.0
}

object Nutrition {

    /** Énergie d'un kilo de tissu adipeux, règle de Wishnofsky (1958) : simple, standard, imparfaite. */
    const val KCAL_PER_KG = 7700.0

    /**
     * Musculation dans le Compendium of Physical Activities (Ainsworth et al. 2011) :
     * 3,5 MET pour un travail modéré, 6 pour un travail intense. On prend le milieu.
     */
    const val TRAINING_MET = 5.0

    /** Sans séance enregistrée : trois séances d'une heure par semaine. */
    const val DEFAULT_TRAINING_MINUTES_PER_WEEK = 180

    /** Un déficit ne descend jamais sous 75 % de la maintenance, ni sous le métabolisme de base. */
    const val MIN_TARGET_FRACTION = 0.75

    /** Fenêtre d'observation de la maintenance. */
    const val OBSERVATION_DAYS = 21

    /** Fenêtre du bilan. */
    const val CHECKIN_DAYS = 14

    /** Un ajustement ne bouge jamais la cible de plus de 150 kcal d'un coup. */
    const val MAX_ADJUSTMENT = 150

    /** Sous 50 kcal d'écart, on ne touche à rien : c'est du bruit. */
    const val MIN_ADJUSTMENT = 50

    /**
     * Mifflin-St Jeor (1990), la formule la plus juste pour la population générale
     * (Frankenfield et al. 2005). Sexe non renseigné : moyenne des deux constantes.
     */
    fun bmrMifflin(weightKg: Double, heightCm: Double, age: Int, sex: Sex?): Double =
        10.0 * weightKg + 6.25 * heightCm - 5.0 * age + when (sex) {
            Sex.HOMME -> 5.0
            Sex.FEMME -> -161.0
            else -> -78.0
        }

    /** Katch-McArdle : depuis la masse maigre, plus juste chez quelqu'un de musclé. */
    fun bmrKatchMcArdle(weightKg: Double, bodyFatPct: Double): Double =
        370.0 + 21.6 * weightKg * (1 - bodyFatPct / 100.0)

    /** kcal d'une séance : MET × 3,5 × kg ÷ 200 par minute. */
    fun trainingKcal(weightKg: Double, minutes: Int, met: Double = TRAINING_MET): Double =
        met * 3.5 * weightKg / 200.0 * minutes

    /** kcal/jour correspondant à une variation de [pctPerWeek] % du poids par semaine. */
    fun dailyDelta(weightKg: Double, pctPerWeek: Double): Double =
        weightKg * pctPerWeek / 100.0 * KCAL_PER_KG / 7.0

    /**
     * Protéines : 1,6 à 2,2 g/kg (Morton et al. 2018, seuil de bénéfice à 1,6) ; en
     * déficit on vise le haut de la fourchette pour garder le muscle (Helms 2014).
     */
    fun proteinPerKg(deficit: Boolean): Double = if (deficit) 2.2 else 1.8

    /**
     * Lipides à 25 % des calories, sans descendre sous 0,6 g/kg (fonction hormonale) ;
     * glucides pour le reste — c'est le carburant de l'entraînement.
     */
    fun macros(calories: Int, weightKg: Double, deficit: Boolean): Macros {
        val protein = round1(weightKg * proteinPerKg(deficit))
        val fat = round1(maxOf(calories * 0.25 / 9.0, 0.6 * weightKg))
        val carbs = round1(((calories - protein * 4 - fat * 9) / 4.0).coerceAtLeast(0.0))
        return Macros(calories, protein, fat, carbs)
    }

    /**
     * Les macros d'une répartition à une cible donnée. Les planchers priment sur les
     * pourcentages : protéines à au moins 1,8 g/kg (2,2 en déficit), lipides à au
     * moins 0,6 g/kg ; ce qui est pris en plus est retiré aux glucides.
     */
    fun macrosFor(split: MacroSplit, calories: Int, weightKg: Double, deficit: Boolean): Macros {
        val protein = round1(maxOf(calories * split.proteinPct / 100.0 / 4.0, weightKg * proteinPerKg(deficit)))
        val fat = round1(maxOf(calories * split.fatPct / 100.0 / 9.0, 0.6 * weightKg))
        val carbs = round1(((calories - protein * 4 - fat * 9) / 4.0).coerceAtLeast(0.0))
        return Macros(calories, protein, fat, carbs)
    }

    fun estimate(
        weightKg: Double,
        heightCm: Double,
        age: Int,
        sex: Sex?,
        bodyFatPct: Double?,
        activity: ActivityLevel,
        trainingMinutesPerWeek: Int,
        /** Vitesse voulue en % du poids par semaine ; 0 = maintien. */
        pctPerWeek: Double,
        /** Écart libre en kcal/jour ; prime sur [pctPerWeek] quand il est donné. */
        customDelta: Int?,
        goalWeightKg: Double?,
        /** Maintenance observée à utiliser à la place de la formule, si donnée. */
        maintenanceOverride: Int? = null
    ): EnergyEstimate {
        val (bmrRaw, method) =
            if (bodyFatPct != null && bodyFatPct > 0) bmrKatchMcArdle(weightKg, bodyFatPct) to "Katch-McArdle"
            else bmrMifflin(weightKg, heightCm, age, sex) to "Mifflin-St Jeor"
        val bmr = Math.round(bmrRaw).toInt()
        val base = Math.round(bmrRaw * activity.factor).toInt()
        val training = Math.round(trainingKcal(weightKg, trainingMinutesPerWeek) / 7.0).toInt()
        val maintenance = maintenanceOverride ?: (base + training)

        val requested = customDelta ?: Math.round(dailyDelta(weightKg, pctPerWeek)).toInt()
        val floor = maxOf(bmr, Math.round(maintenance * MIN_TARGET_FRACTION).toInt())
        val raw = maintenance + requested
        val floored = raw < floor
        val target = if (floored) floor else raw

        val kgPerWeek = (target - maintenance) * 7.0 / KCAL_PER_KG
        val weeks = goalWeightKg
            ?.takeIf { it > 0 && kgPerWeek != 0.0 && Math.signum(it - weightKg) == Math.signum(kgPerWeek) }
            ?.let { Math.ceil(Math.abs(it - weightKg) / Math.abs(kgPerWeek)).toInt() }

        return EnergyEstimate(
            bmr = bmr,
            bmrMethod = method,
            activity = activity,
            baseKcal = base,
            trainingMinutesPerWeek = trainingMinutesPerWeek,
            trainingKcalPerDay = training,
            maintenance = maintenance,
            requestedDelta = requested,
            target = target,
            floored = floored,
            macros = macros(target, weightKg, target < maintenance),
            expectedKgPerWeek = Math.round(kgPerWeek * 100) / 100.0,
            weeksToGoal = weeks
        ).also { it.weightKg = weightKg }
    }

    /**
     * Pente des pesées par moindres carrés, en kg par jour. Une pesée isolée ne dit
     * rien ; il en faut au moins trois, étalées sur au moins une semaine.
     */
    fun trendKgPerDay(weights: List<Pair<LocalDate, Double>>): Double? {
        if (weights.size < 3) return null
        val xs = weights.map { it.first.toEpochDay().toDouble() }
        if (xs.max() - xs.min() < 7) return null
        val ys = weights.map { it.second }
        val mx = xs.average()
        val my = ys.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        if (sxx == 0.0) return null
        val sxy = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) }
        return sxy / sxx
    }

    /**
     * Maintenance observée = apport moyen − (variation de poids × 7 700 kcal) par jour.
     * Fiable à partir de 10 jours de plats couvrant 60 % de la fenêtre, et 4 pesées
     * sur au moins 10 jours ; en dessous, on l'affiche mais on ne s'en sert pas.
     */
    fun observe(
        intakeByDay: Map<LocalDate, Double>,
        weights: List<Pair<LocalDate, Double>>,
        from: LocalDate,
        to: LocalDate
    ): Observation? {
        val days = (to.toEpochDay() - from.toEpochDay() + 1).toInt().coerceAtLeast(1)
        val logged = intakeByDay.filterKeys { !it.isBefore(from) && !it.isAfter(to) }
        val inWindow = weights.filter { !it.first.isBefore(from) && !it.first.isAfter(to) }.sortedBy { it.first }
        if (logged.isEmpty() || inWindow.isEmpty()) return null

        val avgIntake = Math.round(logged.values.average()).toInt()
        val slope = trendKgPerDay(inWindow)
        val trendPerWeek = slope?.let { Math.round(it * 7 * 100) / 100.0 } ?: 0.0
        val maintenance = slope?.let { Math.round(avgIntake - it * KCAL_PER_KG).toInt() } ?: avgIntake

        val span = if (inWindow.size >= 2) inWindow.last().first.toEpochDay() - inWindow.first().first.toEpochDay() else 0
        val caveat = when {
            logged.size < 10 -> "il faut au moins 10 jours de plats enregistrés (${logged.size} pour l'instant)"
            logged.size < days * 0.6 -> "trop de jours sans plats : ${logged.size} sur $days renseignés"
            slope == null || inWindow.size < 4 || span < 10 -> "il faut au moins 4 pesées étalées sur 10 jours (${inWindow.size} pour l'instant)"
            maintenance !in 1000..6000 -> "le résultat n'est pas plausible : des jours de plats sont sûrement incomplets"
            else -> null
        }
        return Observation(
            days = days,
            loggedDays = logged.size,
            avgIntake = avgIntake,
            weighIns = inWindow.size,
            trendKgPerWeek = trendPerWeek,
            maintenance = maintenance,
            reliable = caveat == null,
            caveat = caveat
        )
    }

    /**
     * Bilan : si la balance ne suit pas la vitesse visée, on corrige la cible de
     * l'écart énergétique constaté, borné à ±150 kcal par bilan pour ne pas courir
     * après le bruit des pesées.
     */
    fun checkin(
        weights: List<Pair<LocalDate, Double>>,
        expectedKgPerWeek: Double,
        currentTarget: Int,
        from: LocalDate,
        to: LocalDate
    ): Checkin? {
        val inWindow = weights.filter { !it.first.isBefore(from) && !it.first.isAfter(to) }.sortedBy { it.first }
        val days = (to.toEpochDay() - from.toEpochDay() + 1).toInt()
        val slope = trendKgPerDay(inWindow)
            ?: return Checkin(
                days, inWindow.size, expectedKgPerWeek, 0.0, 0, currentTarget,
                "Pas assez de pesées sur $days jours pour juger : pèse-toi au moins trois fois, étalées sur la semaine."
            )
        val actual = Math.round(slope * 7 * 100) / 100.0
        val gapKcal = (expectedKgPerWeek - actual) * KCAL_PER_KG / 7.0
        val rounded = (Math.round(gapKcal / 10.0) * 10).toInt().coerceIn(-MAX_ADJUSTMENT, MAX_ADJUSTMENT)
        val delta = if (Math.abs(rounded) < MIN_ADJUSTMENT) 0 else rounded
        val message = when {
            delta == 0 -> "La balance suit la vitesse visée : on ne touche à rien."
            delta < 0 -> "Le poids bouge moins vite que prévu : ${Math.abs(delta)} kcal de moins par jour."
            else -> "Le poids bouge plus vite que prévu : $delta kcal de plus par jour."
        }
        return Checkin(days, inWindow.size, expectedKgPerWeek, actual, delta, currentTarget + delta, message)
    }

    /** Date d'arrivée au poids visé, pour parler en jours plutôt qu'en semaines. */
    fun arrival(weeks: Int, from: LocalDate = today()): LocalDate = from.plusWeeks(weeks.toLong())

    private fun round1(v: Double): Double = Math.round(v * 10.0) / 10.0

    /** Les références, telles qu'affichées dans l'app. */
    val SOURCES: List<String> = listOf(
        "Mifflin MD et al. « A new predictive equation for resting energy expenditure in healthy individuals », Am J Clin Nutr, 1990.",
        "Frankenfield D et al. « Comparison of predictive equations for resting metabolic rate », J Am Diet Assoc, 2005 : Mifflin-St Jeor est la plus fiable en population générale.",
        "Katch F, McArdle W. « Nutrition, Weight Control and Exercise », 1983 : métabolisme depuis la masse maigre.",
        "FAO/OMS/UNU « Human energy requirements », 2001 : facteurs d'activité physique.",
        "Ainsworth BE et al. « 2011 Compendium of Physical Activities », Med Sci Sports Exerc : 3,5 à 6 MET pour la musculation.",
        "Wishnofsky M. « Caloric equivalents of gained or lost weight », Am J Clin Nutr, 1958 : 7 700 kcal par kilo.",
        "Helms ER, Aragon AA, Fitschen PJ. « Evidence-based recommendations for natural bodybuilding contest preparation », JISSN, 2014 : perte de 0,5 à 1 % du poids par semaine, protéines 2,3 à 3,1 g/kg de masse maigre en déficit.",
        "Garthe I et al. « Effect of two different weight-loss rates on body composition and strength… », IJSNEM, 2011 : la perte lente préserve mieux la masse maigre.",
        "Iraki J et al. « Nutrition recommendations for bodybuilders in the off-season », Sports, 2019 : surplus de 10 à 20 %, prise de 0,25 à 0,5 % par semaine.",
        "Morton RW et al. « A systematic review, meta-analysis and meta-regression of the effect of protein supplementation… », Br J Sports Med, 2018 : 1,6 g/kg, jusqu'à 2,2.",
        "Hall KD et al. « Quantification of the effect of energy imbalance on bodyweight », Lancet, 2011 : la maintenance observée (apport − variation de poids × énergie du tissu) vaut mieux que toute formule après quelques semaines de données.",
        "Institute of Medicine « Dietary Reference Intakes », 2005 : fourchettes acceptables (AMDR) protéines 10–35 %, lipides 20–35 %, glucides 45–65 % des calories.",
        "Kerksick CM et al. « ISSN exercise & sports nutrition review update », JISSN, 2018 et position stand « Diet and body composition », 2017 : glucides 4 à 7 g/kg pour les sports de force.",
        "Longland TM et al. « Higher compared with lower dietary protein during an energy deficit combined with intense exercise promotes greater lean mass gain and fat mass loss », Am J Clin Nutr, 2016.",
        "Hall KD, Guo J. « Obesity energetics: body weight regulation and the effects of diet composition », Gastroenterology, 2017 : à protéines et calories égales, pauvre en glucides et pauvre en lipides font perdre autant de gras.",
        "Gardner CD et al. « Effect of low-fat vs low-carbohydrate diet on 12-month weight loss » (DIETFITS), JAMA, 2018.",
        "Burke LM et al. « Low carbohydrate, high fat diet impairs exercise economy… », J Physiol, 2017 : le pauvre en glucides coûte en efficacité à haute intensité."
    )
}
