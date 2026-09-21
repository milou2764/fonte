package com.fonte.data

import com.fonte.i18n.S

/**
 * Le parcours « Bien démarrer » : cinq étapes dont l'état se lit dans les données,
 * jamais dans un drapeau. On peut donc le quitter, y revenir, ou le faire dans le
 * désordre, et il reste juste. Il ne bloque rien : l'app entière reste accessible.
 */
enum class OnboardingStep(val title: String, val detail: String, val action: String) {
    PROFIL(
        S.t("ton_profil"),
        S.t("date_de_naissance_sexe_taille_activite"),
        S.t("completer_le_profil")
    ),
    OBJECTIFS(
        S.t("tes_objectifs_de_force"),
        S.t("un_cap_par_exercice_une_charge"),
        S.t("fixer_un_objectif")
    ),
    PROGRAMME(
        S.t("ton_programme"),
        S.t("un_programme_propose_pour_tes_objectifs"),
        S.t("proposer_un_programme")
    ),
    BESOINS(
        S.t("tes_besoins_caloriques"),
        S.t("maintenance_calculee_depuis_ton_profil_et_2"),
        S.t("calculer_mes_besoins")
    ),
    MASSE(
        S.t("ton_objectif_de_masse"),
        S.t("perdre_maintenir_ou_prendre_a_quelle"),
        S.t("choisir_un_objectif")
    )
}

data class StepState(val step: OnboardingStep, val done: Boolean, val hint: String?)

data class OnboardingState(val steps: List<StepState>) {
    val doneCount: Int get() = steps.count { it.done }
    val complete: Boolean get() = steps.all { it.done }
    /** La première étape restante — c'est elle que le bouton principal propose. */
    val next: StepState? get() = steps.firstOrNull { !it.done }
    val label: String get() = S.f("etape_sur", doneCount, if (doneCount > 1) "s" else "", steps.size)
}

object Onboarding {
    fun evaluate(
        profile: Profile,
        hasWeight: Boolean,
        goalCount: Int,
        hasActiveProgram: Boolean
    ): OnboardingState {
        val missingProfile = buildList {
            if (profile.birthDate == null) add(S.t("date_de_naissance_2"))
            if (profile.sex == null) add("sexe")
            if (profile.heightCm == null) add("taille")
            if (profile.activity == null) add(S.t("activite"))
            if (!hasWeight) add(S.t("pesee"))
        }
        return OnboardingState(
            listOf(
                StepState(
                    OnboardingStep.PROFIL, missingProfile.isEmpty(),
                    missingProfile.takeIf { it.isNotEmpty() }?.let { S.f("il_manque_2", it.joinToString(", ")) }
                ),
                StepState(
                    OnboardingStep.OBJECTIFS, goalCount > 0,
                    if (goalCount > 0) S.f("objectif_en_place", goalCount, if (goalCount > 1) "s" else "") else null
                ),
                StepState(
                    OnboardingStep.PROGRAMME, hasActiveProgram,
                    if (goalCount == 0 && !hasActiveProgram) S.t("fixe_d_abord_un_objectif_le") else null
                ),
                StepState(
                    OnboardingStep.BESOINS, profile.calorieGoal != null,
                    if (missingProfile.isNotEmpty() && profile.calorieGoal == null) S.t("le_calcul_a_besoin_du_profil") else null
                ),
                StepState(OnboardingStep.MASSE, profile.massGoal != null, null)
            )
        )
    }
}
