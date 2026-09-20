package com.fonte.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import com.fonte.data.Repo
import com.fonte.ui.theme.FonteTheme

/** La racine de l'app, la même sur Android et iOS. */
@Composable
fun FonteApp() {
    FonteTheme {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            AppRoot()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AppRoot() {
    val nav = rememberNavigator()

    /**
     * Sortir d'une séance restée vide la supprime. Le geste retour du système doit
     * faire exactement ce que fait la flèche de l'écran : sans ça, quitter une séance
     * par le bas de l'écran laissait une séance fantôme dans l'historique.
     */
    fun leave() {
        (nav.current as? Screen.Session)?.let { Repo.deleteSessionIfEmpty(it.sessionId) }
        nav.pop()
    }

    BackHandler(enabled = nav.canGoBack) { leave() }

    when (val screen = nav.current) {
        Screen.Home -> HomeScreen(
            onAddSession = { nav.push(Screen.Session(Repo.openSessionFor())) },
            onAddMeal = { nav.push(Screen.Meals) },
            onWeigh = { nav.push(Screen.Weigh) },
            onOneRm = { nav.push(Screen.OneRmList) },
            onGoals = { nav.push(Screen.Goals) },
            onPrograms = { nav.push(Screen.Programs) },
            onCalendar = { nav.push(Screen.Calendar) },
            onReport = { nav.push(Screen.Report) },
            onStats = { nav.push(Screen.Stats) },
            onProfile = { nav.push(Screen.Profile) },
            onNutrition = { nav.push(Screen.Nutrition) },
            onStart = { nav.push(Screen.Start) }
        )

        Screen.Start -> StartScreen(
            onBack = { nav.pop() },
            onProfile = { nav.push(Screen.Profile) },
            onWeigh = { nav.push(Screen.Weigh) },
            onGoals = { nav.push(Screen.Goals) },
            onBuild = { nav.push(Screen.ProgramBuilder(fromGoals = true)) },
            onNutrition = { nav.push(Screen.Nutrition) }
        )

        Screen.Calendar -> CalendarScreen(onBack = { nav.pop() })

        Screen.Programs -> ProgramsScreen(
            onBack = { nav.pop() },
            onOpen = { programId -> nav.push(Screen.ProgramDetail(programId)) },
            onBuild = { nav.push(Screen.ProgramBuilder(fromGoals = false)) }
        )

        is Screen.ProgramBuilder -> ProgramBuilderScreen(
            fromGoals = screen.fromGoals,
            onBack = { nav.pop() },
            onCreated = { programId ->
                nav.pop()
                nav.push(Screen.ProgramDetail(programId))
            }
        )

        is Screen.ProgramDetail -> ProgramDetailScreen(
            programId = screen.programId,
            onBack = { nav.pop() },
            onAddExercise = { dayId -> nav.push(Screen.PickProgramExercise(dayId)) },
            onEditItem = { item ->
                nav.push(Screen.EditProgramItem(item.dayId, item.exerciseId, item.id))
            }
        )

        is Screen.PickProgramExercise -> PickExerciseScreen(
            onBack = { nav.pop() },
            onPick = { exerciseId ->
                nav.push(Screen.EditProgramItem(screen.dayId, exerciseId, null))
            },
            onGuide = { exerciseId -> nav.push(Screen.ExerciseGuide(exerciseId)) }
        )

        is Screen.EditProgramItem -> EditProgramItemScreen(
            dayId = screen.dayId,
            exerciseId = screen.exerciseId,
            itemId = screen.itemId,
            onBack = { nav.pop() },
            onDone = { nav.popUntil { it is Screen.ProgramDetail } }
        )

        Screen.Goals -> GoalsScreen(
            onBack = { nav.pop() },
            onAdd = { nav.push(Screen.PickGoalExercise) },
            onEdit = { exerciseId -> nav.push(Screen.EditGoal(exerciseId)) },
            onVameval = { nav.push(Screen.Vameval) },
            onBuild = { nav.push(Screen.ProgramBuilder(fromGoals = true)) }
        )

        Screen.Vameval -> VamevalScreen(
            onBack = { nav.pop() },
            onRecordTest = { nav.push(Screen.VamevalTest) },
            onEditGoal = { nav.push(Screen.VamevalGoal) }
        )

        Screen.VamevalTest -> VamevalTestScreen(
            onBack = { nav.pop() },
            onPick = { stage ->
                Repo.addVamevalTest(stage)
                nav.pop()
            }
        )

        Screen.VamevalGoal -> VamevalGoalScreen(
            onBack = { nav.pop() },
            onPick = { stage ->
                Repo.saveVamevalGoal(stage)
                nav.pop()
            }
        )

        // Le choix de l'exercice est le même que dans une séance : mêmes exercices,
        // même classement par fréquence, seule la suite du parcours change.
        Screen.PickGoalExercise -> PickExerciseScreen(
            onBack = { nav.pop() },
            onPick = { exerciseId -> nav.push(Screen.EditGoal(exerciseId)) },
            onGuide = { exerciseId -> nav.push(Screen.ExerciseGuide(exerciseId)) }
        )

        is Screen.EditGoal -> EditGoalScreen(
            exerciseId = screen.exerciseId,
            onBack = { nav.pop() },
            onDone = { nav.popUntil { it is Screen.Goals } }
        )

        Screen.OneRmList -> OneRmListScreen(
            onBack = { nav.pop() },
            onOpen = { exerciseId -> nav.push(Screen.OneRmDetail(exerciseId)) }
        )

        is Screen.OneRmDetail -> OneRmDetailScreen(
            exerciseId = screen.exerciseId,
            onBack = { nav.pop() },
            onTest = { nav.push(Screen.OneRmTest(screen.exerciseId)) }
        )

        is Screen.Session -> SessionScreen(
            sessionId = screen.sessionId,
            onBack = { leave() },
            onAddSet = { nav.push(Screen.PickExercise(screen.sessionId)) },
            onTestOneRm = { exerciseId -> nav.push(Screen.OneRmTest(exerciseId)) },
            onPickWeight = { exerciseId, reps ->
                nav.push(Screen.PickWeight(screen.sessionId, exerciseId, reps))
            },
            onPickReps = { exerciseId -> nav.push(Screen.PickReps(screen.sessionId, exerciseId)) },
            onGuide = { exerciseId -> nav.push(Screen.ExerciseGuide(exerciseId)) }
        )

        is Screen.PickExercise -> PickExerciseScreen(
            onBack = { nav.pop() },
            onPick = { exerciseId -> nav.push(Screen.PickReps(screen.sessionId, exerciseId)) },
            onGuide = { exerciseId -> nav.push(Screen.ExerciseGuide(exerciseId)) }
        )

        is Screen.ExerciseGuide -> ExerciseGuideScreen(exerciseId = screen.exerciseId, onBack = { nav.pop() })

        is Screen.PickReps -> PickRepsScreen(
            exerciseId = screen.exerciseId,
            onBack = { nav.pop() },
            onPick = { reps -> nav.push(Screen.PickWeight(screen.sessionId, screen.exerciseId, reps)) }
        )

        is Screen.PickWeight -> PickWeightScreen(
            exerciseId = screen.exerciseId,
            reps = screen.reps,
            onBack = { nav.pop() },
            onPick = { weight ->
                nav.push(Screen.PickRest(screen.sessionId, screen.exerciseId, screen.reps, weight))
            }
        )

        is Screen.PickRest -> PickRestScreen(
            exerciseId = screen.exerciseId,
            reps = screen.reps,
            weight = screen.weight,
            onBack = { nav.pop() },
            onPick = { rest ->
                Repo.addSet(screen.sessionId, screen.exerciseId, screen.reps, screen.weight, rest)
                nav.popUntil { it is Screen.Session }
            }
        )

        is Screen.OneRmTest -> OneRmTestScreen(
            exerciseId = screen.exerciseId,
            onBack = { nav.pop() },
            onPick = { weight ->
                Repo.addOneRm(screen.exerciseId, weight, estimated = false)
                nav.pop()
            }
        )

        Screen.Meals -> MealsScreen(
            onBack = { nav.pop() },
            onCreate = { nav.push(Screen.EditMeal(null)) },
            onSearchFood = { nav.push(Screen.FoodSearch) },
            onEdit = { mealId -> nav.push(Screen.EditMeal(mealId)) },
            onAmount = { mealId -> nav.push(Screen.MealAmount(mealId)) }
        )

        Screen.FoodSearch -> FoodSearchScreen(
            onBack = { nav.pop() },
            onPick = { product -> nav.push(Screen.EditMeal(null, product)) }
        )

        is Screen.MealAmount -> MealAmountScreen(
            mealId = screen.mealId,
            onBack = { nav.pop() },
            onPicked = { nav.pop() }
        )

        is Screen.EditMeal -> EditMealScreen(
            mealId = screen.mealId,
            prefill = screen.prefill,
            onBack = { nav.pop() },
            // Depuis la recherche d'aliment, on revient directement aux plats.
            onDone = { nav.popUntil { it is Screen.Meals } }
        )

        Screen.Report -> ReportScreen(onBack = { nav.pop() })

        Screen.Stats -> StatsScreen(onBack = { nav.pop() })

        Screen.Profile -> ProfileScreen(
            onBack = { nav.pop() },
            onWeigh = { nav.push(Screen.Weigh) },
            onNutrition = { nav.push(Screen.Nutrition) },
            onStart = { nav.push(Screen.Start) }
        )

        Screen.Nutrition -> NutritionScreen(
            onBack = { nav.pop() },
            onProfile = { nav.pop() },
            onWeigh = { nav.push(Screen.Weigh) }
        )

        Screen.Weigh -> WeighScreen(
            onBack = { nav.pop() },
            onSaved = { nav.pop() }
        )
    }
}
