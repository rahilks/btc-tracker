package com.rahil.btctracker

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Down-samples to at most [max] points so long ranges stay smooth to draw. */
fun downsample(points: List<PricePoint>, max: Int): List<PricePoint> {
    if (points.size <= max || max < 2) return points
    val step = (points.size - 1).toDouble() / (max - 1)
    return List(max) { i -> points[Math.round(i * step).toInt()] }
}

/**
 * Line chart with a gradient fill, drawn edge to edge from [points] (the
 * part of the chart that is visible). Touch to scrub: [onScrub] gets the
 * touched point, or null when released. Pinch, pan and double-tap are
 * reported through [onZoom], [onPan] and [onDoubleTap].
 */
@Composable
fun PriceChart(
    points: List<PricePoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    onScrub: (PricePoint?) -> Unit = {},
    onZoom: (factor: Float, focus: Float) -> Unit = { _, _ -> },
    onPan: (fraction: Float) -> Unit = {},
    onDoubleTap: () -> Unit = {},
) {
    val pts = remember(points) { downsample(points, 600) }
    var touchX by remember { mutableStateOf<Float?>(null) }
    val dotFill = MaterialTheme.colorScheme.background
    val guide = MaterialTheme.colorScheme.outline
    // The gesture detector lives across recompositions; always call the latest callbacks.
    val currentOnZoom by rememberUpdatedState(onZoom)
    val currentOnPan by rememberUpdatedState(onPan)

    Canvas(
        modifier
            .testTag("price_chart")
            .zoomGestures({ f, c -> currentOnZoom(f, c) }, { currentOnPan(it) })
            .scrubGestures(pts, pts.size, onDoubleTap = onDoubleTap) { x, i ->
                touchX = x
                onScrub(i?.let { pts.getOrNull(it) })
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

        // Mark the newest visible point.
        val lastI = pts.size - 1
        drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(xOf(lastI), yOf(pts[lastI].price)))

        touchX?.let { tx ->
            val i = lineIndexAt(tx, w, pts.size)
            val x = xOf(i)
            drawLine(
                guide, Offset(x, 0f), Offset(x, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
            drawCircle(dotFill, radius = 6.dp.toPx(), center = Offset(x, yOf(pts[i].price)))
            drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(x, yOf(pts[i].price)))
        }
    }
}
