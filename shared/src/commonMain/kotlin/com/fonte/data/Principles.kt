package com.fonte.data

import com.fonte.i18n.S

/**
 * Les principes de l'entraînement en force, tels que l'app les applique : chacun a
 * sa fiche (ce qu'il dit, ce que Fonte en fait) et ses références. Les textes vivent
 * dans les fichiers de langue sous `princ_<id>_t` (titre), `_r` (résumé), `_x`
 * (explication) et `_f` (dans Fonte) ; les références ne se traduisent pas.
 */
enum class PrincipleGroup(private val key: String) {
    FONDAMENTAUX("princ_groupe_fondamentaux"),
    ORGANISATION("princ_groupe_organisation"),
    DOSAGE("princ_groupe_dosage"),
    EXECUTION("princ_groupe_execution"),
    HORS_SALLE("princ_groupe_hors_salle");

    val label: String get() = S.t(key)
}

/** Où en est l'app : le principe guide déjà les calculs, en partie, ou pas encore. */
enum class PrincipleStatus(private val key: String) {
    APPLIQUE("princ_statut_applique"),
    PARTIEL("princ_statut_partiel"),
    A_VENIR("princ_statut_a_venir");

    val label: String get() = S.t(key)
}

/**
 * Une source vérifiable. [pmid] mène à la fiche PubMed, [doi] à l'éditeur ; un
 * livre ou un article ancien non indexé n'a ni l'un ni l'autre.
 */
data class Reference(
    val authors: String,
    val year: Int,
    val title: String,
    val source: String,
    val pmid: String? = null,
    val doi: String? = null
) {
    val url: String?
        get() = pmid?.let { "https://pubmed.ncbi.nlm.nih.gov/$it/" } ?: doi?.let { "https://doi.org/$it" }

    /** « Schoenfeld BJ et al. (2017). Titre. J Sports Sci 35(11):1073-1082. » */
    val citation: String get() = "$authors ($year). $title. $source."
}

data class Principle(
    val id: String,
    val group: PrincipleGroup,
    val status: PrincipleStatus,
    val references: List<Reference>
) {
    val title: String get() = S.t("princ_${id}_t")
    val summary: String get() = S.t("princ_${id}_r")
    val body: String get() = S.t("princ_${id}_x")
    val inFonte: String get() = S.t("princ_${id}_f")
}

object Principles {
    private val ZATSIORSKY = Reference(
        "Zatsiorsky VM, Kraemer WJ", 2006, "Science and Practice of Strength Training, 2nd ed.", "Human Kinetics"
    )
    private val KRAEMER_2004 = Reference(
        "Kraemer WJ, Ratamess NA", 2004, "Fundamentals of resistance training: progression and exercise prescription",
        "Med Sci Sports Exerc 36(4):674-688", pmid = "15064596"
    )
    private val ACSM_2009 = Reference(
        "American College of Sports Medicine", 2009,
        "Position stand. Progression models in resistance training for healthy adults",
        "Med Sci Sports Exerc 41(3):687-708", pmid = "19204579"
    )
    private val RHEA_2003 = Reference(
        "Rhea MR et al.", 2003, "A meta-analysis to determine the dose response for strength development",
        "Med Sci Sports Exerc 35(3):456-464", pmid = "12618576"
    )

