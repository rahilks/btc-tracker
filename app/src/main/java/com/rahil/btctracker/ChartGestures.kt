package com.rahil.btctracker

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The visible part of a chart, as fractions of all its data
 * (0 = oldest, 1 = newest). The full chart is 0..1.
 */
@Immutable
data class ZoomWindow(val start: Float = 0f, val end: Float = 1f) {
    val width: Float get() = end - start
    val isZoomed: Boolean get() = width < 0.999f

    /**
     * Zooms by [factor] (above 1 zooms in) and keeps the data under [focus]
     * (0..1 across the view) where it is. The window never gets narrower
     * than [minWidth] or wider than the whole chart.
     */
    fun zoom(factor: Float, focus: Float, minWidth: Float): ZoomWindow {
        if (factor <= 0f || factor.isNaN()) return this
        val f = focus.coerceIn(0f, 1f)
        val newWidth = (width / factor).coerceIn(minWidth.coerceIn(0f, 1f), 1f)
        val anchor = start + f * width
        val newStart = anchor - f * newWidth
        return ZoomWindow(newStart, newStart + newWidth).clamped()
    }

    /** Moves the window by [delta] of the whole chart (positive = later). */
    fun pan(delta: Float): ZoomWindow = ZoomWindow(start + delta, end + delta).clamped()

    /** Indices of the [count] items that fall inside the window. */
    fun visibleIndices(count: Int): IntRange {
        if (count <= 0) return IntRange.EMPTY
        if (!isZoomed) return 0 until count
        val from = floor(start * count).toInt().coerceIn(0, count - 1)
        val to = (ceil(end * count).toInt() - 1).coerceIn(from, count - 1)
        return from..to
    }

    private fun clamped(): ZoomWindow {
        val w = width.coerceIn(0f, 1f)
        return when {
            start < 0f -> ZoomWindow(0f, w)
            end > 1f -> ZoomWindow(1f - w, 1f)
            else -> this
        }
    }
}

/** Narrowest window for [count] items: at least [minVisible] of them stay on screen. */
fun minZoomWidth(count: Int, minVisible: Int = 12): Float =
    if (count <= minVisible) 1f else minVisible.toFloat() / count

/** [items] inside [window]. */
fun <T> List<T>.visibleIn(window: ZoomWindow): List<T> {
    val r = window.visibleIndices(size)
    return if (r.isEmpty()) emptyList() else subList(r.first, r.last + 1)
}

/** Index of the line point nearest x, for [count] points spread edge to edge. */
fun lineIndexAt(x: Float, width: Float, count: Int): Int {
    if (count < 2) return 0
    return Math.round(x / width * (count - 1)).coerceIn(0, count - 1)
}

/** Index of the candle under x, for [count] equal-width slots. */
fun slotIndexAt(x: Float, width: Float, count: Int): Int {
    if (count < 1) return 0
    return (x / width * count).toInt().coerceIn(0, count - 1)
}

/**
 * Pinch to zoom and drag to pan. [onZoom] gets the zoom factor and the pinch
 * centre (0..1 across the view); [onPan] gets the drag as a fraction of the
 * view's width (positive = finger moved right).
 */
fun Modifier.zoomGestures(
    onZoom: (factor: Float, focus: Float) -> Unit,
    onPan: (fraction: Float) -> Unit,
): Modifier = pointerInput(Unit) {
    detectTransformGestures { centroid, pan, zoom, _ ->
        val w = size.width.toFloat()
        if (w <= 0f) return@detectTransformGestures
        if (zoom != 1f) onZoom(zoom, centroid.x / w)
        if (pan.x != 0f) onPan(pan.x / w)
    }
}

/**
 * Tap, or long-press and drag, to scrub; double-tap calls [onDoubleTap].
 * [onScrub] gets the touch x and the item index under it, or (null, null)
 * on release. [key] should change whenever the drawn items change, so the
 * index always refers to what is on screen.
 */
fun Modifier.scrubGestures(
    key: Any?,
    count: Int,
    indexAt: (x: Float, width: Float, count: Int) -> Int = ::lineIndexAt,
    onDoubleTap: () -> Unit = {},
    onScrub: (x: Float?, index: Int?) -> Unit,
): Modifier = this
    .pointerInput(key) {
        detectTapGestures(
            onDoubleTap = { onDoubleTap() },
            onPress = { o ->
                onScrub(o.x, indexAt(o.x, size.width.toFloat(), count))
                tryAwaitRelease()
                onScrub(null, null)
            },
        )
    }
    .pointerInput(key) {
        detectDragGesturesAfterLongPress(
            onDrag = { change, _ ->
                change.consume()
                val x = change.position.x
                onScrub(x, indexAt(x, size.width.toFloat(), count))
            },
            onDragEnd = { onScrub(null, null) },
            onDragCancel = { onScrub(null, null) },
        )
    }
