package com.fonte.ui

import com.fonte.i18n.S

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
import com.fonte.data.MuscleSets
import com.fonte.data.MuscleVolume
import com.fonte.data.VolumeLandmarks
import com.fonte.data.VolumeZone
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
    val hardSets: List<MuscleSets> = emptyList(),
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
                hardSets = hardSetsWeek(today),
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
        TopBar(title = S.t("progression"), subtitle = S.t("volume_muscles_poids_de_corps"), onBack = onBack)

        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(2.dp))
            if (state.loaded) {
                WeeklyVolumeCard(state.weeks)
                HardSetsCard(state.hardSets)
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
        title = S.f("volume_par_semaine_semaines", WEEKS),
        subtitle = when {
            current == null || active.isEmpty() -> S.t("aucune_serie_sur_la_periode")
            current.volumeKg <= 0 -> S.f("rien_encore_cette_semaine_kg_en", fmtVolume(average))
            else -> S.f("kg_cette_semaine_kg_en_moyenne", fmtVolume(current.volumeKg), fmtVolume(average))
        }
    ) {
        if (active.isEmpty()) {
            EmptyHint(S.t("le_volume_series_reps_masse_apparaitra"))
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
        title = S.f("repartition_par_muscle_jours", MUSCLE_DAYS),
        subtitle = if (total > 0) S.f("kg_souleves", fmtVolume(total)) else S.t("aucune_serie_sur_la_periode")
    ) {
        if (total <= 0) {
            EmptyHint(S.t("classe_tes_exercices_par_muscle_dans"))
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
                S.f("kg", Math.round(share * 100), fmtVolume(part.volumeKg)),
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
        title = S.f("poids_de_corps_jours", WEIGHT_DAYS),
        subtitle = when {
            last == null -> S.t("aucune_pesee_sur_la_periode")
            delta == null -> "${fmtWeight(last.weight)} kg"
            else -> S.f("kg_2", fmtWeight(last.weight)) +
                (if (delta >= 0) "+" else "") + S.f("kg_sur_la_periode", fmtWeight(Math.round(delta * 10) / 10.0))
        }
    ) {
        if (weights.size < 2) {
            EmptyHint(S.t("deux_pesees_suffisent_pour_tracer_la"))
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

/**
 * Les muscles des 7 derniers jours, plus ceux travaillés dans le mois et absents de
 * la semaine (à 0) : un muscle oublié se voit autant qu'un muscle trop chargé.
 */
private fun hardSetsWeek(today: LocalDate): List<MuscleSets> {
    val week = Repo.hardSetsByMuscle(today.minusDays(6).toString(), today.toString())
    val month = Repo.hardSetsByMuscle(today.minusDays(MUSCLE_DAYS - 1).toString(), today.toString())
    val seen = week.map { it.muscle }.toSet()
    return week + month.filter { it.muscle !in seen }.map { MuscleSets(it.muscle, 0) }
}

/** Les séries difficiles de la semaine par muscle, face à la zone utile de 10 à 20. */
@Composable
private fun HardSetsCard(rows: List<MuscleSets>) {
    StatCard(title = S.t("vol_titre"), subtitle = S.f("vol_sous_titre", VolumeLandmarks.MIN, VolumeLandmarks.MAX)) {
        if (rows.isEmpty()) {
            Text(S.t("vol_vide"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@StatCard
        }
        val scale = maxOf(VolumeLandmarks.MAX + 5, rows.maxOf { it.sets }).toFloat()
        val band = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                val color = when (row.zone) {
                    VolumeZone.UTILE -> MaterialTheme.colorScheme.secondary
                    VolumeZone.HAUT -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.tertiary
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.muscle.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(92.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        // La zone utile, en fond : on voit d'un coup d'œil si la barre y tombe.
                        Row(Modifier.fillMaxSize()) {
                            Spacer(Modifier.weight(VolumeLandmarks.MIN / scale))
                            Box(Modifier.weight((VolumeLandmarks.MAX - VolumeLandmarks.MIN) / scale).fillMaxSize().background(band))
                            Spacer(Modifier.weight((scale - VolumeLandmarks.MAX) / scale))
                        }
                        if (row.sets > 0) Box(
                            Modifier
                                .fillMaxWidth((row.sets / scale).coerceIn(0f, 1f))
                                .fillMaxSize()
                                .clip(RoundedCornerShape(7.dp))
                                .background(color)
                        )
                    }
                    Text(
                        "${row.sets}",
                        style = MaterialTheme.typography.labelLarge,
                        color = color,
                        modifier = Modifier.width(36.dp).padding(start = 8.dp)
                    )
                }
            }
            val low = rows.filter { it.sets < VolumeLandmarks.MIN }
            val high = rows.filter { it.sets > VolumeLandmarks.MAX }
            if (low.isNotEmpty()) Text(
                S.f("vol_sous_zone", low.joinToString(", ") { "${it.muscle.label} (${it.sets})" }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
            if (high.isNotEmpty()) Text(
                S.f("vol_au_dela", high.joinToString(", ") { "${it.muscle.label} (${it.sets})" }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            Text(S.t("vol_note"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