    val ALL: List<Principle> = listOf(
        Principle(
            "specificite", PrincipleGroup.FONDAMENTAUX, PrincipleStatus.APPLIQUE, listOf(
                Reference("Sale D, MacDougall D", 1981, "Specificity in strength training: a review for the coach and athlete",
                    "Can J Appl Sport Sci 6(2):87-92", pmid = "7016357"),
                Reference("Morrissey MC et al.", 1995, "Resistance training modes: specificity and effectiveness",
                    "Med Sci Sports Exerc 27(5):648-660", pmid = "7674868")
            )
        ),
        Principle(
            "surcharge", PrincipleGroup.FONDAMENTAUX, PrincipleStatus.APPLIQUE, listOf(
                Reference("DeLorme TL", 1945, "Restoration of muscle power by heavy-resistance exercises",
                    "J Bone Joint Surg 27(4):645-667"),
                KRAEMER_2004,
                ACSM_2009
            )
        ),
        Principle(
            "recuperation", PrincipleGroup.FONDAMENTAUX, PrincipleStatus.PARTIEL, listOf(
                Reference("Bishop PA et al.", 2008, "Recovery from training: a brief review",
                    "J Strength Cond Res 22(3):1015-1024", pmid = "18438210"),
                Reference("Pritchard HJ et al.", 2018, "Short-term training cessation as a method of tapering to improve maximal strength",
                    "J Strength Cond Res 32(2):458-465", pmid = "29369954"),
                ZATSIORSKY
            )
        ),
        Principle(
            "individualisation", PrincipleGroup.FONDAMENTAUX, PrincipleStatus.APPLIQUE, listOf(
                Reference("Hubal MJ et al.", 2005, "Variability in muscle size and strength gain after unilateral resistance training",
                    "Med Sci Sports Exerc 37(6):964-972", pmid = "15947721"),
                Reference("Mann TN et al.", 2014,
                    "High responders and low responders: factors associated with individual variation in response to standardized training",
                    "Sports Med 44(8):1113-1124", pmid = "24807838")
            )
        ),
        Principle(
            "reversibilite", PrincipleGroup.FONDAMENTAUX, PrincipleStatus.APPLIQUE, listOf(
                Reference("Mujika I, Padilla S", 2000,
                    "Detraining: loss of training-induced physiological and performance adaptations. Part I",
                    "Sports Med 30(2):79-87", pmid = "10966148"),
                Reference("Bosquet L et al.", 2013, "Effect of training cessation on muscular performance: a meta-analysis",
                    "Scand J Med Sci Sports 23(3):e140-e149", pmid = "23347054"),
                Reference("Staron RS et al.", 1991,
                    "Strength and skeletal muscle adaptations in heavy-resistance-trained women after detraining and retraining",
                    "J Appl Physiol 70(2):631-640", pmid = "1827108")
            )
        ),
        Principle(
            "periodisation", PrincipleGroup.ORGANISATION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Issurin VB", 2010, "New horizons for the methodology and physiology of training periodization",
                    "Sports Med 40(3):189-206", pmid = "20199119"),
                Reference("Rhea MR et al.", 2002,
                    "A comparison of linear and daily undulating periodized programs with equated volume and intensity for strength",
                    "J Strength Cond Res 16(2):250-255", pmid = "11991778"),
                Reference("Williams TD et al.", 2017,
                    "Comparison of periodized and non-periodized resistance training on maximal strength: a meta-analysis",
                    "Sports Med 47(10):2083-2100", pmid = "28497285")
            )
        ),
        Principle(
            "variation", PrincipleGroup.ORGANISATION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Fonseca RM et al.", 2014, "Changes in exercises are more effective than in loading schemes to improve muscle strength",
                    "J Strength Cond Res 28(11):3085-3092", pmid = "24832974"),
                KRAEMER_2004
            )
        ),
        Principle(
            "decharge", PrincipleGroup.ORGANISATION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Bell L et al.", 2023,
                    "Integrating deloading into strength and physique sports training programmes: an international Delphi consensus approach",
                    "Sports Med Open 9(1):87", pmid = "37730925"),
                Reference("Coleman M et al.", 2024,
                    "Gaining more from doing less? The effects of a one-week deload period during supervised resistance training on muscular adaptations",
                    "PeerJ 12:e16777", pmid = "38274324")
            )
        ),
        Principle(
            "affutage", PrincipleGroup.ORGANISATION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Bosquet L et al.", 2007, "Effects of tapering on performance: a meta-analysis",
                    "Med Sci Sports Exerc 39(8):1358-1365", pmid = "17762369"),
                Reference("Travis SK et al.", 2020, "Tapering and peaking maximal strength for powerlifting performance: a review",
                    "Sports (Basel) 8(9):125", pmid = "32917000")
            )
        ),
        Principle(
            "volume", PrincipleGroup.DOSAGE, PrincipleStatus.APPLIQUE, listOf(
                Reference("Schoenfeld BJ et al.", 2017,
                    "Dose-response relationship between weekly resistance training volume and increases in muscle mass: a systematic review and meta-analysis",
                    "J Sports Sci 35(11):1073-1082", pmid = "27433992"),
                Reference("Baz-Valle E et al.", 2022,
                    "A systematic review of the effects of different resistance training volumes on muscle hypertrophy",
                    "J Hum Kinet 81:199-210", pmid = "35291645"),
                RHEA_2003
            )
        ),
        Principle(
            "echec", PrincipleGroup.DOSAGE, PrincipleStatus.APPLIQUE, listOf(
                Reference("Zourdos MC et al.", 2016,
                    "Novel resistance training-specific rating of perceived exertion scale measuring repetitions in reserve",
                    "J Strength Cond Res 30(1):267-275", pmid = "26049792"),
                Reference("Refalo MC et al.", 2023,
                    "Influence of resistance training proximity-to-failure on skeletal muscle hypertrophy: a systematic review with meta-analysis",
                    "Sports Med 53(3):649-665", pmid = "36334240")
            )
        ),
        Principle(
            "frequence", PrincipleGroup.DOSAGE, PrincipleStatus.APPLIQUE, listOf(
                Reference("Schoenfeld BJ et al.", 2016,
                    "Effects of resistance training frequency on measures of muscle hypertrophy: a systematic review and meta-analysis",
                    "Sports Med 46(11):1689-1697", pmid = "27102172"),
                Reference("Grgic J et al.", 2018,
                    "Effect of resistance training frequency on gains in muscular strength: a systematic review and meta-analysis",
                    "Sports Med 48(5):1207-1220", pmid = "29470825")
            )
        ),
        Principle(
            "rendements", PrincipleGroup.DOSAGE, PrincipleStatus.APPLIQUE, listOf(
                Reference("Ahtiainen JP et al.", 2003,
                    "Muscle hypertrophy, hormonal adaptations and strength development during strength training in strength-trained and untrained men",
                    "Eur J Appl Physiol 89(6):555-563", pmid = "12734759"),
                RHEA_2003
            )
        ),
        Principle(
            "technique", PrincipleGroup.EXECUTION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Schoenfeld BJ, Grgic J", 2020,
                    "Effects of range of motion on muscle development during resistance training interventions: a systematic review",
                    "SAGE Open Med 8:2050312120901559", pmid = "32030125"),
                Reference("Bloomquist K et al.", 2013, "Effect of range of motion in heavy load squatting on muscle and tendon adaptations",
                    "Eur J Appl Physiol 113(8):2133-2142", pmid = "23604798")
            )
        ),
        Principle(
            "attention", PrincipleGroup.EXECUTION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Schoenfeld BJ et al.", 2018, "Differential effects of attentional focus strategies during long-term resistance training",
                    "Eur J Sport Sci 18(5):705-712", pmid = "29533715"),
                Reference("Schoenfeld BJ et al.", 2015,
                    "Effect of repetition duration during resistance training on muscle hypertrophy: a systematic review and meta-analysis",
                    "Sports Med 45(4):577-585", pmid = "25601394")
            )
        ),
        Principle(
            "points_faibles", PrincipleGroup.EXECUTION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Kompf J, Arandjelović O", 2016, "Understanding and overcoming the sticking point in resistance exercise",
                    "Sports Med 46(6):751-762", pmid = "26758462"),
                ZATSIORSKY
            )
        ),
        Principle(
            "echauffement", PrincipleGroup.EXECUTION, PrincipleStatus.APPLIQUE, listOf(
                Reference("Fradkin AJ et al.", 2010, "Effects of warming-up on physical performance: a systematic review with meta-analysis",
                    "J Strength Cond Res 24(1):140-148", pmid = "19996770"),
                Reference("McGowan CJ et al.", 2015, "Warm-up strategies for sport and exercise: mechanisms and applications",
                    "Sports Med 45(11):1523-1546", pmid = "26400696")
            )
        ),
        Principle(
            "sommeil", PrincipleGroup.HORS_SALLE, PrincipleStatus.A_VENIR, listOf(
                Reference("Knowles OE et al.", 2018, "Inadequate sleep and muscle strength: implications for resistance training",
                    "J Sci Med Sport 21(9):959-968", pmid = "29422383"),
                Reference("Dattilo M et al.", 2011,
                    "Sleep and muscle recovery: endocrinological and molecular basis for a new and promising hypothesis",
                    "Med Hypotheses 77(2):220-222", pmid = "21550729")
            )
        ),
        Principle(
            "proteines", PrincipleGroup.HORS_SALLE, PrincipleStatus.APPLIQUE, listOf(
                Reference("Morton RW et al.", 2018,
                    "A systematic review, meta-analysis and meta-regression of the effect of protein supplementation on resistance training-induced gains in muscle mass and strength in healthy adults",
                    "Br J Sports Med 52(6):376-384", pmid = "28698222"),
                Reference("Jäger R et al.", 2017, "International Society of Sports Nutrition position stand: protein and exercise",
                    "J Int Soc Sports Nutr 14:20", pmid = "28642676")
            )
        ),
        Principle(
            "energie", PrincipleGroup.HORS_SALLE, PrincipleStatus.APPLIQUE, listOf(
                Reference("Helms ER et al.", 2014,
                    "Evidence-based recommendations for natural bodybuilding contest preparation: nutrition and supplementation",
                    "J Int Soc Sports Nutr 11:20", pmid = "24864135"),
                Reference("Iraki J et al.", 2019, "Nutrition recommendations for bodybuilders in the off-season: a narrative review",
                    "Sports (Basel) 7(7):154", pmid = "31247944")
            )
        ),
        Principle(
            "stress", PrincipleGroup.HORS_SALLE, PrincipleStatus.A_VENIR, listOf(
                Reference("Bartholomew JB et al.", 2008, "Strength gains after resistance training: the effect of stressful, negative life events",
                    "J Strength Cond Res 22(4):1215-1221", pmid = "18545186")
            )
        ),
        Principle(
            "regularite", PrincipleGroup.HORS_SALLE, PrincipleStatus.APPLIQUE, listOf(
                Reference("Lally P et al.", 2010, "How are habits formed: modelling habit formation in the real world",
                    "Eur J Soc Psychol 40(6):998-1009", doi = "10.1002/ejsp.674")
            )
        )
    )

    fun byId(id: String): Principle? = ALL.firstOrNull { it.id == id }
}
