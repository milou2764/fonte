package com.fonte.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fonte.data.Figure

/**
 * Silhouette d'un exercice, dessinée en traits : un bonhomme filaire dans la
 * position de départ, et le matériel en gris. Le repère est un carré de 100 × 100,
 * origine en haut à gauche, mis à l'échelle de la vue.
 */
@Composable
fun ExerciseFigure(figure: Figure, size: Dp = 140.dp, body: Color, gear: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 100f
        val stroke = Stroke(width = 3.2f * s, cap = StrokeCap.Round)
        val thin = Stroke(width = 2.2f * s, cap = StrokeCap.Round)
        val scope = FigureScope(this, s, body, gear, stroke, thin)
        with(scope) { draw(figure) }
    }
}

private class FigureScope(
    val d: DrawScope, val s: Float, val body: Color, val gear: Color,
    val stroke: Stroke, val thin: Stroke
) {
    private fun p(x: Float, y: Float) = Offset(x * s, y * s)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color = body, st: Stroke = stroke) =
        d.drawLine(color, p(x1, y1), p(x2, y2), strokeWidth = st.width, cap = st.cap)

    fun head(x: Float, y: Float, r: Float = 5f) = d.drawCircle(body, r * s, p(x, y), style = stroke)

    /** Squelette : tête, tronc, bras, jambes — chaque segment par ses extrémités. */
    fun figure(
        headX: Float, headY: Float,
        neck: Offset, hip: Offset,
        elbow: Offset, hand: Offset,
        knee: Offset, foot: Offset,
        elbow2: Offset? = null, hand2: Offset? = null,
        knee2: Offset? = null, foot2: Offset? = null
    ) {
        head(headX, headY)
        line(neck.x, neck.y, hip.x, hip.y)
        line(neck.x, neck.y, elbow.x, elbow.y); line(elbow.x, elbow.y, hand.x, hand.y)
        if (elbow2 != null && hand2 != null) { line(neck.x, neck.y, elbow2.x, elbow2.y); line(elbow2.x, elbow2.y, hand2.x, hand2.y) }
        line(hip.x, hip.y, knee.x, knee.y); line(knee.x, knee.y, foot.x, foot.y)
        if (knee2 != null && foot2 != null) { line(hip.x, hip.y, knee2.x, knee2.y); line(knee2.x, knee2.y, foot2.x, foot2.y) }
    }

    fun barbell(x1: Float, y: Float, x2: Float, vertical: Boolean = false) {
        if (!vertical) {
            line(x1, y, x2, y, gear, thin)
            plate(x1, y, vertical = true); plate(x2, y, vertical = true)
        } else {
            line(x1, y, x1, x2, gear, thin)
            plate(x1, y, vertical = false); plate(x1, x2, vertical = false)
        }
    }

    fun plate(x: Float, y: Float, vertical: Boolean) {
        if (vertical) line(x, y - 6f, x, y + 6f, gear, stroke) else line(x - 6f, y, x + 6f, y, gear, stroke)
    }

    fun dumbbell(x: Float, y: Float) {
        line(x - 5f, y, x + 5f, y, gear, thin); plate(x - 5f, y, true); plate(x + 5f, y, true)
    }

    fun floor(y: Float = 92f) = line(8f, y, 92f, y, gear, thin)

    fun bench(x1: Float, x2: Float, y: Float, legs: Boolean = true) {
        line(x1, y, x2, y, gear, stroke)
        if (legs) { line(x1 + 6f, y, x1 + 6f, 92f, gear, thin); line(x2 - 6f, y, x2 - 6f, 92f, gear, thin) }
    }

    fun draw(figure: Figure) {
        when (figure) {
            Figure.BENCH -> {
                floor(); bench(14f, 86f, 66f)
                figure(24f, 58f, Offset(32f, 60f), Offset(66f, 60f), Offset(44f, 48f), Offset(44f, 32f), Offset(80f, 74f), Offset(84f, 92f))
                barbell(26f, 32f, 62f)
            }
            Figure.INCLINE -> {
                floor(); line(14f, 86f, 40f, 50f, gear, stroke); line(40f, 50f, 86f, 70f, gear, stroke)
                line(20f, 92f, 20f, 78f, gear, thin); line(80f, 92f, 80f, 70f, gear, thin)
                figure(38f, 42f, Offset(44f, 48f), Offset(70f, 62f), Offset(52f, 36f), Offset(56f, 20f), Offset(82f, 76f), Offset(88f, 92f))
                barbell(38f, 20f, 74f)
            }
            Figure.OVERHEAD -> {
                floor()
                figure(50f, 30f, Offset(50f, 36f), Offset(50f, 62f), Offset(62f, 26f), Offset(62f, 12f), Offset(46f, 78f), Offset(44f, 92f),
                    Offset(38f, 26f), Offset(38f, 12f), Offset(54f, 78f), Offset(56f, 92f))
                barbell(26f, 12f, 74f)
            }
            Figure.DIPS -> {
                line(22f, 40f, 22f, 92f, gear, stroke); line(78f, 40f, 78f, 92f, gear, stroke)
                line(14f, 40f, 30f, 40f, gear, stroke); line(70f, 40f, 86f, 40f, gear, stroke)
                figure(50f, 22f, Offset(50f, 28f), Offset(52f, 54f), Offset(62f, 42f), Offset(70f, 40f), Offset(48f, 70f), Offset(40f, 84f),
                    Offset(38f, 42f), Offset(30f, 40f))
            }
            Figure.PUSHUP -> {
                floor()
                figure(22f, 62f, Offset(30f, 66f), Offset(66f, 76f), Offset(34f, 80f), Offset(34f, 92f), Offset(80f, 82f), Offset(90f, 92f))
            }
            Figure.PULLUP -> {
                line(20f, 10f, 80f, 10f, gear, stroke)
                figure(50f, 30f, Offset(50f, 36f), Offset(50f, 60f), Offset(64f, 22f), Offset(66f, 10f), Offset(48f, 76f), Offset(52f, 90f),
                    Offset(36f, 22f), Offset(34f, 10f))
            }
            Figure.ROW -> {
                floor()
                figure(76f, 40f, Offset(68f, 44f), Offset(44f, 60f), Offset(64f, 60f), Offset(60f, 74f), Offset(40f, 76f), Offset(36f, 92f))
                barbell(48f, 74f, 72f)
            }
            Figure.LAT_PULL -> {
                floor(); line(50f, 8f, 50f, 20f, gear, thin); bench(34f, 66f, 62f)
                figure(50f, 34f, Offset(50f, 40f), Offset(50f, 62f), Offset(62f, 28f), Offset(64f, 20f), Offset(66f, 66f), Offset(66f, 92f),
                    Offset(38f, 28f), Offset(36f, 20f))
                barbell(30f, 20f, 70f)
            }
            Figure.SEATED_ROW -> {
                floor(); line(86f, 40f, 86f, 92f, gear, thin)
                figure(36f, 34f, Offset(36f, 40f), Offset(36f, 62f), Offset(52f, 52f), Offset(62f, 56f), Offset(56f, 66f), Offset(74f, 72f))
                line(62f, 56f, 86f, 56f, gear, thin)
            }
            Figure.DEADLIFT -> {
                floor()
                figure(70f, 34f, Offset(62f, 40f), Offset(38f, 62f), Offset(64f, 58f), Offset(64f, 84f), Offset(44f, 76f), Offset(44f, 92f))
                barbell(52f, 84f, 78f)
            }
            Figure.SQUAT -> {
                floor()
                figure(56f, 28f, Offset(52f, 34f), Offset(40f, 60f), Offset(62f, 40f), Offset(64f, 34f), Offset(56f, 72f), Offset(52f, 92f))
                barbell(38f, 34f, 70f)
            }
            Figure.LEG_PRESS -> {
                floor(); line(20f, 88f, 44f, 56f, gear, stroke); line(80f, 30f, 68f, 60f, gear, stroke)
                figure(34f, 62f, Offset(38f, 66f), Offset(54f, 80f), Offset(44f, 76f), Offset(40f, 84f), Offset(66f, 60f), Offset(74f, 44f))
            }
            Figure.LUNGE -> {
                floor()
                figure(48f, 20f, Offset(48f, 26f), Offset(50f, 54f), Offset(46f, 42f), Offset(44f, 56f), Offset(68f, 66f), Offset(70f, 92f),
                    knee2 = Offset(36f, 76f), foot2 = Offset(22f, 92f))
                dumbbell(44f, 58f)
            }
            Figure.LEG_MACHINE -> {
                floor(); bench(24f, 60f, 62f); line(24f, 62f, 24f, 30f, gear, stroke)
                figure(32f, 26f, Offset(32f, 32f), Offset(34f, 62f), Offset(42f, 44f), Offset(48f, 56f), Offset(60f, 62f), Offset(86f, 60f))
                line(84f, 52f, 88f, 68f, gear, stroke)
            }
            Figure.CALF -> {
                floor(); line(30f, 84f, 70f, 84f, gear, stroke); line(30f, 84f, 30f, 92f, gear, thin)
                figure(50f, 14f, Offset(50f, 20f), Offset(50f, 50f), Offset(56f, 36f), Offset(58f, 52f), Offset(50f, 68f), Offset(50f, 82f))
            }
            Figure.HIP_THRUST -> {
                floor(); bench(10f, 34f, 56f)
                figure(20f, 44f, Offset(28f, 50f), Offset(54f, 56f), Offset(40f, 56f), Offset(50f, 52f), Offset(68f, 74f), Offset(66f, 92f))
                barbell(54f, 44f, 54f, vertical = true)
            }
            Figure.CURL -> {
                floor()
                figure(50f, 14f, Offset(50f, 20f), Offset(50f, 52f), Offset(60f, 36f), Offset(62f, 22f), Offset(46f, 70f), Offset(44f, 92f),
                    knee2 = Offset(54f, 70f), foot2 = Offset(56f, 92f))
                barbell(46f, 22f, 78f)
            }
            Figure.CABLE_DOWN -> {
                floor(); line(74f, 6f, 74f, 92f, gear, thin); line(74f, 8f, 62f, 46f, gear, thin)
                figure(48f, 16f, Offset(48f, 22f), Offset(48f, 54f), Offset(56f, 36f), Offset(62f, 46f), Offset(46f, 72f), Offset(46f, 92f))
                line(56f, 46f, 68f, 46f, gear, stroke)
            }
            Figure.SKULL -> {
                floor(); bench(14f, 86f, 66f)
                figure(26f, 58f, Offset(34f, 60f), Offset(66f, 60f), Offset(44f, 42f), Offset(30f, 42f), Offset(80f, 74f), Offset(84f, 92f))
                barbell(20f, 42f, 40f)
            }
            Figure.LATERAL -> {
                floor()
                figure(50f, 14f, Offset(50f, 20f), Offset(50f, 52f), Offset(66f, 30f), Offset(82f, 32f), Offset(46f, 70f), Offset(44f, 92f),
                    Offset(34f, 30f), Offset(18f, 32f), Offset(54f, 70f), Offset(56f, 92f))
                dumbbell(84f, 32f); dumbbell(16f, 32f)
            }
            Figure.PLANK -> {
                floor()
                figure(20f, 64f, Offset(28f, 68f), Offset(64f, 74f), Offset(28f, 84f), Offset(40f, 92f), Offset(80f, 80f), Offset(92f, 92f))
            }
            Figure.CRUNCH -> {
                floor()
                figure(30f, 62f, Offset(36f, 68f), Offset(60f, 84f), Offset(30f, 72f), Offset(28f, 64f), Offset(72f, 66f), Offset(84f, 92f))
            }
            Figure.LEG_RAISE -> {
                floor()
                figure(18f, 84f, Offset(26f, 86f), Offset(56f, 88f), Offset(40f, 90f), Offset(52f, 92f), Offset(58f, 60f), Offset(60f, 34f))
            }
            Figure.GENERIC -> {
                dumbbell(50f, 50f)
                line(50f, 50f, 50f, 50f)
            }
        }
    }
}
