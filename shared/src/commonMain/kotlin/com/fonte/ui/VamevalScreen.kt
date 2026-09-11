package com.fonte.ui

import com.fonte.data.Math

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.Repo
import com.fonte.data.VAMEVAL_FIRST_SPEED
import com.fonte.data.VamevalGoal
import com.fonte.data.VamevalTest
import com.fonte.data.fmtWeight
import com.fonte.data.vamevalSpeed

private val DefaultStages = listOf(10.0, 11.0, 12.0, 13.0, 14.0, 15.0)

/**
 * Suivi du VAMEVAL : le palier atteint au dernier test, l'objectif visé, et
 * l'historique. Le palier vaut la VMA — 8 km/h au premier, 0,5 de plus ensuite —
 * donc rien d'autre n'a besoin d'être saisi.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VamevalScreen(
    onBack: () -> Unit,
    onRecordTest: () -> Unit,
    onEditGoal: () -> Unit
) {
    var tests by remember { mutableStateOf(Repo.vamevalTests()) }
    var goal by remember { mutableStateOf(Repo.vamevalGoal()) }
    var toDelete by remember { mutableStateOf<VamevalTest?>(null) }
    var confirmDropGoal by remember { mutableStateOf(false) }

    val latest = tests.firstOrNull()

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = "VAMEVAL", subtitle = "Palier et vitesse maximale aérobie", onBack = onBack)

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp)
        ) {
            item {
                if (latest == null) {
                    Text(
                        "Aucun test enregistré.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "Palier ${fmtWeight(latest.stage)}",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "VMA ${fmtWeight(latest.speed)} km/h · testé le ${shortDate(latest.day)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Spacer(Modifier.height(18.dp))
                GoalCard(goal = goal, onEdit = onEditGoal)
                Spacer(Modifier.height(18.dp))
            }

            if (tests.isNotEmpty()) {
                item {
                    Text(
                        "TOUS LES TESTS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                }
                items(tests, key = { it.id }) { test ->
                    TestRow(test = test, onLongClick = { toDelete = test })
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Appui long sur un test pour le supprimer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Spacer(Modifier.height(18.dp))
                Text(
                    "Protocole retenu : départ à ${fmtWeight(VAMEVAL_FIRST_SPEED)} km/h au palier 1, " +
                        "puis 0,5 km/h de plus à chaque palier d'une minute.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = "Enregistrer un test", onClick = onRecordTest)
            if (goal != null) {
                TextButton(
                    onClick = { confirmDropGoal = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Abandonner l'objectif", color = MaterialTheme.colorScheme.error)
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    toDelete?.let { test ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Supprimer ce test ?") },
            text = {
                Text(
                    "Palier ${fmtWeight(test.stage)} · ${fmtWeight(test.speed)} km/h, " +
                        "le ${shortDate(test.day)}"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Repo.deleteVamevalTest(test.id)
                    tests = Repo.vamevalTests()
                    goal = Repo.vamevalGoal()
                    toDelete = null
                }) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annuler") } }
        )
    }

    if (confirmDropGoal) {
        AlertDialog(
            onDismissRequest = { confirmDropGoal = false },
            title = { Text("Abandonner l'objectif ?") },
            text = { Text("Les tests enregistrés ne bougent pas.") },
            confirmButton = {
                TextButton(onClick = {
                    Repo.deleteVamevalGoal()
                    goal = Repo.vamevalGoal()
                    confirmDropGoal = false
                }) {
                    Text("Abandonner", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDropGoal = false }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun GoalCard(goal: VamevalGoal?, onEdit: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "OBJECTIF",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onEdit) {
                    Text(if (goal == null) "Fixer" else "Modifier")
                }
            }

            if (goal == null) {
                Text(
                    "Aucun palier visé pour l'instant.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            val accent = if (goal.reached) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.primary

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Palier ${fmtWeight(goal.targetStage)} · " +
                        "${fmtWeight(vamevalSpeed(goal.targetStage))} km/h",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (goal.reached) "✓ atteint" else "${Math.round(goal.progress * 100)} %",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent
                )
            }

            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { goal.progress },
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(10.dp))
            Text(
                goalDetail(goal),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun goalDetail(goal: VamevalGoal): String {
    goal.achievedBy?.let {
        return "Atteint le ${shortDate(it.day)} au palier ${fmtWeight(it.stage)}"
    }
    val best = goal.best ?: return "Aucun test enregistré"
    return "Meilleur palier : ${fmtWeight(best.stage)} le ${shortDate(best.day)}"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TestRow(test: VamevalTest, onLongClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            shortDate(test.day),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        // Colonnes de largeur fixe : les paliers s'alignent d'une ligne à l'autre.
        Text(
            "palier ${fmtWeight(test.stage)}",
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
            modifier = Modifier.width(110.dp)
        )
        Box(Modifier.width(86.dp), contentAlignment = Alignment.CenterEnd) {
            Text(
                "${fmtWeight(test.speed)} km/h",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Saisie du palier atteint à un test. */
@Composable
fun VamevalTestScreen(onBack: () -> Unit, onPick: (Double) -> Unit) {
    val last = remember { Repo.vamevalTests(limit = 1).firstOrNull()?.stage }
    // Un palier dure une minute pleine : les propositions restent des paliers entiers,
    // le pavé numérique reste là pour qui note un arrêt en cours de palier.
    val suggestions = remember(last) {
        if (last == null) DefaultStages
        else listOf(0.0, 1.0, 2.0, -1.0).map { last + it }.filter { it > 0 }.distinct()
    }

    ValuePicker(
        title = "Palier atteint",
        subtitle = "Test VAMEVAL du jour",
        unit = "palier",
        suggestions = suggestions,
        formatSuggestion = { "${fmtWeight(it)} · ${fmtWeight(vamevalSpeed(it))} km/h" },
        allowDecimal = true,
        highlightFirst = false,
        onBack = onBack,
        onPick = onPick
    )
}

/** Choix du palier visé. */
@Composable
fun VamevalGoalScreen(onBack: () -> Unit, onPick: (Double) -> Unit) {
    val best = remember { Repo.vamevalTests().maxByOrNull { it.stage }?.stage }
    val suggestions = remember(best) {
        if (best == null) DefaultStages
        else listOf(1.0, 2.0, 3.0, 4.0).map { best + it }
    }

    ValuePicker(
        title = "Palier visé",
        subtitle = best?.let { "Meilleur palier actuel : ${fmtWeight(it)}" } ?: "Objectif VAMEVAL",
        unit = "palier",
        suggestions = suggestions,
        formatSuggestion = { "${fmtWeight(it)} · ${fmtWeight(vamevalSpeed(it))} km/h" },
        allowDecimal = true,
        highlightFirst = false,
        onBack = onBack,
        onPick = onPick
    )
}
