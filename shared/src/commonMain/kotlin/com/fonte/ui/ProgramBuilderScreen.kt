package com.fonte.ui

import com.fonte.i18n.S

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
            title = if (fromGoals) S.t("programme_pour_mes_objectifs") else S.t("programme_force"),
            subtitle = if (fromGoals) S.f("niveau", plan.level.label.lowercase(), plan.level.detail) else S.t("vague_lourd_leger_moyen_tableau_de"),
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Section(S.t("ordre_des_jours")) {
                Text(
                    if (layout.isEmpty()) S.t("par_defaut_legs_push_pull_en") +
                        S.t("compose_ton_propre_ordre_en_appuyant")
                    else S.t("chaque_passage_d_une_famille_prend"),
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
                        TextButton(onClick = { layout = emptyList() }) { Text(S.t("effacer")) }
                    }
                }
            }

            Section(S.t("vague_par_famille")) {
                Text(
                    S.t("lourd_leger_moyen_menage_la_recuperation") +
                        S.t("passer_en_lourd_moyen_moyen_trois"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Prilepin.Split.entries.forEach { split ->
                    val current = waves[split] ?: Prilepin.Wave.CLASSIQUE
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(split.label, style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

            Section(S.t("duree_visee_par_seance")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DURATIONS.forEach { m ->
                        FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text(Duration.label(m).removePrefix("~")) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    S.t("les_jours_sont_completes_avec_d"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!fromGoals) {
                Section(S.f("mouvements", selected.size, if (selected.size > 1) "choisis" else "choisi")) {
                    if (goalIds.isNotEmpty()) {
                        Text(
                            S.t("tes_objectifs_en_cours_sont_coches"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(S.t("chercher_dans_tout_le_catalogue")) },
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
                Section(S.t("objectifs_vises")) {
                    val outlooks = remember { Repo.outlooks() }
                    if (outlooks.isEmpty()) {
                        Text(S.t("aucun_objectif_en_cours_fixe_en"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

            Section(S.f("apercu", plan.days.size, if (plan.days.size > 1) "jours" else "jour")) {
                if (plan.days.isEmpty()) {
                    Text(S.t("choisis_au_moins_un_mouvement"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                plan.days.forEachIndexed { index, day ->
                    Text(S.f("jour", index + 1, day.name, day.durationLabel), style = MaterialTheme.typography.titleMedium)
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
                text = S.t("creer_le_programme"),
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
