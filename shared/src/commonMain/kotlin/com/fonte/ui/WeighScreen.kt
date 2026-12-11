package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.formatFr
import com.fonte.data.Math

import kotlinx.datetime.LocalDate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fonte.data.Repo
import com.fonte.data.WeightEntry
import com.fonte.data.fmtWeight

@Composable
fun WeighScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    var history by remember { mutableStateOf(Repo.weightHistory(30)) }
    var input by remember { mutableStateOf("") }

    val last = history.firstOrNull()
    val typed = input.toDoubleOrNull()

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = S.t("peser"),
            subtitle = last?.let { S.f("derniere_pesee_kg_le", fmtWeight(it.weight), shortDate(it.day)) }
                ?: S.t("premiere_pesee"),
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            NumDisplay(value = input, unit = "kg")

            val delta = if (typed != null && last != null) typed - last.weight else null
            Text(
                text = when {
                    delta == null -> " "
                    delta > 0.05 -> S.f("kg_depuis_la_derniere_pesee", fmtWeight(round1(delta)))
                    delta < -0.05 -> S.f("kg_depuis_la_derniere_pesee_2", fmtWeight(round1(delta)))
                    else -> S.t("stable")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))
            NumPad(value = input, onValueChange = { input = it })

            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = S.t("enregistrer"),
                enabled = typed != null && typed > 0,
                onClick = {
                    typed?.let {
                        Repo.addWeight(it)
                        history = Repo.weightHistory(30)
                        input = ""
                        onSaved()
                    }
                }
            )
            Spacer(Modifier.height(16.dp))

            if (history.isNotEmpty()) {
                Text(
                    S.t("historique"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (history.size >= 2) {
                        item(key = "chart") {
                            LineChart(
                                points = history.map { ChartPoint(it.day, it.weight) },
                                formatValue = { fmtWeight(it) },
                                height = 150.dp,
                                highlightMax = false
                            )
                        }
                    }
                    items(history, key = { it.id }) { entry -> HistoryRow(entry, history) }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: WeightEntry, history: List<WeightEntry>) {
    val previous = history.getOrNull(history.indexOf(entry) + 1)
    val delta = previous?.let { entry.weight - it.weight }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            shortDate(entry.day),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text("${fmtWeight(entry.weight)} kg", style = MaterialTheme.typography.bodyLarge)
        Text(
            text = when {
                delta == null -> ""
                delta > 0.05 -> "  +${fmtWeight(round1(delta))}"
                delta < -0.05 -> "  ${fmtWeight(round1(delta))}"
                else -> "  ="
            },
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                delta == null -> MaterialTheme.colorScheme.onSurfaceVariant
                delta > 0.05 -> MaterialTheme.colorScheme.primary
                delta < -0.05 -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

private fun round1(v: Double): Double = Math.round(v * 10.0) / 10.0

fun shortDate(isoDay: String): String =
    runCatching {
        LocalDate.parse(isoDay).formatFr("d MMM")
    }.getOrDefault(isoDay)
