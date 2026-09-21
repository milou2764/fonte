package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.today
import com.fonte.data.plusMonths
import com.fonte.data.YearMonth
import com.fonte.data.formatFr
import com.fonte.data.Math

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.label
import com.fonte.data.AttemptOutcome
import com.fonte.data.PrAttempt
import com.fonte.data.DayExercise
import com.fonte.data.ChargeGroup
import com.fonte.data.HEAVY_INTENSITY
import com.fonte.data.Repo
import com.fonte.data.TrainingDay
import com.fonte.data.fmtInt
import com.fonte.data.fmtIntensity

private const val MonthFmt = "LLLL yyyy"
private const val DayFmt = "EEEE d MMMM"
private val WeekDays get() = S.t("weekday_initials").split("|")

/**
 * Le mois d'entraînement d'un coup d'œil : une case par jour, d'autant plus vive que
 * le volume est élevé, marquée d'un point quand la charge y a été lourde. Le détail
 * d'une journée s'ouvre juste dessous, sans quitter la grille.
 */
@Composable
fun CalendarScreen(onBack: () -> Unit) {
    val today = remember { today() }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf<LocalDate?>(today) }

    val days = remember(month) {
        Repo.trainingDays(month.atDay(1).toString(), month.atEndOfMonth().toString())
    }
    val detail = remember(selected) {
        selected?.let { Repo.dayExercises(it.toString()) }.orEmpty()
    }
    val attempts = remember(selected) { selected?.let { Repo.prAttempts(it.toString()) }.orEmpty() }
    val attemptDays = remember(month) { Repo.prAttemptDays(month.atDay(1).toString(), month.atEndOfMonth().toString()) }
    val maxVolume = days.values.maxOfOrNull { it.volumeKg } ?: 0.0

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = S.t("carnet_de_suivi"),
            subtitle = S.t("jours_d_entrainement_volume_et_intensite"),
            onBack = onBack,
            actions = {
                InfoTip(
                    title = S.t("carnet_de_suivi"),
                    text = S.t("plus_la_case_est_vive_plus") +
                        S.f("le_point_signale_une_journee_lourde", Math.round(HEAVY_INTENSITY * 100)) +
                        S.t("du_maximum_ou_plus_en_moyenne") + " " + S.t("l_etoile_marque_une_tentative")
                )
            }
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    month = month.minusMonths(1)
                    selected = null
                }) { Text("‹", style = MaterialTheme.typography.titleLarge) }
                Text(
                    month.formatFr(MonthFmt).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    month = month.plusMonths(1)
                    selected = null
                }) { Text("›", style = MaterialTheme.typography.titleLarge) }
            }

            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                WeekDays.forEach { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            MonthGrid(
                month = month,
                days = days,
                maxVolume = maxVolume,
                today = today,
                selected = selected,
                onSelect = { selected = it },
                attemptDays = attemptDays
            )

            Spacer(Modifier.height(14.dp))
            MonthSummary(days.values)

            Spacer(Modifier.height(20.dp))
            selected?.let { date ->
                DayDetail(date = date, training = days[date.toString()], exercises = detail, attempts = attempts)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    days: Map<String, TrainingDay>,
    maxVolume: Double,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    attemptDays: Set<String> = emptySet()
) {
    val length = month.lengthOfMonth()
    // Lundi en première colonne : DayOfWeek va de 1 (lundi) à 7 (dimanche).
    val lead = (month.atDay(1).dayOfWeek.isoDayNumber + 6) % 7
    val weeks = (lead + length + 6) / 7

    Column {
        repeat(weeks) { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { column ->
                    val dayOfMonth = week * 7 + column - lead + 1
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                    ) {
                        if (dayOfMonth in 1..length) {
                            val date = month.atDay(dayOfMonth)
                            DayCell(
                                date = date,
                                training = days[date.toString()],
                                maxVolume = maxVolume,
                                isToday = date == today,
                                isSelected = date == selected,
                                hasAttempt = date.toString() in attemptDays,
                                onClick = { onSelect(date) }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    training: TrainingDay?,
    maxVolume: Double,
    isToday: Boolean,
    isSelected: Boolean,
    hasAttempt: Boolean = false,
    onClick: () -> Unit
) {
    val empty = MaterialTheme.colorScheme.surfaceContainer
    val full = MaterialTheme.colorScheme.primary
    // Le plancher de 0,35 évite qu'une petite séance passe pour un jour de repos.
    val ratio = when {
        training == null -> 0f
        maxVolume <= 0.0 -> 1f
        else -> (0.35 + 0.65 * (training.volumeKg / maxVolume)).toFloat()
    }
    val background = if (training == null) empty else lerp(empty, full, ratio)
    val content = when {
        training == null -> MaterialTheme.colorScheme.onSurfaceVariant
        ratio > 0.6f -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .then(
                if (isSelected) Modifier.border(
                    2.dp,
                    MaterialTheme.colorScheme.onSurface,
                    RoundedCornerShape(10.dp)
                ) else if (isToday) Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(10.dp)
                ) else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (training != null) FontWeight.SemiBold else FontWeight.Normal,
                color = content
            )
            val heavy = training?.intensity?.let { it >= HEAVY_INTENSITY } == true
            // Une étoile signale une tentative de record ; sinon le point d'une journée lourde.
            if (hasAttempt) {
                Text("★", style = MaterialTheme.typography.labelMedium, color = content, modifier = Modifier.padding(top = 0.dp))
            } else {
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(if (heavy) content else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun MonthSummary(days: Collection<TrainingDay>) {
    val intensities = days.mapNotNull { it.intensity }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            SummaryStat(
                value = days.size.toString(),
                label = if (days.size > 1) S.t("seances") else S.t("seance"),
                color = MaterialTheme.colorScheme.primary
            )
            SummaryStat(
                value = fmtInt(Math.round(days.sumOf { it.volumeKg })),
                label = S.t("kg_de_volume"),
                color = MaterialTheme.colorScheme.tertiary
            )
            SummaryStat(
                value = fmtIntensity(intensities.average().takeIf { intensities.isNotEmpty() }),
                label = S.t("intensite"),
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun SummaryStat(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = color)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DayDetail(date: LocalDate, training: TrainingDay?, exercises: List<DayExercise>, attempts: List<PrAttempt> = emptyList()) {
    Text(
        date.formatFr(DayFmt).replaceFirstChar { it.uppercase() },
        style = MaterialTheme.typography.titleMedium
    )
    Spacer(Modifier.height(4.dp))

    attempts.forEach { attempt ->
        AttemptCard(attempt)
        Spacer(Modifier.height(8.dp))
    }

    if (training == null || exercises.isEmpty()) {
        Text(
            S.t("pas_d_entrainement_ce_jour_la"),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    Text(
        "${training.setCount} ${S.p("series", training.setCount)} · " +
            S.f("kg_2", fmtInt(Math.round(training.volumeKg))) +
            S.f("intensite_2", fmtIntensity(training.intensity)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(10.dp))

    exercises.forEach { exercise ->
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${exercise.setCount} ${S.p("series", exercise.setCount)}" +
                                " · ${exercise.totalReps} " +
                                S.p("reps", exercise.totalReps),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Colonnes de largeur fixe : les chiffres s'alignent d'une ligne à l'autre.
                    Text(
                        "${fmtInt(Math.round(exercise.volumeKg))} kg",
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(90.dp)
                    )
                    Text(
                        fmtIntensity(exercise.intensity),
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        color = if (exercise.intensity?.let { it >= HEAVY_INTENSITY } == true)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(56.dp)
                    )
                }

                Spacer(Modifier.height(8.dp))
                exercise.charges.forEach { charge -> ChargeLine(charge) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Une charge de la journée : « 80 kg » à gauche, ce qui y a été tenu à droite. */
@Composable
private fun ChargeLine(charge: ChargeGroup) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 3.dp)
    ) {
        Text(
            charge.loadLabel,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(128.dp)
        )
        Text(
            charge.repsLabel,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Une tentative de record du jour : visé, fait, verdict, et ce qui a arrêté. */
@Composable
private fun AttemptCard(attempt: PrAttempt) {
    val accent = when (attempt.outcome) {
        AttemptOutcome.BATTU -> MaterialTheme.colorScheme.secondary
        AttemptOutcome.EGALE -> MaterialTheme.colorScheme.tertiary
        AttemptOutcome.MANQUE -> MaterialTheme.colorScheme.primary
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                "★ " + S.t("tentative_de_record") + " · " + attempt.exerciseName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    S.f("vise_fait", attempt.targetLabel, attempt.resultLabel).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(attempt.outcome.label, style = MaterialTheme.typography.bodyLarge, color = accent)
            }
            attempt.failure?.let {
                Text(
                    S.f("echec_2", it.label.lowercase()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            attempt.note?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
