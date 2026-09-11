package com.fonte.ui

import com.fonte.data.today
import com.fonte.data.minusDays
import com.fonte.data.formatFr
import com.fonte.data.Math

import kotlinx.datetime.LocalDate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.fonte.data.MuscleVolume
import com.fonte.data.Repo
import com.fonte.data.WeekVolume
import com.fonte.data.WeightEntry
import com.fonte.data.fmtVolume
import com.fonte.data.fmtWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WEEKS = 12
private const val MUSCLE_DAYS = 30L
private const val WEIGHT_DAYS = 90L

private const val WeekFmt = "d/M"

private data class StatsState(
    val weeks: List<WeekVolume> = emptyList(),
    val muscles: List<MuscleVolume> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val loaded: Boolean = false
)

/**
 * Trois courbes qui répondent chacune à une question : est-ce que j'en fais assez
 * (volume par semaine), est-ce que j'en fais partout (répartition par muscle), et
 * est-ce que ça se voit sur la balance (poids de corps).
 */
@Composable
fun StatsScreen(onBack: () -> Unit) {
    val state by produceState(initialValue = StatsState()) {
        value = withContext(Dispatchers.Default) {
            val today = today()
            StatsState(
                weeks = Repo.weeklyVolume(WEEKS),
                muscles = Repo.volumeByMuscle(today.minusDays(MUSCLE_DAYS - 1).toString(), today.toString()),
                weights = Repo.weightsBetween(today.minusDays(WEIGHT_DAYS - 1).toString(), today.toString()),
                loaded = true
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = "Progression", subtitle = "Volume, muscles, poids de corps", onBack = onBack)

        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(2.dp))
            if (state.loaded) {
                WeeklyVolumeCard(state.weeks)
                MuscleSplitCard(state.muscles)
                BodyWeightCard(state.weights)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StatCard(title: String, subtitle: String?, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun WeeklyVolumeCard(weeks: List<WeekVolume>) {
    val current = weeks.lastOrNull()
    val active = weeks.filter { it.volumeKg > 0 }
    val average = if (active.isEmpty()) 0.0 else active.sumOf { it.volumeKg } / active.size

    StatCard(
        title = "VOLUME PAR SEMAINE · $WEEKS SEMAINES",
        subtitle = when {
            current == null || active.isEmpty() -> "Aucune série sur la période"
            current.volumeKg <= 0 -> "Rien encore cette semaine · ${fmtVolume(average)} kg en moyenne"
            else -> "${fmtVolume(current.volumeKg)} kg cette semaine · ${fmtVolume(average)} kg en moyenne"
        }
    ) {
        if (active.isEmpty()) {
            EmptyHint("Le volume (séries × reps × masse) apparaîtra dès la première séance.")
        } else {
            BarChart(
                bars = weeks.map { week ->
                    ChartBar(
                        label = runCatching { LocalDate.parse(week.weekStart).formatFr(WeekFmt) }
                            .getOrDefault(week.weekStart),
                        value = week.volumeKg
                    )
                },
                formatValue = { fmtVolume(it) }
            )
        }
    }
}

@Composable
private fun MuscleSplitCard(muscles: List<MuscleVolume>) {
    val total = muscles.sumOf { it.volumeKg }
    StatCard(
        title = "RÉPARTITION PAR MUSCLE · $MUSCLE_DAYS JOURS",
        subtitle = if (total > 0) "${fmtVolume(total)} kg soulevés" else "Aucune série sur la période"
    ) {
        if (total <= 0) {
            EmptyHint("Classe tes exercices par muscle (⋮ dans la liste) pour lire la répartition.")
        } else {
            val max = muscles.maxOf { it.volumeKg }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                muscles.forEach { part ->
                    MuscleBar(part, fraction = (part.volumeKg / max).toFloat(), share = part.volumeKg / total)
                }
            }
        }
    }
}

@Composable
private fun MuscleBar(part: MuscleVolume, fraction: Float, share: Double) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(part.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                "${Math.round(share * 100)} % · ${fmtVolume(part.volumeKg)} kg",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(8.dp)
                    .background(if (part.muscle == null) MaterialTheme.colorScheme.outline else ChartAccent)
            )
        }
    }
}

@Composable
private fun BodyWeightCard(weights: List<WeightEntry>) {
    val first = weights.firstOrNull()
    val last = weights.lastOrNull()
    val delta = if (first != null && last != null && first.id != last.id) last.weight - first.weight else null

    StatCard(
        title = "POIDS DE CORPS · $WEIGHT_DAYS JOURS",
        subtitle = when {
            last == null -> "Aucune pesée sur la période"
            delta == null -> "${fmtWeight(last.weight)} kg"
            else -> "${fmtWeight(last.weight)} kg · " +
                (if (delta >= 0) "+" else "") + "${fmtWeight(Math.round(delta * 10) / 10.0)} kg sur la période"
        }
    ) {
        if (weights.size < 2) {
            EmptyHint("Deux pesées suffisent pour tracer la courbe.")
        } else {
            LineChart(
                points = weights.map { ChartPoint(it.day, it.weight) },
                formatValue = { fmtWeight(it) },
                height = 170.dp,
                highlightMax = false
            )
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Row {
        Spacer(Modifier.width(2.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
