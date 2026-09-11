package com.fonte.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fonte.data.OneRm
import com.fonte.data.fmtWeight
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Marque de données : pas l'orange d'interface, trop clair pour une donnée sur fond
 * sombre (hors de la bande de luminosité OKLCH 0,48–0,67). Ce pas plus profond passe
 * les contrôles de bande, de chroma et de contraste.
 */
val ChartAccent = Color(0xFFD95926)

private val PointDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", Locale.FRENCH)

/**
 * Évolution du 1RM d'un exercice. Une seule série, donc pas de légende de couleur :
 * le titre nomme la donnée. La forme du marqueur distingue estimé (anneau) de testé
 * (plein) — jamais la couleur seule. Seuls le dernier point et le record sont
 * étiquetés, les autres valeurs sont dans la liste sous le graphique.
 */
@Composable
fun OneRmChart(
    points: List<OneRm>,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    val axisStyle = TextStyle(fontSize = 10.sp, color = labelColor)
    val valueStyle = TextStyle(fontSize = 12.sp, color = valueColor)

    // Ordre chronologique : le temps va de gauche à droite.
    val series = points.sortedBy { it.recordedAt }
    if (series.size < 2) return

    val values = series.map { it.weight }
    val rawMin = values.min()
    val rawMax = values.max()
    val span = (rawMax - rawMin).takeIf { it > 0.5 } ?: 2.0
    val yMin = rawMin - span * 0.25
    val yMax = rawMax + span * 0.35

    Canvas(
        modifier
            .fillMaxWidth()
            // Hauteur du tracé + bande des dates : l'axe ne doit jamais être rogné.
            .height(196.dp)
    ) {
        val gutter = 46.dp.toPx()
        val axisBand = 22.dp.toPx()
        val topPad = 14.dp.toPx()
        val plotLeft = gutter
        val plotRight = size.width - 8.dp.toPx()
        val plotTop = topPad
        val plotBottom = size.height - axisBand
        val plotWidth = plotRight - plotLeft
        val plotHeight = plotBottom - plotTop

        fun xAt(index: Int) =
            plotLeft + plotWidth * index / (series.size - 1).toFloat()

        fun yAt(value: Double) =
            (plotBottom - plotHeight * ((value - yMin) / (yMax - yMin))).toFloat()

        // Grille : hairlines pleines, un ton au-dessus du fond, jamais en pointillés.
        // Les graduations tombent sur des valeurs rondes, pas sur les bornes calculées.
        for (value in niceTicks(yMin, yMax)) {
            val y = yAt(value)
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.dp.toPx()
            )
            val label = measurer.measure(fmtWeight(value), axisStyle)
            drawText(
                textLayoutResult = label,
                topLeft = Offset(
                    x = gutter - 8.dp.toPx() - label.size.width,
                    y = y - label.size.height / 2f
                )
            )
        }

        // Ligne fine, 2 dp.
        val path = Path().apply {
            series.forEachIndexed { index, point ->
                val x = xAt(index)
                val y = yAt(point.weight)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(path, color = ChartAccent, style = Stroke(width = 2.dp.toPx()))

        // Marqueurs : anneau de fond de 2 dp pour séparer la marque de la ligne.
        series.forEachIndexed { index, point ->
            val center = Offset(xAt(index), yAt(point.weight))
            drawCircle(color = surfaceColor, radius = 6.5.dp.toPx(), center = center)
            if (point.estimated) {
                drawCircle(
                    color = ChartAccent,
                    radius = 4.5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            } else {
                drawCircle(color = ChartAccent, radius = 4.5.dp.toPx(), center = center)
            }
        }

        // Étiquetage sélectif : le dernier point, et le record s'il est ailleurs.
        val lastIndex = series.lastIndex
        val bestIndex = values.indexOf(rawMax)
        for (index in setOf(lastIndex, bestIndex)) {
            val point = series[index]
            val label = measurer.measure("${fmtWeight(point.weight)} kg", valueStyle)
            val x = (xAt(index) - label.size.width / 2f)
                .coerceIn(plotLeft, plotRight - label.size.width)
            val y = yAt(point.weight) - 10.dp.toPx() - label.size.height
            drawText(
                textLayoutResult = label,
                topLeft = Offset(x, y.coerceAtLeast(0f))
            )
        }

        // Axe des dates : premier et dernier repère seulement.
        drawDate(measurer, series.first(), axisStyle, plotLeft, plotBottom, axisBand, alignEnd = false)
        drawDate(measurer, series.last(), axisStyle, plotRight, plotBottom, axisBand, alignEnd = true)
    }
}

private fun DrawScope.drawDate(
    measurer: TextMeasurer,
    point: OneRm,
    style: TextStyle,
    x: Float,
    plotBottom: Float,
    axisBand: Float,
    alignEnd: Boolean
) {
    val text = runCatching { LocalDate.parse(point.day).format(PointDateFmt) }.getOrDefault(point.day)
    val label = measurer.measure(text, style)
    drawText(
        textLayoutResult = label,
        topLeft = Offset(
            x = if (alignEnd) x - label.size.width else x,
            y = plotBottom + (axisBand - label.size.height) / 2f
        )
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
        LegendItem(filled = false, label = "estimé depuis une série")
        LegendItem(filled = true, label = "testé en salle")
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

private fun round1(v: Double): Double = Math.round(v * 10.0) / 10.0

/**
 * Graduations à valeurs rondes dans l'intervalle : pas de 1, 2, 2,5, 5 ou 10 (× 10^n)
 * selon l'amplitude, pour éviter des étiquettes comme « 74,4 » ou « 97,6 ».
 */
private fun niceTicks(min: Double, max: Double, target: Int = 3): List<Double> {
    val range = max - min
    if (range <= 0) return listOf(min)

    val rough = range / target
    val magnitude = Math.pow(10.0, Math.floor(Math.log10(rough)))
    val normalized = rough / magnitude
    val step = magnitude * when {
        normalized <= 1.0 -> 1.0
        normalized <= 2.0 -> 2.0
        normalized <= 2.5 -> 2.5
        normalized <= 5.0 -> 5.0
        else -> 10.0
    }

    val first = Math.ceil(min / step) * step
    val ticks = mutableListOf<Double>()
    var value = first
    while (value <= max + step * 0.001) {
        ticks += round1(value)
        value += step
    }
    return ticks.ifEmpty { listOf(round1(min)) }
}
