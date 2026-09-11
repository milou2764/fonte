package com.fonte.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import com.fonte.data.ONE_RM_SESSION_THRESHOLD
import com.fonte.data.OneRm
import com.fonte.data.OneRmSummary
import com.fonte.data.Repo
import com.fonte.data.StrengthRef
import com.fonte.data.epley
import com.fonte.data.fmtWeight
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LongDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)

/** Liste des exercices suivis en force, du point le plus récent au plus ancien. */
@Composable
fun OneRmListScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val summaries = remember { Repo.oneRmSummaries() }
    // Les exercices sans point enregistré ont quand même une force lisible dans
    // leurs séries : les cacher reviendrait à demander un test pour rien.
    val estimated = remember { Repo.estimatedOnlyStrength() }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Force maximale",
            subtitle = "Évolution du 1RM par exercice",
            onBack = onBack
        )

        if (summaries.isEmpty() && estimated.isEmpty()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Aucun point de 1RM pour l'instant.\n\nL'application t'en proposera un après " +
                        "$ONE_RM_SESSION_THRESHOLD séances sur un même exercice, à partir de ta " +
                        "meilleure série ou d'un test en salle.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(summaries, key = { it.exerciseId }) { summary ->
                    SummaryRow(summary = summary, onClick = { onOpen(summary.exerciseId) })
                }

                if (estimated.isNotEmpty()) {
                    item(key = "estimated-label") {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "ESTIMÉ D'APRÈS TES SÉRIES",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(estimated, key = { it.exerciseId }) { ref ->
                        EstimatedRow(ref = ref, onClick = { onOpen(ref.exerciseId) })
                    }
                }
            }
        }
    }
}

/** Un exercice dont la force n'est connue que par estimation, provenance affichée. */
@Composable
private fun EstimatedRow(ref: StrengthRef, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(ref.exerciseName, style = MaterialTheme.typography.titleMedium)
                Text(
                    ref.fromSet?.let { "d'après ${it.label} le ${shortDate(it.day)}" }
                        ?: "d'après tes séries",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "${fmtWeight(ref.weight)} kg",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SummaryRow(summary: OneRmSummary, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(summary.exerciseName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${kindLabel(summary.latest)} le ${shortDate(summary.latest.day)} · " +
                        "${summary.pointCount} ${if (summary.pointCount > 1) "points" else "point"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${fmtWeight(summary.latest.weight)} kg",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChartAccent
                )
                DeltaText(summary.delta)
            }
        }
    }
}

@Composable
private fun DeltaText(delta: Double?) {
    if (delta == null) return
    val rounded = Math.round(delta * 10.0) / 10.0
    Text(
        text = when {
            rounded > 0 -> "+${fmtWeight(rounded)} kg"
            rounded < 0 -> "${fmtWeight(rounded)} kg"
            else -> "stable"
        },
        style = MaterialTheme.typography.bodyMedium,
        color = when {
            rounded > 0 -> MaterialTheme.colorScheme.secondary
            rounded < 0 -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
}

/**
 * Détail d'un exercice : le chiffre courant en grand, la courbe, puis tous les points
 * en clair — le graphique n'est jamais le seul moyen de lire une valeur.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OneRmDetailScreen(
    exerciseId: Long,
    onBack: () -> Unit,
    onTest: () -> Unit
) {
    val name = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    var points by remember { mutableStateOf(Repo.oneRmHistory(exerciseId)) }
    var toDelete by remember { mutableStateOf<OneRm?>(null) }

    val bestSet = remember(points) { Repo.bestSetForOneRm(exerciseId) }
    val latest = points.firstOrNull()
    val previous = points.getOrNull(1)

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = name, subtitle = "Force maximale (1RM)", onBack = onBack)

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp)
        ) {
            item {
                if (latest == null) {
                    Text(
                        "Aucun point enregistré.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "${fmtWeight(latest.weight)} kg",
                        style = MaterialTheme.typography.displaySmall,
                        color = ChartAccent
                    )
                    val trend = previous?.let {
                        val delta = Math.round((latest.weight - it.weight) * 10.0) / 10.0
                        val sign = if (delta > 0) "+" else ""
                        " · $sign${fmtWeight(delta)} kg depuis le ${shortDate(it.day)}"
                    } ?: ""
                    Text(
                        "${kindLabel(latest)} le ${longDate(latest.day)}$trend",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (points.size >= 2) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(vertical = 8.dp, horizontal = 6.dp)) {
                            OneRmChart(points = points)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OneRmChartLegend()
                }
            }

            item {
                Spacer(Modifier.height(22.dp))
                Text(
                    "TOUS LES POINTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
            }

            itemsIndexed(points, key = { _, point -> point.id }) { index, point ->
                val older = points.getOrNull(index + 1)
                PointRow(
                    point = point,
                    delta = older?.let { point.weight - it.weight },
                    onLongClick = { toDelete = point }
                )
            }

            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Appui long sur un point pour le supprimer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = "Ajouter un 1RM testé", onClick = onTest)
            if (bestSet != null) {
                val estimate = epley(bestSet.weight, bestSet.reps)
                TextButton(
                    onClick = {
                        Repo.addOneRm(exerciseId, estimate, estimated = true)
                        points = Repo.oneRmHistory(exerciseId)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Estimer depuis mes séries : ${fmtWeight(estimate)} kg " +
                            "(${fmtWeight(bestSet.weight)} kg × ${bestSet.reps})",
                        textAlign = TextAlign.Center
                    )
                }
                // Une estimation sous le dernier point n'est pas forcément une perte de
                // force : elle peut simplement refléter des séries légères. On le dit.
                if (latest != null && estimate < latest.weight) {
                    Text(
                        "Cette estimation est sous ton dernier point : elle ne reflète que " +
                            "les séries faites depuis, pas nécessairement une baisse de force.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    toDelete?.let { point ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Supprimer ce point ?") },
            text = {
                Text("${fmtWeight(point.weight)} kg, ${kindLabel(point)} le ${longDate(point.day)}")
            },
            confirmButton = {
                TextButton(onClick = {
                    Repo.deleteOneRm(point.id)
                    points = Repo.oneRmHistory(exerciseId)
                    toDelete = null
                }) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text("Annuler") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PointRow(point: OneRm, delta: Double?, onLongClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            longDate(point.day),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            kindLabel(point),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Colonnes de largeur fixe et chiffres à largeur constante : les valeurs
        // s'alignent verticalement d'une ligne à l'autre.
        Text(
            "${fmtWeight(point.weight)} kg",
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
            modifier = Modifier
                .padding(start = 10.dp)
                .width(76.dp)
        )
        Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
            DeltaText(delta)
        }
    }
}

private fun kindLabel(point: OneRm) = if (point.estimated) "estimé" else "testé"

private fun longDate(isoDay: String): String =
    runCatching { LocalDate.parse(isoDay).format(LongDateFmt) }.getOrDefault(isoDay)
