package com.fonte.ui

import com.fonte.i18n.S

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.fonte.data.OneRm
import com.fonte.data.fmtWeight

/**
 * Évolution du 1RM d'un exercice. La forme du marqueur distingue estimé (anneau) de
 * testé (plein) — jamais la couleur seule.
 */
@Composable
fun OneRmChart(
    points: List<OneRm>,
    modifier: Modifier = Modifier
) {
    LineChart(
        points = points.sortedBy { it.recordedAt }
            .map { ChartPoint(day = it.day, value = it.weight, filled = !it.estimated) },
        formatValue = { "${fmtWeight(it)} kg" },
        modifier = modifier
    )
}

/** Légende des formes : l'identité ne repose jamais sur la seule couleur. */
@Composable
fun OneRmChartLegend(modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LegendItem(filled = false, label = S.t("estime_depuis_une_serie"))
        LegendItem(filled = true, label = S.t("teste_en_salle"))
    }
}

@Composable
private fun LegendItem(filled: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(11.dp)) {
            if (filled) {
                drawCircle(color = ChartAccent, radius = size.minDimension / 2f)
            } else {
                drawCircle(
                    color = ChartAccent,
                    radius = size.minDimension / 2f - 1.dp.toPx(),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
