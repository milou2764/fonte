package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.Math

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fonte.data.Macros
import com.fonte.data.fmtWeight

/**
 * Couleurs des trois macros, validées pour le daltonisme et le contraste sur le fond
 * sombre (bande de luminosité, écart CVD ≥ 8, contraste ≥ 3:1). L'identité ne repose
 * jamais sur la couleur seule : chaque part est aussi nommée dans la légende.
 */
val ProteinColor = Color(0xFF4F8FE6)
val FatColor = Color(0xFFA9822A)
val CarbsColor = Color(0xFF8C6FD6)

/**
 * Camembert (anneau) des calories par macro. Un écart de 2 dp entre les parts, comme
 * entre deux barres, pour que les segments se lisent sans bordure.
 */
@Composable
fun MacroDonut(macros: Macros, size: Dp = 96.dp, thickness: Dp = 16.dp, center: String? = null) {
    val parts = listOf(
        ProteinColor to macros.protein * 4,
        FatColor to macros.fat * 9,
        CarbsColor to macros.carbs * 4
    )
    val total = parts.sumOf { it.second }.takeIf { it > 0 } ?: 1.0
    val gapColor = MaterialTheme.colorScheme.surfaceContainerLow

    androidx.compose.foundation.layout.Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = thickness.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(inset, inset)
            // L'écart de 2 dp exprimé en degrés au rayon moyen.
            val radius = (this.size.width - stroke) / 2f
            val gapDeg = if (radius > 0) (2.dp.toPx() / (2 * Math.PI.toFloat() * radius)) * 360f else 0f
            var start = -90f
            parts.forEach { (color, kcal) ->
                val sweep = (kcal / total * 360.0).toFloat()
                if (sweep > gapDeg * 1.5f) {
                    drawArc(
                        color = color,
                        startAngle = start + gapDeg / 2f,
                        sweepAngle = sweep - gapDeg,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                } else if (sweep > 0f) {
                    drawArc(
                        color = color, startAngle = start, sweepAngle = sweep, useCenter = false,
                        topLeft = topLeft, size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                }
                start += sweep
            }
            // Fond uni au centre : l'anneau se détache de la carte.
            drawCircle(color = gapColor, radius = radius - inset, center = Offset(this.size.width / 2f, this.size.height / 2f))
        }
        if (center != null) {
            Text(center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Légende d'une part : pastille de couleur, nom, grammes et pourcentage. */
@Composable
fun MacroLegendRow(color: Color, name: String, grams: Double, pct: Int, perKg: Double? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            name + (perKg?.let { S.f("g_kg", fmtWeight(Math.round(it * 10) / 10.0)) } ?: ""),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            "${fmtWeight(grams)} g · $pct %",
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
        )
    }
}

/** Une répartition en miniature : anneau et les trois pourcentages, à choisir d'un appui. */
@Composable
fun MacroSplitMini(macros: Macros, label: String, selected: Boolean, recommended: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        MacroDonut(macros, size = 72.dp, thickness = 12.dp)
        Spacer(Modifier.size(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            "${macros.proteinPct} · ${macros.fatPct} · ${macros.carbsPct}",
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (recommended) {
            Text(S.t("conseillee"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
