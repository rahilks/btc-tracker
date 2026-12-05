package com.rahil.btctracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Down-samples to at most [max] points so long ranges stay smooth to draw. */
fun downsample(points: List<PricePoint>, max: Int): List<PricePoint> {
    if (points.size <= max || max < 2) return points
    val step = (points.size - 1).toDouble() / (max - 1)
    return List(max) { i -> points[Math.round(i * step).toInt()] }
}

/**
 * Line chart with a gradient fill. Touch (tap, or long-press and drag) to scrub:
 * [onScrub] gets the touched point, or null when released.
 */
@Composable
fun PriceChart(
    points: List<PricePoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    onScrub: (PricePoint?) -> Unit = {},
) {
    val pts = remember(points) { downsample(points, 600) }
    var touchX by remember { mutableStateOf<Float?>(null) }

    fun indexAt(x: Float, width: Float): Int {
        if (pts.size < 2) return 0
        return (x / width * (pts.size - 1)).toInt().coerceIn(0, pts.size - 1)
    }

    Canvas(
        modifier
            .testTag("price_chart")
            .pointerInput(pts) {
                detectTapGestures(
                    onPress = { o ->
                        touchX = o.x
                        onScrub(pts.getOrNull(indexAt(o.x, size.width.toFloat())))
                        tryAwaitRelease()
                        touchX = null
                        onScrub(null)
                    }
                )
            }
            .pointerInput(pts) {
                detectDragGesturesAfterLongPress(
                    onDrag = { change, _ ->
                        touchX = change.position.x
                        onScrub(pts.getOrNull(indexAt(change.position.x, size.width.toFloat())))
                    },
                    onDragEnd = { touchX = null; onScrub(null) },
                    onDragCancel = { touchX = null; onScrub(null) },
                )
            }
    ) {
        if (pts.size < 2) return@Canvas
        val minP = pts.minOf { it.price }
        val maxP = pts.maxOf { it.price }
        val span = (maxP - minP).takeIf { it > 0 } ?: 1.0
        val pad = 8.dp.toPx()
        val h = size.height - pad * 2
        val w = size.width

        fun xOf(i: Int) = i * w / (pts.size - 1)
        fun yOf(p: Double) = pad + ((maxP - p) / span * h).toFloat()

        val line = Path().apply {
            pts.forEachIndexed { i, p -> if (i == 0) moveTo(xOf(i), yOf(p.price)) else lineTo(xOf(i), yOf(p.price)) }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(w, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(line, lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Pulsing-dot stand-in: mark the newest point.
        val lastI = pts.size - 1
        drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(xOf(lastI), yOf(pts[lastI].price)))

        touchX?.let { tx ->
            val i = indexAt(tx, w)
            val x = xOf(i)
            drawLine(
                Color.Gray, Offset(x, 0f), Offset(x, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
            drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(x, yOf(pts[i].price)))
            drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(x, yOf(pts[i].price)))
        }
    }
}
