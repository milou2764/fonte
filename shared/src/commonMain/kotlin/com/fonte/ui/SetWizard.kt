package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.Math

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.fonte.data.Equipment
import com.fonte.data.Exercise
import com.fonte.data.ExerciseGuides
import com.fonte.data.Muscle
import com.fonte.data.Repo
import com.fonte.data.fmtRest
import com.fonte.data.fmtWeight

/**
 * Choix de l'exercice : les plus pratiqués remontent en tête de liste, la
 * recherche sert aussi à créer un exercice absent de la base.
 */
@Composable
fun PickExerciseScreen(onBack: () -> Unit, onPick: (Long) -> Unit, onGuide: (Long) -> Unit = {}) {
    var query by remember { mutableStateOf("") }
    var exercises by remember { mutableStateOf(Repo.exercisesByUsage()) }
    var menuFor by remember { mutableStateOf<Exercise?>(null) }
    var editing by remember { mutableStateOf<Exercise?>(null) }
    var creating by remember { mutableStateOf<String?>(null) }
    var muscleFilter by remember { mutableStateOf<Muscle?>(null) }

    // Seuls les muscles réellement représentés méritent une puce : une liste de onze
    // filtres dont huit ne montrent rien ferait perdre du temps.
    val muscles = remember(exercises) {
        Muscle.entries.filter { m -> exercises.any { it.muscle == m } }
    }
    val filtered = remember(query, exercises, muscleFilter) {
        exercises
            .filter { muscleFilter == null || it.muscle == muscleFilter }
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    }
    val exactMatch = exercises.any { it.name.equals(query.trim(), ignoreCase = true) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = S.t("exercice"),
            subtitle = S.t("les_plus_pratiques_en_premier_pour"),
            onBack = onBack
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(S.t("rechercher_ou_creer")) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        )

        if (muscles.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = muscleFilter == null,
                    onClick = { muscleFilter = null },
                    label = { Text(S.t("tous")) }
                )
                muscles.forEach { muscle ->
                    FilterChip(
                        selected = muscleFilter == muscle,
                        onClick = { muscleFilter = if (muscleFilter == muscle) null else muscle },
                        label = { Text(muscle.label) }
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (query.isNotBlank() && !exactMatch) {
                item {
                    ExerciseRow(
                        title = S.f("creer", query.trim()),
                        detail = S.t("nouvel_exercice_muscle_et_materiel_a"),
                        accent = true,
                        onClick = { creating = query.trim() }
                    )
                }
            }
            items(filtered, key = { it.id }) { exercise ->
                ExerciseRow(
                    title = exercise.name,
                    detail = exerciseDetail(exercise),
                    accent = false,
                    onClick = { onPick(exercise.id) },
                    onMenu = { menuFor = exercise }
                )
            }
        }
    }

    menuFor?.let { exercise ->
        ExerciseMenuDialog(
            exercise = exercise,
            onDismiss = { menuFor = null },
            onGuide = {
                menuFor = null
                onGuide(exercise.id)
            },
            onRename = {
                menuFor = null
                editing = exercise
            },
            onDelete = {
                menuFor = null
                Repo.deleteExercise(exercise.id)
                exercises = Repo.exercisesByUsage()
            }
        )
    }

    editing?.let { exercise ->
        ExerciseFormDialog(
            title = S.t("modifier_l_exercice"),
            confirm = S.t("enregistrer"),
            initialName = exercise.name,
            initialMuscle = exercise.muscle,
            initialEquipment = exercise.equipment,
            exceptId = exercise.id,
            onDismiss = { editing = null },
            onConfirm = { name, muscle, equipment ->
                Repo.updateExercise(exercise.id, name, muscle, equipment)
                exercises = Repo.exercisesByUsage()
                editing = null
            }
        )
    }

    creating?.let { name ->
        ExerciseFormDialog(
            title = S.t("nouvel_exercice"),
            confirm = S.t("creer_2"),
            initialName = name,
            initialMuscle = null,
            initialEquipment = null,
            exceptId = null,
            onDismiss = { creating = null },
            onConfirm = { finalName, muscle, equipment ->
                val id = Repo.findOrCreateExercise(finalName, muscle, equipment)
                exercises = Repo.exercisesByUsage()
                creating = null
                onPick(id)
            }
        )
    }
}

