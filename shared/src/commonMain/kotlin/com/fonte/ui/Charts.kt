package com.fonte.ui

import com.fonte.data.formatFr
import com.fonte.data.Math

import kotlinx.datetime.LocalDate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Marque de données : pas l'orange d'interface, trop clair pour une donnée sur fond
 * sombre (hors de la bande de luminosité OKLCH 0,48–0,67). Ce pas plus profond passe
 * les contrôles de bande, de chroma et de contraste.
 */
val ChartAccent = Color(0xFFD95926)

private const val PointDateFmt = "dd/MM"

/** Un point d'une série temporelle : le jour ISO, la valeur, et la forme du marqueur. */
data class ChartPoint(
    val day: String,
    val value: Double,
    /** Marqueur plein (mesuré) ou anneau (estimé) — jamais la couleur seule. */
    val filled: Boolean = true
)

/**
 * Courbe d'une seule série dans le temps. Pas de légende de couleur : le titre nomme
 * la donnée. Seuls le dernier point et le record sont étiquetés, le reste se lit
 * dans la liste sous le graphique.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    formatValue: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 196.dp,
    /** Le record est le plus haut (1RM) ou le plus bas (poids de corps) selon la donnée. */
    highlightMax: Boolean = true,
    /** Une valeur à atteindre, tracée en ligne pleine avec son étiquette (un objectif). */
    target: Double? = null,
    targetLabel: String? = null
) {
    val measurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    val axisStyle = TextStyle(fontSize = 10.sp, color = labelColor)
    val valueStyle = TextStyle(fontSize = 12.sp, color = valueColor)

    // Ordre chronologique : le temps va de gauche à droite.
    val series = points.sortedBy { it.day }
    if (series.size < 2) return

    val values = series.map { it.value }
    // L'objectif entre dans l'échelle : la distance qui reste doit se voir.
    val scale = values + listOfNotNull(target)
    val rawMin = scale.min()
    val rawMax = scale.max()
    val targetColor = MaterialTheme.colorScheme.secondary
    val span = (rawMax - rawMin).takeIf { it > 0.5 } ?: 2.0
    val yMin = rawMin - span * 0.25
    val yMax = rawMax + span * 0.35

    Canvas(
        modifier
            .fillMaxWidth()
            // Hauteur du tracé + bande des dates : l'axe ne doit jamais être rogné.
            .height(height)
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
        for (value in niceTicks(yMin, yMax)) {
            val y = yAt(value)
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.dp.toPx()
            )
            val label = measurer.measure(formatValue(value), axisStyle)
            drawText(
                textLayoutResult = label,
                topLeft = Offset(
                    x = gutter - 8.dp.toPx() - label.size.width,
                    y = y - label.size.height / 2f
                )
            )
        }

        // La ligne d'objectif, pleine et dans la teinte « atteint », étiquetée à gauche.
        if (target != null) {
            val y = yAt(target)
            drawLine(
                color = targetColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.5.dp.toPx()
            )
            val label = measurer.measure(targetLabel ?: formatValue(target), TextStyle(fontSize = 11.sp, color = targetColor))
            // À gauche : la droite porte déjà l'étiquette du dernier point.
            drawText(
                textLayoutResult = label,
                topLeft = Offset(plotLeft + 4.dp.toPx(), (y - label.size.height - 2.dp.toPx()).coerceAtLeast(0f))
            )
        }

        val path = Path().apply {
            series.forEachIndexed { index, point ->
                val x = xAt(index)
                val y = yAt(point.value)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(path, color = ChartAccent, style = Stroke(width = 2.dp.toPx()))

        // Marqueurs : anneau de fond de 2 dp pour séparer la marque de la ligne.
        // Au-delà d'une quarantaine de points, ils se chevaucheraient : la ligne suffit.
        val markers = series.size <= 40
        if (markers) series.forEachIndexed { index, point ->
            val center = Offset(xAt(index), yAt(point.value))
            drawCircle(color = surfaceColor, radius = 6.5.dp.toPx(), center = center)
            if (point.filled) {
                drawCircle(color = ChartAccent, radius = 4.5.dp.toPx(), center = center)
            } else {
                drawCircle(
                    color = ChartAccent,
                    radius = 4.5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Étiquetage sélectif : le dernier point, et le record s'il est ailleurs.
        val lastIndex = series.lastIndex
        // Le record se cherche dans les points seuls : l'objectif n'est pas une valeur atteinte.
        val bestIndex = values.indexOf(if (highlightMax) values.max() else values.min())
        for (index in setOf(lastIndex, bestIndex)) {
            val point = series[index]
            val label = measurer.measure(formatValue(point.value), valueStyle)
            val x = (xAt(index) - label.size.width / 2f)
                .coerceIn(plotLeft, plotRight - label.size.width)
            val y = yAt(point.value) - 10.dp.toPx() - label.size.height
            drawText(textLayoutResult = label, topLeft = Offset(x, y.coerceAtLeast(0f)))
        }

        // Axe des dates : premier et dernier repère seulement.
        drawDate(measurer, series.first().day, axisStyle, plotLeft, plotBottom, axisBand, alignEnd = false)
        drawDate(measurer, series.last().day, axisStyle, plotRight, plotBottom, axisBand, alignEnd = true)
    }
}

private fun DrawScope.drawDate(
    measurer: TextMeasurer,
    day: String,
    style: TextStyle,
    x: Float,
    plotBottom: Float,
    axisBand: Float,
    alignEnd: Boolean
) {
    val text = runCatching { LocalDate.parse(day).formatFr(PointDateFmt) }.getOrDefault(day)
    val label = measurer.measure(text, style)
    drawText(
        textLayoutResult = label,
        topLeft = Offset(
            x = if (alignEnd) x - label.size.width else x,
            y = plotBottom + (axisBand - label.size.height) / 2f
        )
    )
}

/** Une barre : son étiquette d'axe (courte) et sa valeur. */
data class ChartBar(val label: String, val value: Double)

/**
 * Barres verticales d'une seule série, une par période. Les valeurs ne sont écrites
 * que sur la plus haute et la dernière ; les étiquettes d'axe sont espacées pour ne
 * jamais se chevaucher.
 */
@Composable
fun BarChart(
    bars: List<ChartBar>,
    formatValue: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp
) {
    val measurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = MaterialTheme.colorScheme.onSurface
    val mutedBar = MaterialTheme.colorScheme.surfaceContainerHighest

    val axisStyle = TextStyle(fontSize = 10.sp, color = labelColor)
    val valueStyle = TextStyle(fontSize = 12.sp, color = valueColor)

    if (bars.isEmpty()) return
    val rawMax = bars.maxOf { it.value }.takeIf { it > 0 } ?: 1.0
    val yMax = rawMax * 1.3

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val axisBand = 22.dp.toPx()
        val plotLeft = 4.dp.toPx()
        val plotRight = size.width - 4.dp.toPx()
        val plotTop = 6.dp.toPx()
        val plotBottom = size.height - axisBand
        val plotHeight = plotBottom - plotTop
        val slot = (plotRight - plotLeft) / bars.size
        val barWidth = (slot * 0.62f).coerceAtMost(28.dp.toPx())

        // Ligne de base seulement : les graduations n'apportent rien à des barres
        // dont les deux valeurs utiles sont écrites.
        drawLine(
            color = gridColor,
            start = Offset(plotLeft, plotBottom),
            end = Offset(plotRight, plotBottom),
            strokeWidth = 1.dp.toPx()
        )

        val bestIndex = bars.indexOfFirst { it.value == rawMax }
        val lastIndex = bars.lastIndex
        // Une étiquette d'axe sur n, pour laisser au moins ~34 dp par étiquette.
        val every = Math.ceil(34.dp.toPx() / slot.toDouble()).toInt().coerceAtLeast(1)

        bars.forEachIndexed { index, bar ->
            val centerX = plotLeft + slot * index + slot / 2f
            val barHeight = (plotHeight * (bar.value / yMax)).toFloat()
            val top = plotBottom - barHeight
            val color = if (bar.value <= 0) mutedBar else ChartAccent
            drawRoundRect(
                color = color,
                topLeft = Offset(centerX - barWidth / 2f, if (bar.value <= 0) plotBottom - 2.dp.toPx() else top),
                size = Size(barWidth, if (bar.value <= 0) 2.dp.toPx() else barHeight),
                cornerRadius = CornerRadius(4.dp.toPx())
            )

            if (bar.value > 0 && (index == bestIndex || index == lastIndex)) {
                val label = measurer.measure(formatValue(bar.value), valueStyle)
                val x = (centerX - label.size.width / 2f).coerceIn(plotLeft, plotRight - label.size.width)
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(x, (top - 4.dp.toPx() - label.size.height).coerceAtLeast(0f))
                )
            }

            if ((lastIndex - index) % every == 0) {
                val label = measurer.measure(bar.label, axisStyle)
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(
                        (centerX - label.size.width / 2f).coerceIn(plotLeft, plotRight - label.size.width),
                        plotBottom + (axisBand - label.size.height) / 2f
                    )
                )
            }
        }
    }
}

private fun round1(v: Double): Double = Math.round(v * 10.0) / 10.0

/**
 * Graduations à valeurs rondes dans l'intervalle : pas de 1, 2, 2,5, 5 ou 10 (× 10^n)
 * selon l'amplitude, pour éviter des étiquettes comme « 74,4 » ou « 97,6 ».
 */
internal fun niceTicks(min: Double, max: Double, target: Int = 3): List<Double> {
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
