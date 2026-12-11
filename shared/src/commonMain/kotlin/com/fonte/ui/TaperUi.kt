package com.fonte.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fonte.data.Comeback
import com.fonte.data.PlannedAttempt
import com.fonte.data.RestedPick
import com.fonte.data.Taper
import com.fonte.data.formatFr
import com.fonte.data.minusDays
import com.fonte.data.plusDays
import com.fonte.data.today
import com.fonte.i18n.S
import kotlinx.datetime.LocalDate

/** « Affûtage : Tractions, PDC × 20, dans 4 jours » — le jour J et la veille ont leur propre titre. */
fun taperTitle(attempt: PlannedAttempt, daysLeft: Long): String = when (daysLeft) {
    0L -> S.f("taper_titre_j0", attempt.exerciseName, attempt.label)
    1L -> S.f("taper_titre_veille", attempt.exerciseName, attempt.label)
    else -> S.f("taper_titre", attempt.exerciseName, attempt.label, daysLeft)
}

fun taperText(daysLeft: Long): String = when (daysLeft) {
    0L -> S.t("taper_texte_j0")
    1L -> S.t("taper_texte_veille")
    else -> S.t("taper_texte")
}

/**
 * Le bandeau des jours d'affûtage : ce qui vient, et quoi faire aujourd'hui. Le jour J,
 * il mène droit à la tentative.
 */
@Composable
fun TaperBanner(
    attempt: PlannedAttempt,
    onBeat: (() -> Unit)? = null,
    /** Une reprise est en cours : c'est elle qui règle la séance, la tentative attend. */
    inComeback: Boolean = false
) {
    val daysLeft = Taper.daysLeft(today(), attempt.day)
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(taperTitle(attempt, daysLeft), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(if (inComeback) S.t("taper_texte_reprise") else taperText(daysLeft), style = MaterialTheme.typography.bodyMedium)
            if (daysLeft == 0L && onBeat != null) {
                Spacer(Modifier.height(10.dp))
                PrimaryButton(text = S.t("battre_un_record"), onClick = onBeat)
            }
        }
    }
}

/**
 * Choisir le jour de la tentative : dans une semaine, dix jours, deux semaines, ou
 * une autre date. Au moins demain : une tentative le jour même se fait tout de suite.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanAttemptDialog(onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    val today = remember { today() }
    val presets = listOf(7L to S.t("dans_une_semaine"), 10L to S.t("dans_dix_jours"), 14L to S.t("dans_deux_semaines"))
    var picked by remember { mutableStateOf<Long?>(7L) }
    var digits by remember { mutableStateOf("") }
    val custom = dateFromDigits(digits)?.takeIf { it > today }
    val date = picked?.let { today.plusDays(it) } ?: custom

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S.t("planifier_la_tentative")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(S.f("planifier_texte", Taper.DAYS), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (days, label) ->
                        FilterChip(selected = picked == days, onClick = { picked = days }, label = { Text(label) })
                    }
                    FilterChip(selected = picked == null, onClick = { picked = null }, label = { Text(S.t("autre_date")) })
                }
                if (picked == null) {
                    DateInput(
                        digits = digits,
                        onDigits = { digits = it },
                        label = S.t("date_de_la_tentative"),
                        isError = digits.length == 8 && custom == null
                    )
                }
                if (date != null) {
                    val start = maxOf(today, date.minusDays(Taper.DAYS.toLong()))
                    Text(
                        S.f("affutage_des_le", date.formatFr("EEEE d MMMM"), start.formatFr("EEEE d MMMM")),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { date?.let(onConfirm) }, enabled = date != null) { Text(S.t("planifier")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.t("annuler")) } }
    )
}

/**
 * Le bandeau des séances de reprise : la pause, où l'on en est, et la part des
 * charges du jour. Même teinte que l'affûtage : une séance volontairement allégée.
 */
@Composable
fun ComebackBanner(comeback: Comeback) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                S.f("reprise_titre", comeback.index, comeback.total, comeback.percent),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(S.f("reprise_texte", comeback.gapDays, comeback.total), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Le bandeau après une courte pause : reposé, la séance proposée est un jour lourd.
 * « Changer » reste là pour qui ne se sent pas frais.
 */
@Composable
fun RestedBanner(rested: RestedPick) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(S.f("repos_titre", rested.gapDays), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                if (rested.day.id == rested.normal.id) S.t("repos_texte_meme")
                else S.f("repos_texte", rested.day.title, rested.normal.title),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
