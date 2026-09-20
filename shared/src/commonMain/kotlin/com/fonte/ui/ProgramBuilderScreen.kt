package com.fonte.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.fonte.data.CoachPlan
import com.fonte.data.Duration
import com.fonte.data.Prilepin
import com.fonte.data.Repo

private val DURATIONS = listOf(30, 45, 60, 75, 90)

/**
 * Création d'un programme, en trois choix : l'ordre des jours (des puces Push / Pull /
 * Legs qu'on empile), la durée visée par séance, et les mouvements. Le programme se
 * recompose à chaque appui et s'affiche en bas ; « Créer » l'enregistre tel quel.
 *
 * Deux modes : depuis les objectifs (niveau estimé, objectifs en principal) ou en
 * force pure sur les mouvements choisis (Prilepin).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgramBuilderScreen(fromGoals: Boolean, onBack: () -> Unit, onCreated: (Long) -> Unit) {
    val exercises = remember { Repo.exercisesByUsage() }
    val goalIds = remember { Repo.pendingGoalExerciseIds() }
    val bigLifts = remember { Repo.exerciseIdsByName(Prilepin.BIG_LIFTS).toSet() }

    var layout by remember { mutableStateOf(listOf<Prilepin.Split>()) }
    var minutes by remember { mutableStateOf(60) }
    var waves by remember { mutableStateOf(mapOf<Prilepin.Split, Prilepin.Wave>()) }
    var selected by remember { mutableStateOf(if (fromGoals) goalIds else bigLifts + goalIds) }
    var query by remember { mutableStateOf("") }

    val selectedIds = remember(exercises, selected) { exercises.map { it.id }.filter { it in selected } }
    val plan: CoachPlan = remember(fromGoals, layout, minutes, selectedIds, waves) {
        if (fromGoals) Repo.goalPlan(layout, minutes, waves) else Repo.prilepinPreview(selectedIds, layout, minutes, waves)
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = if (fromGoals) "Programme pour mes objectifs" else "Programme force",
            subtitle = if (fromGoals) "Niveau ${plan.level.label.lowercase()} · ${plan.level.detail}" else "Vague lourd, léger, moyen · tableau de Prilepin",
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Section("ORDRE DES JOURS") {
                Text(
                    if (layout.isEmpty()) "Par défaut : legs, push, pull en alternance, trois passages chacun. " +
                        "Compose ton propre ordre en appuyant sur les familles."
                    else "Chaque passage d'une famille prend la vague suivante : lourd, léger, puis moyen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Prilepin.Split.entries.forEach { split ->
                        SuggestionChip(label = "+ ${split.label}", primary = false, onClick = { layout = layout + split })
                    }
                }
                if (layout.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        layout.forEachIndexed { index, split ->
                            DayChip(
                                label = "J${index + 1} ${split.label}",
                                onRemove = { layout = layout.filterIndexed { i, _ -> i != index } }
                            )
                        }
                        TextButton(onClick = { layout = emptyList() }) { Text("Effacer") }
                    }
                }
            }

            Section("VAGUE PAR FAMILLE") {
                Text(
                    "Lourd, léger, moyen ménage la récupération. Une famille qui récupère bien peut " +
                        "passer en lourd, moyen, moyen : trois jours qui font progresser la force.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Prilepin.Split.entries.forEach { split ->
                    val current = waves[split] ?: Prilepin.Wave.CLASSIQUE
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(split.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.size(width = 64.dp, height = 24.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Prilepin.Wave.entries.forEach { wave ->
                                FilterChip(
                                    selected = current == wave,
                                    onClick = { waves = waves + (split to wave) },
                                    label = { Text(wave.label) }
                                )
                            }
                        }
                    }
                }
            }

            Section("DURÉE VISÉE PAR SÉANCE") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DURATIONS.forEach { m ->
                        FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text(Duration.label(m).removePrefix("~")) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Les jours sont complétés avec d'autres exercices de la famille jusqu'à cette durée.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!fromGoals) {
                Section("MOUVEMENTS · ${selected.size} ${if (selected.size > 1) "choisis" else "choisi"}") {
                    if (goalIds.isNotEmpty()) {
                        Text(
                            "Tes objectifs en cours sont cochés : un objectif se travaille en principal, pas en complément.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Chercher dans tout le catalogue") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    val choices = remember(exercises, query, selected) {
                        val chosen = exercises.filter { it.id in selected }
                        val rest = if (query.isBlank()) {
                            (exercises.filter { it.id in bigLifts } + exercises.filter { it.id !in bigLifts })
                                .filter { it.id !in selected }.take(12)
                        } else {
                            exercises.filter { it.id !in selected && it.name.contains(query.trim(), ignoreCase = true) }
                        }
                        chosen + rest
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEach { exercise ->
                            FilterChip(
                                selected = exercise.id in selected,
                                onClick = { selected = if (exercise.id in selected) selected - exercise.id else selected + exercise.id },
                                label = { Text(exercise.name) }
                            )
                        }
                    }
                }
            } else {
                Section("OBJECTIFS VISÉS") {
                    val outlooks = remember { Repo.outlooks() }
                    if (outlooks.isEmpty()) {
                        Text("Aucun objectif en cours : fixe-en un d'abord.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    outlooks.forEach { o ->
                        Text(
                            "· ${o.exerciseName} : ${o.level.level.label.lowercase()}, ${o.level.basis}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Section("APERÇU · ${plan.days.size} ${if (plan.days.size > 1) "jours" else "jour"}") {
                if (plan.days.isEmpty()) {
                    Text("Choisis au moins un mouvement.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                plan.days.forEachIndexed { index, day ->
                    Text("Jour ${index + 1} · ${day.name} · ${day.durationLabel}", style = MaterialTheme.typography.titleMedium)
                    day.items.forEach { item -> Text("· ${item.label}", style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(6.dp))
                }
                plan.warning?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                }
                plan.notes.forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(
                text = "Créer le programme",
                enabled = plan.days.isNotEmpty(),
                onClick = {
                    val id = if (fromGoals) Repo.createGoalProgram(plan) else Repo.createPrilepinProgram(selectedIds, layout, minutes, waves)
                    onCreated(id)
                }
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** Un jour de l'ordre : sa famille, et une croix pour le retirer. */
@Composable
private fun DayChip(label: String, onRemove: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) { Text("×", style = MaterialTheme.typography.titleMedium) }
        }
    }
}
