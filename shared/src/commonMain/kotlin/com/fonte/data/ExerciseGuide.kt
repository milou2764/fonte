package com.fonte.data

import com.fonte.i18n.S

/**
 * Posture de départ dessinée sur la fiche : une silhouette simple, sans prétention
 * anatomique, qui dit d'un coup d'œil de quel mouvement on parle.
 */
enum class Figure {
    BENCH,        // allongé sur un banc, barre au-dessus de la poitrine
    INCLINE,      // idem, banc incliné
    OVERHEAD,     // debout, barre au-dessus de la tête
    DIPS,         // suspendu entre deux barres, bras tendus
    PUSHUP,       // planche face au sol
    PULLUP,       // suspendu à une barre haute
    ROW,          // buste penché, barre tirée vers le ventre
    LAT_PULL,     // assis, barre tirée d'en haut
    SEATED_ROW,   // assis, poignée tirée vers soi
    DEADLIFT,     // debout, barre au sol, dos plat
    SQUAT,        // debout, barre sur les épaules, genoux fléchis
    LEG_PRESS,    // assis, plateau poussé par les pieds
    LUNGE,        // fente avant
    LEG_MACHINE,  // assis sur machine, jambes en extension
    CALF,         // debout sur la pointe des pieds
    HIP_THRUST,   // dos sur un banc, barre sur les hanches
    CURL,         // debout, barre aux mains, coudes au corps
    CABLE_DOWN,   // debout, poulie haute poussée vers le bas
    SKULL,        // allongé, barre au-dessus du front
    LATERAL,      // debout, bras écartés
    PLANK,        // gainage
    CRUNCH,       // allongé, buste relevé
    LEG_RAISE,    // allongé, jambes levées
    GENERIC       // haltère seul
}

/**
 * Fiche d'un exercice : ce qu'il travaille, comment on le fait, ce qu'on rate
 * souvent. Les fiches ne sont écrites que pour le catalogue de départ ; un
 * exercice créé par l'usager n'en a pas, et l'app le dit sans faire semblant.
 */
data class ExerciseGuide(
    val figure: Figure,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
    val steps: List<String>,
    val mistakes: List<String>
) {
    val musclesLabel: String
        get() = primary.joinToString(", ") { it.label } +
            (if (secondary.isNotEmpty()) S.t("secondaires_2") + secondary.joinToString(", ") { it.label.lowercase() } else "")
}

object ExerciseGuides {

    /** La fiche d'un exercice du catalogue, par sa clé ; aucune pour un exercice de l'usager. */
    fun forKey(key: String?): ExerciseGuide? = key?.let { GUIDES[it] }

    /**
     * Recherche YouTube ciblée sur le mouvement. Un lien vers une vidéo précise
     * finirait par casser ou vieillir ; une recherche « nom + technique » renvoie
     * toujours une démonstration à jour, dans l'app YouTube si elle est là.
     */
    fun videoSearchUrl(exerciseName: String): String {
        val clean = exerciseName.substringBefore(" (").trim()
        return "https://www.youtube.com/results?search_query=" + encode(S.f("technique_musculation", clean))
    }

    private fun encode(text: String): String = buildString {
        for (byte in text.encodeToByteArray()) {
            val c = byte.toInt() and 0xFF
            val ch = c.toChar()
            if (ch.isLetterOrDigit() && c < 128 || ch == '-' || ch == '_' || ch == '.') append(ch)
            else if (ch == ' ') append('+')
            else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
        }
    }

