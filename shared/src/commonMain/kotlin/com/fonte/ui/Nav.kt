package com.fonte.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import com.fonte.data.FoodProduct

/** Les cinq onglets de la barre du bas ; chacun est la racine d'une pile d'écrans. */
enum class Tab { TODAY, SESSION, NUTRITION, PROGRESS, PROFILE }

/**
 * Pile d'écrans minimaliste. Le parcours « ajouter une série » est un assistant
 * linéaire : on empile exercice → répétitions → masse → récup, puis on dépile
 * d'un coup jusqu'à la séance.
 */
sealed interface Screen {
    /** La racine d'un onglet : l'écran affiché quand rien n'est empilé dessus. */
    data class Root(val tab: Tab) : Screen
    data class PickExercise(val sessionId: Long) : Screen
    /** Fiche d'un exercice : illustration, muscles, exécution. */
    data class ExerciseGuide(val exerciseId: Long) : Screen
    /**
     * Depuis une ligne de programme, [rest] est la récup prescrite (l'étape récup est
     * alors sautée) et [preferredReps] / [preferredWeight] sont proposés en premier.
     */
    data class PickReps(
        val sessionId: Long, val exerciseId: Long,
        val rest: Int? = null, val preferredReps: Int? = null, val preferredWeight: Double? = null
    ) : Screen
    data class PickWeight(
        val sessionId: Long, val exerciseId: Long, val reps: Int,
        val rest: Int? = null, val preferredWeight: Double? = null
    ) : Screen
    data class PickRest(val sessionId: Long, val exerciseId: Long, val reps: Int, val weight: Double) : Screen
    /** [prefill] : un produit Open Food Facts dont on part pour créer le plat. */
    data class EditMeal(val mealId: Long?, val prefill: FoodProduct? = null) : Screen
    /** Recherche d'un aliment dans Open Food Facts, par nom ou code-barres. */
    data class FoodSearch(val query: String = "", val scan: Boolean = false) : Screen
    data class MealAmount(val mealId: Long) : Screen
    data object Report : Screen
    /** Courbes de volume, de répartition musculaire et de poids de corps. */
    data object Stats : Screen
    data object Weigh : Screen
    /** Besoins caloriques, objectif de masse et macros. */
    data object Nutrition : Screen
    /** Parcours « Bien démarrer », reprenable. */
    data object Start : Screen
    data class OneRmTest(val exerciseId: Long) : Screen
    data object OneRmList : Screen
    data class OneRmDetail(val exerciseId: Long) : Screen
    data object Calendar : Screen
    data object Programs : Screen
    /** Création guidée d'un programme : ordre des jours, durée, mouvements. */
    data class ProgramBuilder(val fromGoals: Boolean) : Screen
    data class ProgramDetail(val programId: Long) : Screen
    /** Choix de l'exercice à ajouter à un jour de programme. */
    data class PickProgramExercise(val dayId: Long) : Screen
    data class EditProgramItem(val dayId: Long, val exerciseId: Long, val itemId: Long?) : Screen
    data object Goals : Screen
    data object Vameval : Screen
    data object VamevalTest : Screen
    data object VamevalGoal : Screen
    /** Choix de l'exercice à qui fixer un objectif — même écran que dans une séance. */
    data object PickGoalExercise : Screen
    /** Les records à battre proposés depuis les objectifs, ou « autre ». */
    data object PrPick : Screen
    /** Choix libre de l'exercice dont on veut battre le record, puis la tentative elle-même. */
    data object PickPrExercise : Screen
    data class PrAttempt(val exerciseId: Long, val targetReps: Int? = null, val targetWeight: Double? = null) : Screen
    data class EditGoal(val exerciseId: Long) : Screen
    /** Les principes d'entraînement, puis la fiche de l'un d'eux. */
    data object Principles : Screen
    data class Principle(val id: String) : Screen
}

class Navigator(start: Tab = Tab.TODAY) {
    private val stack = mutableStateListOf<Screen>(Screen.Root(start))

    val current: Screen get() = stack.last()

    /** L'onglet dont la pile est affichée. */
    val tab: Tab get() = (stack.first() as Screen.Root).tab

    /** Vrai à la racine d'un onglet : c'est là que la barre du bas est visible. */
    val atRoot: Boolean get() = stack.size == 1

    /** Le retour système : dépile, ou revient à l'onglet Aujourd'hui depuis un autre onglet. */
    val canGoBack: Boolean get() = stack.size > 1 || tab != Tab.TODAY

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) {
            if (tab != Tab.TODAY) { switchTab(Tab.TODAY); return true }
            return false
        }
        stack.removeAt(stack.lastIndex)
        return true
    }

    /** Dépile jusqu'au premier écran satisfaisant [predicate] (inclus). */
    fun popUntil(predicate: (Screen) -> Boolean) {
        while (stack.size > 1 && !predicate(stack.last())) {
            stack.removeAt(stack.lastIndex)
        }
    }

    /** Change d'onglet : la pile de l'onglet quitté est abandonnée, on repart de sa racine. */
    fun switchTab(target: Tab) {
        stack.clear()
        stack.add(Screen.Root(target))
    }
}

@Composable
fun rememberNavigator(): Navigator = remember { Navigator() }
