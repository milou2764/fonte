package com.fonte.data

import java.time.LocalDate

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
data class Macros(val calories: Int, val protein: Double, val fat: Double, val carbs: Double)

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
        goalWeightKg: Double?
    ): EnergyEstimate {
        val (bmrRaw, method) =
            if (bodyFatPct != null && bodyFatPct > 0) bmrKatchMcArdle(weightKg, bodyFatPct) to "Katch-McArdle"
            else bmrMifflin(weightKg, heightCm, age, sex) to "Mifflin-St Jeor"
        val bmr = Math.round(bmrRaw).toInt()
        val base = Math.round(bmrRaw * activity.factor).toInt()
        val training = Math.round(trainingKcal(weightKg, trainingMinutesPerWeek) / 7.0).toInt()
        val maintenance = base + training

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

    /** Date d'arrivée au poids visé, pour parler en jours plutôt qu'en semaines. */
    fun arrival(weeks: Int, from: LocalDate = LocalDate.now()): LocalDate = from.plusWeeks(weeks.toLong())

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
        "Morton RW et al. « A systematic review, meta-analysis and meta-regression of the effect of protein supplementation… », Br J Sports Med, 2018 : 1,6 g/kg, jusqu'à 2,2."
    )
}