/**
 * Un exercice déjà pratiqué ne se supprime pas : les séries enregistrées y font
 * référence. On l'explique plutôt que de griser un bouton sans raison.
 */
@Composable
private fun ExerciseMenuDialog(
    exercise: Exercise,
    onDismiss: () -> Unit,
    onGuide: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val setCount = remember(exercise.id) { Repo.exerciseSetCount(exercise.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exercise.name) },
        text = {
            Column {
                Text(
                    when (setCount) {
                        0 -> S.t("jamais_pratique")
                        1 -> S.t("1_serie_enregistree")
                        else -> S.f("series_enregistrees", setCount)
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                MenuAction(
                    if (ExerciseGuides.forKey(exercise.key) != null) S.t("voir_la_fiche_execution_muscles") else S.t("voir_la_fiche"),
                    onGuide
                )
                MenuAction(S.t("modifier_nom_muscle_materiel"), onRename)
                if (setCount == 0) {
                    MenuAction(
                        S.t("supprimer_l_exercice"),
                        onDelete,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        S.t("suppression_impossible_des_series_y_sont") +
                            S.t("le_renommer_les_conserve"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.t("annuler")) } }
    )
}

/**
 * Nom, muscle principal et matériel d'un exercice. Le muscle sert à la répartition
 * du volume et au filtre de la liste ; ni l'un ni l'autre n'est obligatoire, un
 * exercice « à classer » vaut mieux qu'un exercice pas créé.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseFormDialog(
    title: String,
    confirm: String,
    initialName: String,
    initialMuscle: Muscle?,
    initialEquipment: Equipment?,
    exceptId: Long?,
    onDismiss: () -> Unit,
    onConfirm: (String, Muscle?, Equipment?) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var muscle by remember { mutableStateOf(initialMuscle) }
    var equipment by remember { mutableStateOf(initialEquipment) }
    val taken = remember(name) { name.isNotBlank() && Repo.exerciseNameTaken(name, exceptId) }
    val valid = name.isNotBlank() && !taken

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(S.t("nom_de_l_exercice")) },
                    isError = taken,
                    supportingText = {
                        if (taken) Text(S.t("un_autre_exercice_porte_deja_ce"))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    S.t("muscle_principal"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Muscle.entries.forEach { candidate ->
                        FilterChip(
                            selected = muscle == candidate,
                            onClick = { muscle = if (muscle == candidate) null else candidate },
                            label = { Text(candidate.label) }
                        )
                    }
                }
                Text(
                    S.t("materiel"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Equipment.entries.forEach { candidate ->
                        FilterChip(
                            selected = equipment == candidate,
                            onClick = { equipment = if (equipment == candidate) null else candidate },
                            label = { Text(candidate.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim(), muscle, equipment) }, enabled = valid) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.t("annuler")) } }
    )
}

/**
 * Rappel de l'objectif dans l'assistant de série : le cap se voit au moment où il se
 * joue, sans détour par l'écran « Objectifs ». Chaîne vide s'il n'y en a pas.
 */
private fun goalHint(exerciseId: Long): String =
    Repo.goal(exerciseId)?.let { if (it.reached) "" else S.f("objectif_2", it.targetLabel) } ?: ""

private fun exerciseDetail(exercise: Exercise): String {
    val sessions = when (exercise.sessionCount) {
        0 -> S.t("jamais_pratique")
        1 -> S.t("1_seance")
        else -> S.f("seances_2", exercise.sessionCount)
    }
    val usage = exercise.lastSetLabel?.let { S.f("dernier", sessions, it) } ?: sessions
    return exercise.muscle?.let { "${it.label} · $usage" } ?: usage
}

@Composable
private fun ExerciseRow(
    title: String,
    detail: String,
    accent: Boolean,
    onClick: () -> Unit,
    onMenu: (() -> Unit)? = null
) {
    Surface(
        color = if (accent) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onMenu != null) RowMenuButton(onClick = onMenu)
        }
    }
}

// ---------------------------------------------------------------- répétitions

private val DefaultReps = listOf(12.0, 10.0, 8.0, 15.0, 6.0, 5.0)

@Composable
fun PickRepsScreen(exerciseId: Long, onBack: () -> Unit, onPick: (Int) -> Unit, preferred: Int? = null) {
    val exerciseName = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    // Les reps prescrites d'abord, quand on vient d'une ligne de programme.
    val used = remember(exerciseId) {
        (listOfNotNull(preferred?.toDouble()) + Repo.repsSuggestions(exerciseId).map { it.value }).distinct()
    }
    val goal = remember(exerciseId) { goalHint(exerciseId) }

    ValuePicker(
        title = S.t("repetitions"),
        subtitle = exerciseName + goal,
        unit = "reps",
        suggestions = used.ifEmpty { DefaultReps },
        formatSuggestion = { it.toInt().toString() },
        allowDecimal = false,
        // On ne met en avant que ce que l'usager fait vraiment, pas les valeurs par défaut.
        highlightFirst = used.isNotEmpty(),
        onBack = onBack,
        onPick = { onPick(it.toInt()) }
    )
}

// ---------------------------------------------------------------------- masse

@Composable
fun PickWeightScreen(exerciseId: Long, reps: Int, onBack: () -> Unit, onPick: (Double) -> Unit, preferred: Double? = null) {
    val exerciseName = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    // La charge prescrite ou suggérée d'abord, quand on vient d'une ligne de programme.
    val used = remember(exerciseId) {
        (listOfNotNull(preferred) + Repo.weightSuggestions(exerciseId).map { it.value }).distinct()
    }
    val suggestions = remember(used) {
        // 0 kg = poids du corps : toujours proposé, en dernier s'il n'est pas déjà utilisé.
        if (used.isEmpty() || used.contains(0.0)) used.ifEmpty { listOf(0.0) } else used + 0.0
    }
    val goal = remember(exerciseId) { goalHint(exerciseId) }

    ValuePicker(
        title = S.t("masse"),
        subtitle = S.f("reps", exerciseName, reps, goal),
        unit = "kg",
        suggestions = suggestions,
        formatSuggestion = { if (it == 0.0) S.t("poids_du_corps") else "${fmtWeight(it)} kg" },
        allowDecimal = true,
        highlightFirst = used.isNotEmpty(),
        onBack = onBack,
        onPick = onPick
    )
}

// ---------------------------------------------------------------------- récup

private val DefaultRests = listOf(90.0, 60.0, 120.0, 180.0, 45.0, 30.0)

@Composable
fun PickRestScreen(
    exerciseId: Long,
    reps: Int,
    weight: Double,
    onBack: () -> Unit,
    onPick: (Int) -> Unit
) {
    val exerciseName = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val used = remember(exerciseId) { Repo.restSuggestions(exerciseId).map { it.value } }
    val weightLabel = if (weight == 0.0) S.t("poids_du_corps_2") else "${fmtWeight(weight)} kg"

    ValuePicker(
        title = S.t("recuperation"),
        subtitle = S.f("reps_2", exerciseName, reps, weightLabel),
        unit = "secondes",
        suggestions = used.ifEmpty { DefaultRests },
        formatSuggestion = { fmtRest(it.toInt()) },
        allowDecimal = false,
        highlightFirst = used.isNotEmpty(),
        onBack = onBack,
        onPick = { onPick(it.toInt()) }
    )
}

// ----------------------------------------------------------------------- 1RM

@Composable
fun OneRmTestScreen(exerciseId: Long, onBack: () -> Unit, onPick: (Double) -> Unit) {
    val exerciseName = remember(exerciseId) { Repo.exerciseName(exerciseId) }

    /*
     * Un maximum se situe autour du précédent, pas autour des masses d'entraînement :
     * on propose des paliers de 2,5 kg de part et d'autre du dernier point connu, ou
     * à défaut autour de l'estimation tirée de la meilleure série.
     */
    val suggestions = remember(exerciseId) {
        // Pour un exercice au poids du corps, le 1RM testé se saisit en lest.
        val reference = Repo.strengthRef(exerciseId)?.addedLoad

        if (reference == null) {
            Repo.weightSuggestions(exerciseId).map { it.value }.filter { it > 0 }.take(6)
        } else {
            listOf(0.0, 2.5, 5.0, -2.5, 7.5)
                .map { Math.round((reference + it) * 2.0) / 2.0 }
                .filter { it > 0 }
                .distinct()
        }
    }

    ValuePicker(
        title = S.t("1rm_teste"),
        subtitle = S.f("masse_soulevee_une_fois", exerciseName),
        unit = "kg",
        suggestions = suggestions,
        formatSuggestion = { "${fmtWeight(it)} kg" },
        allowDecimal = true,
        highlightFirst = false,
        onBack = onBack,
        onPick = onPick
    )
}
