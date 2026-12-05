package com.rahil.btctracker

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Candlestick chart: a wick from low to high and a body from open to close,
 * [upColor] when the close is at or above the open, else [downColor].
 * Touch to scrub: [onScrub] gets the touched candle, or null when released.
 */
@Composable
fun CandleChart(
    candles: List<Candle>,
    upColor: Color,
    downColor: Color,
    modifier: Modifier = Modifier,
    onScrub: (Candle?) -> Unit = {},
) {
    var touched by remember { mutableStateOf<Int?>(null) }

    Canvas(
        modifier
            .testTag("candle_chart")
            .scrubGestures(candles.size, ::slotIndexAt) { _, i ->
                touched = i
                onScrub(i?.let { candles.getOrNull(it) })
            }
    ) {
        if (candles.isEmpty()) return@Canvas
        val minP = candles.minOf { it.low }
        val maxP = candles.maxOf { it.high }
        val span = (maxP - minP).takeIf { it > 0 } ?: 1.0
        val pad = 8.dp.toPx()
        val h = size.height - pad * 2
        val slot = size.width / candles.size
        val bodyW = (slot * 0.7f).coerceAtLeast(1f)
        val wickW = (slot * 0.15f).coerceIn(1f, 1.5.dp.toPx())

        fun yOf(p: Double) = pad + ((maxP - p) / span * h).toFloat()

        candles.forEachIndexed { i, c ->
            val color = if (c.close >= c.open) upColor else downColor
            val cx = slot * i + slot / 2
            drawLine(color, Offset(cx, yOf(c.high)), Offset(cx, yOf(c.low)), strokeWidth = wickW)
            val top = yOf(maxOf(c.open, c.close))
            val bottom = yOf(minOf(c.open, c.close))
            drawRect(
                color,
                topLeft = Offset(cx - bodyW / 2, top),
                size = Size(bodyW, (bottom - top).coerceAtLeast(1f)),
            )
        }

        touched?.let { i ->
            val cx = slot * i + slot / 2
            drawLine(
                Color.Gray, Offset(cx, 0f), Offset(cx, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
        }
    }
}
