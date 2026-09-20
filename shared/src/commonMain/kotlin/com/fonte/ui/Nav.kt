package com.fonte.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import com.fonte.data.FoodProduct

/**
 * Pile d'écrans minimaliste. Le parcours « ajouter une série » est un assistant
 * linéaire : on empile exercice → répétitions → masse → récup, puis on dépile
 * d'un coup jusqu'à la séance.
 */
sealed interface Screen {
    data object Home : Screen
    data class Session(val sessionId: Long) : Screen
    data class PickExercise(val sessionId: Long) : Screen
    /** Fiche d'un exercice : illustration, muscles, exécution. */
    data class ExerciseGuide(val exerciseId: Long) : Screen
    data class PickReps(val sessionId: Long, val exerciseId: Long) : Screen
    data class PickWeight(val sessionId: Long, val exerciseId: Long, val reps: Int) : Screen
    data class PickRest(val sessionId: Long, val exerciseId: Long, val reps: Int, val weight: Double) : Screen
    data object Meals : Screen
    /** [prefill] : un produit Open Food Facts dont on part pour créer le plat. */
    data class EditMeal(val mealId: Long?, val prefill: FoodProduct? = null) : Screen
    /** Recherche d'un aliment dans Open Food Facts, par nom ou code-barres. */
    data object FoodSearch : Screen
    data class MealAmount(val mealId: Long) : Screen
    data object Report : Screen
    /** Courbes de volume, de répartition musculaire et de poids de corps. */
    data object Stats : Screen
    data object Profile : Screen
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
    data class EditGoal(val exerciseId: Long) : Screen
}

class Navigator(start: Screen = Screen.Home) {
    private val stack = mutableStateListOf(start)

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    /** Dépile jusqu'au premier écran satisfaisant [predicate] (inclus). */
    fun popUntil(predicate: (Screen) -> Boolean) {
        while (stack.size > 1 && !predicate(stack.last())) {
            stack.removeAt(stack.lastIndex)
        }
    }
}

@Composable
fun rememberNavigator(): Navigator = remember { Navigator() }
