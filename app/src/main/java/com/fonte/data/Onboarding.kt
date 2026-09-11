package com.fonte.data

/**
 * Le parcours « Bien démarrer » : cinq étapes dont l'état se lit dans les données,
 * jamais dans un drapeau. On peut donc le quitter, y revenir, ou le faire dans le
 * désordre, et il reste juste. Il ne bloque rien : l'app entière reste accessible.
 */
enum class OnboardingStep(val title: String, val detail: String, val action: String) {
    PROFIL(
        "Ton profil",
        "Date de naissance, sexe, taille, activité hors sport et une première pesée.",
        "Compléter le profil"
    ),
    OBJECTIFS(
        "Tes objectifs de force",
        "Un cap par exercice : une charge, des répétitions, une date. L'app juge s'il est réaliste.",
        "Fixer un objectif"
    ),
    PROGRAMME(
        "Ton programme",
        "Un programme proposé pour tes objectifs, à retoucher avant de le suivre.",
        "Proposer un programme"
    ),
    BESOINS(
        "Tes besoins caloriques",
        "Maintenance calculée depuis ton profil et tes séances, puis mesurée depuis tes plats et pesées.",
        "Calculer mes besoins"
    ),
    MASSE(
        "Ton objectif de masse",
        "Perdre, maintenir ou prendre, à quelle vitesse, avec quelle répartition de macros.",
        "Choisir un objectif"
    )
}

data class StepState(val step: OnboardingStep, val done: Boolean, val hint: String?)

data class OnboardingState(val steps: List<StepState>) {
    val doneCount: Int get() = steps.count { it.done }
    val complete: Boolean get() = steps.all { it.done }
    /** La première étape restante — c'est elle que le bouton principal propose. */
    val next: StepState? get() = steps.firstOrNull { !it.done }
    val label: String get() = "$doneCount étape${if (doneCount > 1) "s" else ""} sur ${steps.size}"
}

object Onboarding {
    fun evaluate(
        profile: Profile,
        hasWeight: Boolean,
        goalCount: Int,
        hasActiveProgram: Boolean
    ): OnboardingState {
        val missingProfile = buildList {
            if (profile.birthDate == null) add("date de naissance")
            if (profile.sex == null) add("sexe")
            if (profile.heightCm == null) add("taille")
            if (profile.activity == null) add("activité")
            if (!hasWeight) add("pesée")
        }
        return OnboardingState(
            listOf(
                StepState(
                    OnboardingStep.PROFIL, missingProfile.isEmpty(),
                    missingProfile.takeIf { it.isNotEmpty() }?.let { "Il manque : ${it.joinToString(", ")}." }
                ),
                StepState(
                    OnboardingStep.OBJECTIFS, goalCount > 0,
                    if (goalCount > 0) "$goalCount objectif${if (goalCount > 1) "s" else ""} en place." else null
                ),
                StepState(
                    OnboardingStep.PROGRAMME, hasActiveProgram,
                    if (goalCount == 0 && !hasActiveProgram) "Fixe d'abord un objectif : le programme en découle." else null
                ),
                StepState(
                    OnboardingStep.BESOINS, profile.calorieGoal != null,
                    if (missingProfile.isNotEmpty() && profile.calorieGoal == null) "Le calcul a besoin du profil complet." else null
                ),
                StepState(OnboardingStep.MASSE, profile.massGoal != null, null)
            )
        )
    }
}
