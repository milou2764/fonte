package com.fonte.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.backhandler.BackHandler
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import com.fonte.data.Repo
import com.fonte.i18n.S
import com.fonte.res.Res
import com.fonte.res.ic_chart
import com.fonte.res.ic_dumbbell
import com.fonte.res.ic_home
import com.fonte.res.ic_meal
import com.fonte.res.ic_person
import com.fonte.ui.theme.FonteTheme
import com.fonte.ui.theme.Look

/** La racine de l'app, la même sur Android et iOS. */
@Composable
fun FonteApp() {
    remember { Look.load() }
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
     * La séance de l'onglet Séance : ouverte au premier affichage, et supprimée en
     * quittant l'onglet si elle est restée vide, pour ne pas laisser une séance
     * fantôme dans l'historique.
     */
    var sessionId by remember { mutableStateOf<Long?>(null) }

    fun leaveSession() {
        sessionId?.let { Repo.deleteSessionIfEmpty(it) }
        sessionId = null
    }

    fun go(tab: Tab) {
        if (nav.tab == Tab.SESSION && tab != Tab.SESSION) leaveSession()
        nav.switchTab(tab)
    }

    fun back() {
        if (nav.atRoot && nav.tab == Tab.SESSION) leaveSession()
        nav.pop()
    }

    BackHandler(enabled = nav.canGoBack) { back() }

    Column(Modifier.fillMaxSize()) {
        // À la racine d'un onglet, la barre du bas prend la place de la barre système :
        // l'écran ne doit pas s'en écarter une deuxième fois.
        val content = if (nav.atRoot)
            Modifier.weight(1f).consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
        else Modifier.weight(1f)
        Box(content) {
            when (val screen = nav.current) {
                is Screen.Root -> when (screen.tab) {
                    Tab.TODAY -> HomeScreen(
                        onSession = { go(Tab.SESSION) },
                        onNutrition = { go(Tab.NUTRITION) },
                        onWeigh = { nav.push(Screen.Weigh) },
                        onGoals = { nav.push(Screen.Goals) },
                        onPrograms = { nav.push(Screen.Programs) },
                        onNeeds = { nav.push(Screen.Nutrition) },
                        onStart = { nav.push(Screen.Start) }
                    )

                    Tab.SESSION -> {
                        val id = sessionId ?: Repo.openSessionFor().also { sessionId = it }
                        SessionScreen(
                            sessionId = id,
                            onBack = null,
                            onAddSet = { nav.push(Screen.PickExercise(id)) },
                            onTestOneRm = { exerciseId -> nav.push(Screen.OneRmTest(exerciseId)) },
                            onPickWeight = { exerciseId, reps, rest, weight -> nav.push(Screen.PickWeight(id, exerciseId, reps, rest, weight)) },
                            onPickReps = { exerciseId, rest, reps, weight -> nav.push(Screen.PickReps(id, exerciseId, rest, reps, weight)) },
                            onGuide = { exerciseId -> nav.push(Screen.ExerciseGuide(exerciseId)) },
                            onPrograms = { nav.push(Screen.Programs) },
                            onBeatRecord = { nav.push(Screen.PrPick) },
                            onPrinciple = { id -> nav.push(Screen.Principle(id)) }
                        )
                    }

                    Tab.NUTRITION -> MealsScreen(
                        onBack = null,
                        onCreate = { nav.push(Screen.EditMeal(null)) },
                        onSearchFood = { query -> nav.push(Screen.FoodSearch(query)) },
                        onScan = { nav.push(Screen.FoodSearch(scan = true)) },
                        onEdit = { mealId -> nav.push(Screen.EditMeal(mealId)) },
                        onAmount = { mealId -> nav.push(Screen.MealAmount(mealId)) }
                    )

                    Tab.PROGRESS -> ProgressScreen(
                        onCalendar = { nav.push(Screen.Calendar) },
                        onOneRm = { nav.push(Screen.OneRmList) },
                        onStats = { nav.push(Screen.Stats) },
                        onReport = { nav.push(Screen.Report) },
                        onGoals = { nav.push(Screen.Goals) },
                        onPrograms = { nav.push(Screen.Programs) },
                        onPrinciples = { nav.push(Screen.Principles) }
                    )

                    Tab.PROFILE -> ProfileScreen(
                        onBack = null,
                        onWeigh = { nav.push(Screen.Weigh) },
                        onNutrition = { nav.push(Screen.Nutrition) },
                        onStart = { nav.push(Screen.Start) }
                    )
                }

                Screen.Start -> StartScreen(
                    onBack = { nav.pop() },
                    onProfile = { go(Tab.PROFILE) },
                    onWeigh = { nav.push(Screen.Weigh) },
                    onGoals = { nav.push(Screen.Goals) },
                    onBuild = { nav.push(Screen.ProgramBuilder(fromGoals = true)) },
                    onNutrition = { nav.push(Screen.Nutrition) }
                )

                Screen.Calendar -> CalendarScreen(onBack = { nav.pop() })

                Screen.Principles -> PrinciplesScreen(
                    onBack = { nav.pop() },
                    onOpen = { id -> nav.push(Screen.Principle(id)) }
                )

                is Screen.Principle -> PrincipleScreen(screen.id, onBack = { nav.pop() })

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

                Screen.PrPick -> PrPickScreen(
                    onBack = { nav.pop() },
                    onPick = { c -> nav.push(Screen.PrAttempt(c.exerciseId, c.reps, c.weight)) },
                    onOther = { nav.push(Screen.PickPrExercise) },
                    onPlanned = { p -> nav.push(Screen.PrAttempt(p.exerciseId, p.reps, p.weight)) }
                )

                Screen.PickPrExercise -> PickExerciseScreen(
                    onBack = { nav.pop() },
                    onPick = { exerciseId -> nav.push(Screen.PrAttempt(exerciseId)) },
                    onGuide = { exerciseId -> nav.push(Screen.ExerciseGuide(exerciseId)) }
                )

                is Screen.PrAttempt -> PrAttemptScreen(
                    exerciseId = screen.exerciseId,
                    presetReps = screen.targetReps,
                    presetWeight = screen.targetWeight,
                    onBack = { nav.pop() },
                    onDone = { nav.popUntil { it is Screen.Root } }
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

                is Screen.PickExercise -> PickExerciseScreen(
                    onBack = { nav.pop() },
                    onPick = { exerciseId -> nav.push(Screen.PickReps(screen.sessionId, exerciseId)) },
                    onGuide = { exerciseId -> nav.push(Screen.ExerciseGuide(exerciseId)) }
                )

                is Screen.ExerciseGuide -> ExerciseGuideScreen(exerciseId = screen.exerciseId, onBack = { nav.pop() })

                is Screen.PickReps -> PickRepsScreen(
                    exerciseId = screen.exerciseId,
                    onBack = { nav.pop() },
                    onPick = { reps ->
                        nav.push(Screen.PickWeight(screen.sessionId, screen.exerciseId, reps, screen.rest, screen.preferredWeight))
                    },
                    preferred = screen.preferredReps
                )

                is Screen.PickWeight -> PickWeightScreen(
                    exerciseId = screen.exerciseId,
                    reps = screen.reps,
                    onBack = { nav.pop() },
                    onPick = { weight ->
                        // Récup prescrite par le programme : la série s'enregistre sans l'étape récup.
                        val rest = screen.rest
                        if (rest != null) {
                            Repo.addSet(screen.sessionId, screen.exerciseId, screen.reps, weight, rest)
                            nav.popUntil { it is Screen.Root }
                        } else {
                            nav.push(Screen.PickRest(screen.sessionId, screen.exerciseId, screen.reps, weight))
                        }
                    },
                    preferred = screen.preferredWeight
                )

                is Screen.PickRest -> PickRestScreen(
                    exerciseId = screen.exerciseId,
                    reps = screen.reps,
                    weight = screen.weight,
                    onBack = { nav.pop() },
                    onPick = { rest ->
                        Repo.addSet(screen.sessionId, screen.exerciseId, screen.reps, screen.weight, rest)
                        nav.popUntil { it is Screen.Root }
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

                is Screen.FoodSearch -> FoodSearchScreen(
                    onBack = { nav.pop() },
                    onPick = { product -> nav.push(Screen.EditMeal(null, product)) },
                    initialQuery = screen.query,
                    scanOnOpen = screen.scan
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
                    onDone = { nav.popUntil { it is Screen.Root } }
                )

                Screen.Report -> ReportScreen(onBack = { nav.pop() })

                Screen.Stats -> StatsScreen(onBack = { nav.pop() })

                Screen.Nutrition -> NutritionScreen(
                    onBack = { nav.pop() },
                    onProfile = { go(Tab.PROFILE) },
                    onWeigh = { nav.push(Screen.Weigh) }
                )

                Screen.Weigh -> WeighScreen(
                    onBack = { nav.pop() },
                    onSaved = { nav.pop() }
                )
            }
        }

        if (nav.atRoot) BottomBar(current = nav.tab, onSelect = ::go)
    }
}

/** La barre des cinq onglets, visible à la racine de chacun. */
@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == current,
                onClick = { onSelect(tab) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

private val Tab.icon: DrawableResource
    get() = when (this) {
        Tab.TODAY -> Res.drawable.ic_home
        Tab.SESSION -> Res.drawable.ic_dumbbell
        Tab.NUTRITION -> Res.drawable.ic_meal
        Tab.PROGRESS -> Res.drawable.ic_chart
        Tab.PROFILE -> Res.drawable.ic_person
    }

private val Tab.label: String
    get() = when (this) {
        Tab.TODAY -> S.t("onglet_aujourd_hui")
        Tab.SESSION -> S.t("onglet_seance")
        Tab.NUTRITION -> S.t("onglet_nutrition")
        Tab.PROGRESS -> S.t("onglet_progression")
        Tab.PROFILE -> S.t("onglet_profil")
    }
