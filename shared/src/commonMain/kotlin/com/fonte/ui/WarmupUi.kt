package com.fonte.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.fonte.data.WarmupPhase
import com.fonte.i18n.S

/** Une phase de l'échauffement : titre, durée, et ses étapes à cocher. */
@Composable
fun WarmupCard(phase: WarmupPhase, done: Set<String>, keyPrefix: String, onToggle: (String) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 6.dp, end = 14.dp, top = 10.dp, bottom = 8.dp)) {
            Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(phase.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "~${phase.minutes} min",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            phase.note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp, top = 2.dp, bottom = 4.dp)
                )
            }
            phase.steps.forEachIndexed { i, text ->
                val key = "$keyPrefix$i"
                val checked = key in done
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggle(key) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = { onToggle(key) })
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (checked) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * L'échauffement d'une séance, replié en une ligne tant qu'on ne l'ouvre pas, et
 * marqué fait quand tout est coché.
 */
@Composable
fun SessionWarmup(
    phases: List<WarmupPhase>,
    done: Set<String>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggle: (String) -> Unit
) {
    val total = phases.sumOf { it.steps.size }
    val complete = total > 0 && phases.indices.all { i -> phases[i].steps.indices.all { j -> "$i-$j" in done } }
    Surface(
        color = if (complete) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (complete) S.t("echauffement_fait") else S.t("echauffement_titre"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (complete) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                    )
                    if (!complete) Text(
                        S.f("echauffement_seance_resume", phases.sumOf { it.minutes }, total),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    if (expanded) "⌄" else "›",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (expanded) {
                Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
                    phases.forEachIndexed { index, phase ->
                        WarmupCard(phase = phase, done = done, keyPrefix = "$index-", onToggle = onToggle)
                        if (index < phases.lastIndex) Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
