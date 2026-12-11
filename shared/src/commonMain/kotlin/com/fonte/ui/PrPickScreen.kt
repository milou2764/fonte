package com.fonte.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.PlannedAttempt
import com.fonte.data.PrCandidate
import com.fonte.data.Taper
import com.fonte.data.formatFr
import com.fonte.data.today
import com.fonte.data.Repo
import com.fonte.i18n.S

/**
 * L'entrée du parcours record : les records à battre d'un appui, tirés des
 * objectifs en cours puis des tentatives et meilleures séries, et « autre » pour
 * choisir librement l'exercice et la cible.
 */
@Composable
fun PrPickScreen(
    onBack: () -> Unit,
    onPick: (PrCandidate) -> Unit,
    onOther: () -> Unit,
    onPlanned: (PlannedAttempt) -> Unit = {}
) {
    val candidates = remember { Repo.prCandidates() }
    var planned by remember { mutableStateOf(Repo.plannedAttempts()) }
    val goals = candidates.filter { it.source == PrCandidate.Source.OBJECTIF }
    val others = candidates.filter { it.source != PrCandidate.Source.OBJECTIF }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = S.t("battre_un_record"), subtitle = S.t("record_a_battre").lowercase().replaceFirstChar { it.uppercase() }, onBack = onBack)

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (planned.isNotEmpty()) {
                item { SectionHeading(S.t("tentatives_prevues"), modifier = Modifier.padding(top = 6.dp)) }
                items(planned, key = { "p${it.id}" }) { p ->
                    PlannedRow(
                        p,
                        onClick = { onPlanned(p) },
                        onCancel = {
                            Repo.cancelPlannedAttempt(p.id)
                            planned = Repo.plannedAttempts()
                        }
                    )
                }
            }
            if (goals.isNotEmpty()) {
                item { SectionHeading(S.t("tes_objectifs_2"), modifier = Modifier.padding(top = 6.dp)) }
                items(goals, key = { "g${it.exerciseId}" }) { CandidateRow(it, onClick = { onPick(it) }) }
            }
            if (others.isNotEmpty()) {
                item { SectionHeading(S.t("tes_records"), modifier = Modifier.padding(top = 10.dp)) }
                items(others, key = { "o${it.exerciseId}" }) { CandidateRow(it, onClick = { onPick(it) }) }
            }
            if (candidates.isEmpty()) {
                item {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        S.t("aucun_record_a_proposer"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = S.t("autre"), onClick = onOther)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CandidateRow(c: PrCandidate, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.exerciseName, style = MaterialTheme.typography.titleMedium)
                Text(
                    c.sourceLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                c.label,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** Une tentative prévue : le jour, l'affûtage en cours, et de quoi l'annuler. */
@Composable
private fun PlannedRow(p: PlannedAttempt, onClick: () -> Unit, onCancel: () -> Unit) {
    val daysLeft = Taper.daysLeft(today(), p.day)
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${p.exerciseName} · ${p.label}", style = MaterialTheme.typography.titleMedium)
                Text(
                    S.f("prevue_le", p.day.formatFr("EEEE d MMMM")) +
                        if (Taper.applies(daysLeft)) " · " + S.t("affutage") else "",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            TextButton(onClick = onCancel) { Text(S.t("annuler")) }
        }
    }
}
