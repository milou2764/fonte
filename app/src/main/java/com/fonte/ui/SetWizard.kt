package com.fonte.ui

import androidx.compose.foundation.clickable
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
import com.fonte.data.Exercise
import com.fonte.data.Repo
import com.fonte.data.fmtRest
import com.fonte.data.fmtWeight

/**
 * Choix de l'exercice : les plus pratiqués remontent en tête de liste, la
 * recherche sert aussi à créer un exercice absent de la base.
 */
@Composable
fun PickExerciseScreen(onBack: () -> Unit, onPick: (Long) -> Unit) {
    var query by remember { mutableStateOf("") }
    var exercises by remember { mutableStateOf(Repo.exercisesByUsage()) }
    var menuFor by remember { mutableStateOf<Exercise?>(null) }
    var renaming by remember { mutableStateOf<Exercise?>(null) }

    val filtered = remember(query, exercises) {
        if (query.isBlank()) exercises
        else exercises.filter { it.name.contains(query.trim(), ignoreCase = true) }
    }
    val exactMatch = filtered.any { it.name.equals(query.trim(), ignoreCase = true) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Exercice",
            subtitle = "Les plus pratiqués en premier · ⋮ pour renommer",
            onBack = onBack
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Rechercher ou créer") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (query.isNotBlank() && !exactMatch) {
                item {
                    ExerciseRow(
                        title = "Créer « ${query.trim()} »",
                        detail = "Nouvel exercice",
                        accent = true,
                        onClick = {
                            val id = Repo.findOrCreateExercise(query.trim())
                            exercises = Repo.exercisesByUsage()
                            onPick(id)
                        }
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
            onRename = {
                menuFor = null
                renaming = exercise
            },
            onDelete = {
                menuFor = null
                Repo.deleteExercise(exercise.id)
                exercises = Repo.exercisesByUsage()
            }
        )
    }

    renaming?.let { exercise ->
        RenameExerciseDialog(
            exercise = exercise,
            onDismiss = { renaming = null },
            onRename = { newName ->
                Repo.renameExercise(exercise.id, newName)
                exercises = Repo.exercisesByUsage()
                renaming = null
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
                        0 -> "Jamais pratiqué"
                        1 -> "1 série enregistrée"
                        else -> "$setCount séries enregistrées"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                MenuAction("Renommer l'exercice", onRename)
                if (setCount == 0) {
                    MenuAction(
                        "Supprimer l'exercice",
                        onDelete,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        "Suppression impossible : des séries y sont rattachées. " +
                            "Le renommer les conserve.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun RenameExerciseDialog(
    exercise: Exercise,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by remember(exercise.id) { mutableStateOf(exercise.name) }
    val taken = remember(name) { name.isNotBlank() && Repo.exerciseNameTaken(name, exercise.id) }
    val valid = name.isNotBlank() && !taken

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renommer") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nom de l'exercice") },
                isError = taken,
                supportingText = {
                    if (taken) Text("Un autre exercice porte déjà ce nom.")
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(name) }, enabled = valid) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

/**
 * Rappel de l'objectif dans l'assistant de série : le cap se voit au moment où il se
 * joue, sans détour par l'écran « Objectifs ». Chaîne vide s'il n'y en a pas.
 */
private fun goalHint(exerciseId: Long): String =
    Repo.goal(exerciseId)?.let { if (it.reached) "" else " · objectif ${it.targetLabel}" } ?: ""

private fun exerciseDetail(exercise: Exercise): String {
    val sessions = when (exercise.sessionCount) {
        0 -> "Jamais pratiqué"
        1 -> "1 séance"
        else -> "${exercise.sessionCount} séances"
    }
    return exercise.lastSetLabel?.let { "$sessions · dernier : $it" } ?: sessions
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
fun PickRepsScreen(exerciseId: Long, onBack: () -> Unit, onPick: (Int) -> Unit) {
    val exerciseName = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val used = remember(exerciseId) { Repo.repsSuggestions(exerciseId).map { it.value } }
    val goal = remember(exerciseId) { goalHint(exerciseId) }

    ValuePicker(
        title = "Répétitions",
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
fun PickWeightScreen(exerciseId: Long, reps: Int, onBack: () -> Unit, onPick: (Double) -> Unit) {
    val exerciseName = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val used = remember(exerciseId) { Repo.weightSuggestions(exerciseId).map { it.value } }
    val suggestions = remember(used) {
        // 0 kg = poids du corps : toujours proposé, en dernier s'il n'est pas déjà utilisé.
        if (used.isEmpty() || used.contains(0.0)) used.ifEmpty { listOf(0.0) } else used + 0.0
    }
    val goal = remember(exerciseId) { goalHint(exerciseId) }

    ValuePicker(
        title = "Masse",
        subtitle = "$exerciseName · $reps reps$goal",
        unit = "kg",
        suggestions = suggestions,
        formatSuggestion = { if (it == 0.0) "Poids du corps" else "${fmtWeight(it)} kg" },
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
    val weightLabel = if (weight == 0.0) "poids du corps" else "${fmtWeight(weight)} kg"

    ValuePicker(
        title = "Récupération",
        subtitle = "$exerciseName · $reps reps · $weightLabel",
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
        val reference = Repo.strengthRef(exerciseId)?.weight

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
        title = "1RM testé",
        subtitle = "$exerciseName · masse soulevée une fois",
        unit = "kg",
        suggestions = suggestions,
        formatSuggestion = { "${fmtWeight(it)} kg" },
        allowDecimal = true,
        highlightFirst = false,
        onBack = onBack,
        onPick = onPick
    )
}