    private val GUIDES: Map<String, ExerciseGuide> = listOf(
        Catalogue.BENCH_PRESS to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES),
            listOf(
                S.t("allonge_pieds_au_sol_omoplates_serrees"),
                S.t("prise_un_peu_plus_large_que"),
                S.t("descends_la_barre_sous_controle_jusqu"),
                S.t("pousse_en_expirant_la_barre_remonte")
            ),
            listOf(S.t("coudes_ecartes_a_90_epaules_exposees"), S.t("rebond_sur_la_poitrine"), S.t("fesses_qui_decollent_du_banc"))
        ),
        Catalogue.PAUSED_BENCH_PRESS to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES),
            listOf(
                S.t("meme_installation_qu_au_developpe_couche"),
                S.t("descends_la_barre_sous_controle_jusqu_2"),
                S.t("pousse_depuis_l_arret_complet_sans"),
                S.t("garde_les_fesses_au_banc_et")
            ),
            listOf(S.t("barre_qui_s_enfonce_dans_la"), S.t("pause_raccourcie_sur_les_dernieres_reps"), S.t("rebond_apres_la_pause"))
        ),
        Catalogue.CLOSE_GRIP_BENCH_PRESS to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.TRICEPS), listOf(Muscle.PECTORAUX, Muscle.EPAULES),
            listOf(
                S.t("installation_du_developpe_couche_omoplates_serrees"),
                S.t("prise_a_la_largeur_des_epaules"),
                S.t("descends_la_barre_vers_le_bas"),
                S.t("pousse_en_verrouillant_franchement_les_coudes")
            ),
            listOf(S.t("prise_trop_serree_poignets_et_coudes"), S.t("coudes_qui_s_ecartent_en_poussant"), S.t("charge_trop_lourde_copiee_du_couche"))
        ),
        Catalogue.INCLINE_BENCH_PRESS to ExerciseGuide(
            Figure.INCLINE, listOf(Muscle.PECTORAUX), listOf(Muscle.EPAULES, Muscle.TRICEPS),
            listOf(
                S.t("banc_incline_a_30_pas_plus"),
                S.t("omoplates_serrees_prise_largeur_epaules_et"),
                S.t("descends_la_barre_vers_le_haut"),
                S.t("pousse_en_gardant_les_coudes_sous")
            ),
            listOf(S.t("banc_trop_redresse"), S.t("barre_descendue_sur_le_cou"))
        ),
        Catalogue.OVERHEAD_PRESS to ExerciseGuide(
            Figure.OVERHEAD, listOf(Muscle.EPAULES), listOf(Muscle.TRICEPS, Muscle.ABDOS),
            listOf(
                S.t("debout_pieds_largeur_de_hanches_fessiers"),
                S.t("barre_au_niveau_des_clavicules_coudes"),
                S.t("pousse_vers_le_haut_en_reculant"),
                S.t("verrouille_les_coudes_en_haut_la")
            ),
            listOf(S.t("cambrure_lombaire_pour_finir_le_mouvement"), S.t("barre_poussee_vers_l_avant_plutot"))
        ),
        Catalogue.DUMBBELL_BENCH_PRESS to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES),
            listOf(
                S.t("allonge_halteres_au_dessus_de_la"),
                S.t("descends_jusqu_a_ce_que_les"),
                S.t("remonte_en_rapprochant_legerement_les_halteres")
            ),
            listOf(S.t("amplitude_coupee_par_peur_de_l"), S.t("halteres_qui_partent_vers_l_exterieur"))
        ),
        Catalogue.CABLE_FLY to ExerciseGuide(
            Figure.GENERIC, listOf(Muscle.PECTORAUX), emptyList(),
            listOf(
                S.t("un_pied_devant_buste_legerement_penche"),
                S.t("ramene_les_mains_devant_toi_en"),
                S.t("contracte_une_seconde_puis_reviens_sans")
            ),
            listOf(S.t("coudes_qui_se_plient_ca_devient"), S.t("charge_trop_lourde_buste_qui_bascule"))
        ),
        Catalogue.DIPS to ExerciseGuide(
            Figure.DIPS, listOf(Muscle.PECTORAUX, Muscle.TRICEPS), listOf(Muscle.EPAULES),
            listOf(
                S.t("suspendu_bras_tendus_epaules_basses_buste"),
                S.t("descends_jusqu_a_ce_que_le"),
                S.t("remonte_en_poussant_sans_balancer_les")
            ),
            listOf(S.t("descente_trop_profonde_epaules"), S.t("epaules_qui_remontent_vers_les_oreilles"))
        ),
        Catalogue.PUSH_UPS to ExerciseGuide(
            Figure.PUSHUP, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES, Muscle.ABDOS),
            listOf(
                S.t("mains_un_peu_plus_larges_que"),
                S.t("descends_jusqu_a_froler_le_sol"),
                S.t("pousse_en_gardant_le_gainage_le")
            ),
            listOf(S.t("bassin_qui_s_affaisse"), S.t("tete_qui_pique_vers_le_sol"))
        ),
        Catalogue.PULL_UPS to ExerciseGuide(
            Figure.PULLUP, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                S.t("suspendu_prise_pronation_un_peu_plus"),
                S.t("tire_les_coudes_vers_les_hanches"),
                S.t("redescends_sous_controle_jusqu_a_bras")
            ),
            listOf(S.t("balancement_des_jambes"), S.t("amplitude_coupee_en_bas"), S.t("cou_tendu_pour_passer_le_menton"))
        ),
        Catalogue.DEAD_HANG to ExerciseGuide(
            Figure.PULLUP, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(S.t("g_dead_hang_1"), S.t("g_dead_hang_2"), S.t("g_dead_hang_3")),
            listOf(S.t("g_dead_hang_e1"), S.t("g_dead_hang_e2"))
        ),
        Catalogue.PAUSED_PULL_UP to ExerciseGuide(
            Figure.PULLUP, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(S.t("g_paused_pull_1"), S.t("g_paused_pull_2"), S.t("g_paused_pull_3")),
            listOf(S.t("g_paused_pull_e1"), S.t("g_paused_pull_e2"))
        ),
        Catalogue.NEGATIVE_PULL_UP to ExerciseGuide(
            Figure.PULLUP, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(S.t("g_negative_pull_1"), S.t("g_negative_pull_2"), S.t("g_negative_pull_3")),
            listOf(S.t("g_negative_pull_e1"), S.t("g_negative_pull_e2"))
        ),
        Catalogue.FACE_PULL to ExerciseGuide(
            Figure.SEATED_ROW, listOf(Muscle.EPAULES), listOf(Muscle.DOS),
            listOf(S.t("g_face_pull_1"), S.t("g_face_pull_2"), S.t("g_face_pull_3")),
            listOf(S.t("g_face_pull_e1"), S.t("g_face_pull_e2"))
        ),
        Catalogue.PAUSED_SQUAT to ExerciseGuide(
            Figure.SQUAT, listOf(Muscle.QUADRICEPS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS, Muscle.DOS, Muscle.ABDOS),
            listOf(S.t("g_paused_squat_1"), S.t("g_paused_squat_2"), S.t("g_paused_squat_3")),
            listOf(S.t("g_paused_squat_e1"), S.t("g_paused_squat_e2"))
        ),
        Catalogue.PAUSED_DEADLIFT to ExerciseGuide(
            Figure.DEADLIFT, listOf(Muscle.DOS, Muscle.ISCHIOS, Muscle.FESSIERS), listOf(Muscle.QUADRICEPS, Muscle.ABDOS),
            listOf(S.t("g_paused_dl_1"), S.t("g_paused_dl_2"), S.t("g_paused_dl_3")),
            listOf(S.t("g_paused_dl_e1"), S.t("g_paused_dl_e2"))
        ),
        Catalogue.RACK_PULL to ExerciseGuide(
            Figure.DEADLIFT, listOf(Muscle.DOS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS),
            listOf(S.t("g_rack_pull_1"), S.t("g_rack_pull_2"), S.t("g_rack_pull_3")),
            listOf(S.t("g_rack_pull_e1"), S.t("g_rack_pull_e2"))
        ),
        Catalogue.PAUSED_PUSH_UP to ExerciseGuide(
            Figure.PUSHUP, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES, Muscle.ABDOS),
            listOf(S.t("g_paused_pu_1"), S.t("g_paused_pu_2"), S.t("g_paused_pu_3")),
            listOf(S.t("g_paused_pu_e1"), S.t("g_paused_pu_e2"))
        ),
        Catalogue.BARBELL_ROW to ExerciseGuide(
            Figure.ROW, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                S.t("buste_penche_a_45_dos_plat"),
                S.t("tire_la_barre_vers_le_bas"),
                S.t("redescends_en_controlant_le_buste_ne")
            ),
            listOf(S.t("buste_qui_se_redresse_a_chaque"), S.t("dos_rond"))
        ),
        Catalogue.DUMBBELL_ROW to ExerciseGuide(
            Figure.ROW, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                S.t("un_genou_et_une_main_sur"),
                S.t("tire_le_coude_vers_la_hanche"),
                S.t("descends_jusqu_a_l_etirement_complet")
            ),
            listOf(S.t("rotation_du_buste_pour_aider"), S.t("coude_qui_part_sur_le_cote"))
        ),
        Catalogue.LAT_PULLDOWN to ExerciseGuide(
            Figure.LAT_PULL, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                S.t("assis_cuisses_calees_prise_large_buste"),
                S.t("tire_la_barre_vers_le_haut"),
                S.t("remonte_lentement_jusqu_a_l_etirement")
            ),
            listOf(S.t("barre_tiree_derriere_la_nuque"), S.t("buste_qui_s_allonge_en_arriere"))
        ),
        Catalogue.SEATED_ROW to ExerciseGuide(
            Figure.SEATED_ROW, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                S.t("assis_genoux_legerement_flechis_dos_droit"),
                S.t("tire_vers_le_nombril_en_serrant"),
                S.t("reviens_en_laissant_les_omoplates_s")
            ),
            listOf(S.t("buste_qui_bascule_d_avant_en"), S.t("epaules_qui_montent"))
        ),
        Catalogue.DEADLIFT to ExerciseGuide(
            Figure.DEADLIFT, listOf(Muscle.DOS, Muscle.ISCHIOS, Muscle.FESSIERS), listOf(Muscle.QUADRICEPS, Muscle.ABDOS),
            listOf(
                S.t("barre_au_dessus_du_milieu_des"),
                S.t("saisis_la_barre_tibias_au_contact"),
                S.t("pousse_le_sol_avec_les_jambes"),
                S.t("termine_debout_hanches_verrouillees_sans_pencher")
            ),
            listOf(S.t("dos_rond_au_decollage"), S.t("barre_qui_s_eloigne_des_jambes"), S.t("hanches_qui_montent_avant_les_epaules"))
        ),
        Catalogue.ROMANIAN_DEADLIFT to ExerciseGuide(
            Figure.DEADLIFT, listOf(Muscle.ISCHIOS, Muscle.FESSIERS), listOf(Muscle.DOS),
            listOf(
                S.t("debout_barre_en_main_contre_les"),
                S.t("recule_les_hanches_en_gardant_le"),
                S.t("descends_jusqu_a_sentir_l_etirement"),
                S.t("remonte_en_poussant_les_hanches_vers")
            ),
            listOf(S.t("genoux_qui_plient_ca_devient_un"), S.t("dos_qui_s_arrondit_en_bas"))
        ),
        Catalogue.SQUAT to ExerciseGuide(
            Figure.SQUAT, listOf(Muscle.QUADRICEPS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS, Muscle.DOS, Muscle.ABDOS),
            listOf(
                S.t("barre_sur_les_trapezes_pieds_largeur"),
                S.t("inspire_gaine_descends_en_poussant_les"),
                S.t("descends_au_moins_jusqu_a_ce"),
                S.t("remonte_en_poussant_le_sol_poitrine")
            ),
            listOf(S.t("genoux_qui_rentrent"), S.t("talons_qui_decollent"), S.t("buste_qui_bascule_en_avant"))
        ),
        Catalogue.LEG_PRESS to ExerciseGuide(
            Figure.LEG_PRESS, listOf(Muscle.QUADRICEPS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS),
            listOf(
                S.t("dos_et_bassin_plaques_au_dossier"),
                S.t("descends_jusqu_a_90_de_genoux"),
                S.t("pousse_sans_verrouiller_brutalement_les_genoux")
            ),
            listOf(S.t("bassin_qui_se_decolle_en_bas"), S.t("genoux_verrouilles_a_l_arrache"))
        ),
        Catalogue.LUNGES to ExerciseGuide(
            Figure.LUNGE, listOf(Muscle.QUADRICEPS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS),
            listOf(
                S.t("debout_un_grand_pas_en_avant"),
                S.t("descends_jusqu_a_ce_que_le_2"),
                S.t("repousse_le_sol_avec_le_pied")
            ),
            listOf(S.t("genou_avant_qui_depasse_largement_la"), S.t("buste_penche_en_avant"))
        ),
        Catalogue.LEG_EXTENSION to ExerciseGuide(
            Figure.LEG_MACHINE, listOf(Muscle.QUADRICEPS), emptyList(),
            listOf(
                S.t("assis_genoux_dans_l_axe_de"),
                S.t("tends_les_jambes_en_contractant_les"),
                S.t("redescends_lentement_sans_laisser_tomber_la")
            ),
            listOf(S.t("charge_lachee_en_descente"), S.t("fesses_qui_decollent_du_siege"))
        ),
        Catalogue.LEG_CURL to ExerciseGuide(
            Figure.LEG_MACHINE, listOf(Muscle.ISCHIOS), listOf(Muscle.MOLLETS),
            listOf(
                S.t("allonge_ou_assis_selon_la_machine"),
                S.t("ramene_les_talons_vers_les_fesses"),
                S.t("reviens_lentement_sans_laisser_les_hanches")
            ),
            listOf(S.t("hanches_qui_decollent"), S.t("mouvement_trop_rapide"))
        ),
        Catalogue.CALF_RAISE to ExerciseGuide(
            Figure.CALF, listOf(Muscle.MOLLETS), emptyList(),
            listOf(
                S.t("pointes_des_pieds_sur_une_marche"),
                S.t("monte_sur_la_pointe_des_pieds"),
                S.t("descends_jusqu_a_l_etirement_complet_2")
            ),
            listOf(S.t("amplitude_courte_et_rebondie"), S.t("genoux_qui_plient"))
        ),
        Catalogue.HIP_THRUST to ExerciseGuide(
            Figure.HIP_THRUST, listOf(Muscle.FESSIERS), listOf(Muscle.ISCHIOS),
            listOf(
                S.t("haut_du_dos_contre_un_banc"),
                S.t("pousse_les_hanches_vers_le_haut"),
                S.t("serre_les_fessiers_en_haut_redescends")
            ),
            listOf(S.t("cambrure_lombaire_en_haut"), S.t("pieds_trop_loin_ischios_ou_trop"))
        ),
        Catalogue.BARBELL_CURL to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                S.t("debout_barre_en_supination_coudes_colles"),
                S.t("flechis_les_coudes_sans_les_avancer"),
                S.t("redescends_lentement_jusqu_a_bras_tendus")
            ),
            listOf(S.t("balancement_du_buste"), S.t("coudes_qui_partent_en_avant"))
        ),
        Catalogue.DUMBBELL_CURL to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                S.t("debout_ou_assis_halteres_le_long"),
                S.t("flechis_un_bras_ou_les_deux"),
                S.t("controle_la_descente_bras_tendu_en")
            ),
            listOf(S.t("coudes_qui_bougent"), S.t("elan_des_epaules"))
        ),
        Catalogue.HAMMER_CURL to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                S.t("halteres_tenus_paumes_face_a_face"),
                S.t("flechis_les_coudes_en_gardant_cette"),
                S.t("descends_lentement")
            ),
            listOf(S.t("rotation_du_poignet_en_haut"), S.t("elan_du_buste"))
        ),
        Catalogue.CABLE_CURL to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                S.t("face_a_la_poulie_basse_barre"),
                S.t("flechis_sans_avancer_les_coudes_la"),
                S.t("reviens_lentement_bras_presque_tendus")
            ),
            listOf(S.t("pas_de_repos_en_bas_pas"), S.t("buste_qui_recule"))
        ),
        Catalogue.TRICEPS_PUSHDOWN to ExerciseGuide(
            Figure.CABLE_DOWN, listOf(Muscle.TRICEPS), emptyList(),
            listOf(
                S.t("face_a_la_poulie_haute_coudes"),
                S.t("pousse_vers_le_bas_jusqu_a"),
                S.t("remonte_lentement_jusqu_a_ce_que")
            ),
            listOf(S.t("coudes_qui_s_ecartent"), S.t("buste_qui_se_penche_pour_pousser"))
        ),
        Catalogue.SKULL_CRUSHER to ExerciseGuide(
            Figure.SKULL, listOf(Muscle.TRICEPS), emptyList(),
            listOf(
                S.t("allonge_barre_tenue_au_dessus_des"),
                S.t("flechis_les_coudes_pour_amener_la"),
                S.t("tends_les_bras_sans_remonter_les")
            ),
            listOf(S.t("coudes_qui_s_ecartent"), S.t("epaules_qui_participent"))
        ),
        Catalogue.LATERAL_RAISE to ExerciseGuide(
            Figure.LATERAL, listOf(Muscle.EPAULES), emptyList(),
            listOf(
                S.t("debout_halteres_le_long_du_corps"),
                S.t("monte_les_bras_sur_les_cotes"),
                S.t("redescends_lentement_sans_laisser_tomber")
            ),
            listOf(S.t("elan_des_jambes_ou_du_buste"), S.t("epaules_qui_montent_vers_les_oreilles"))
        ),
        Catalogue.REAR_DELT_FLY to ExerciseGuide(
            Figure.ROW, listOf(Muscle.EPAULES), listOf(Muscle.DOS),
            listOf(
                S.t("buste_penche_a_l_horizontale_dos"),
                S.t("ecarte_les_bras_sur_les_cotes"),
                S.t("controle_la_descente")
            ),
            listOf(S.t("buste_qui_se_redresse"), S.t("charge_trop_lourde_mouvement_en_elan"))
        ),
        Catalogue.SHRUG to ExerciseGuide(
            Figure.CURL, listOf(Muscle.DOS), emptyList(),
            listOf(
                S.t("debout_barre_ou_halteres_bras_tendus"),
                S.t("hausse_les_epaules_vers_les_oreilles"),
                S.t("redescends_lentement")
            ),
            listOf(S.t("rotation_des_epaules_inutile_et_risquee"), S.t("coudes_qui_se_plient"))
        ),
        Catalogue.PLANK to ExerciseGuide(
            Figure.PLANK, listOf(Muscle.ABDOS), listOf(Muscle.FESSIERS, Muscle.EPAULES),
            listOf(
                S.t("sur_les_avant_bras_et_les"),
                S.t("corps_aligne_de_la_tete_aux"),
                S.t("tiens_la_position_en_respirant_normalement")
            ),
            listOf(S.t("bassin_qui_tombe_ou_qui_monte"), S.t("tete_qui_pend"))
        ),
        Catalogue.CRUNCH to ExerciseGuide(
            Figure.CRUNCH, listOf(Muscle.ABDOS), emptyList(),
            listOf(
                S.t("allonge_genoux_flechis_mains_aux_tempes"),
                S.t("enroule_le_buste_pour_decoller_les"),
                S.t("redescends_lentement")
            ),
            listOf(S.t("tirer_sur_la_nuque"), S.t("mouvement_trop_ample_c_est_le"))
        ),
        Catalogue.LEG_RAISE to ExerciseGuide(
            Figure.LEG_RAISE, listOf(Muscle.ABDOS), emptyList(),
            listOf(
                S.t("allonge_mains_sous_les_fesses_ou"),
                S.t("monte_les_jambes_tendues_ou_flechies"),
                S.t("redescends_sans_reposer_les_pieds")
            ),
            listOf(S.t("cambrure_lombaire_en_descente"), S.t("elan_pour_monter"))
        )
    ).toMap()
}
