package com.rahil.btctracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomWindowTest {
    private val eps = 1e-5f

    @Test
    fun fullWindowShowsEverything() {
        val w = ZoomWindow()
        assertFalse(w.isZoomed)
        assertEquals(0 until 50, w.visibleIndices(50))
        assertEquals(IntRange.EMPTY, w.visibleIndices(0))
    }

    @Test
    fun zoomKeepsTheFocusPointInPlace() {
        // Zoom 2x around the middle: 0.25..0.75.
        val w = ZoomWindow().zoom(2f, 0.5f, 0.01f)
        assertEquals(0.25f, w.start, eps)
        assertEquals(0.75f, w.end, eps)
        assertTrue(w.isZoomed)
        // Zoom 2x at the right edge keeps the newest data in view.
        val right = ZoomWindow().zoom(2f, 1f, 0.01f)
        assertEquals(0.5f, right.start, eps)
        assertEquals(1f, right.end, eps)
    }

    @Test
    fun zoomIsLimitedBothWays() {
        val tight = ZoomWindow().zoom(1000f, 0.5f, minZoomWidth(100))
        assertEquals(0.12f, tight.width, eps)
        val out = ZoomWindow(0.4f, 0.6f).zoom(0.01f, 0.5f, 0.01f)
        assertEquals(ZoomWindow(0f, 1f), out)
        assertEquals(1f, minZoomWidth(5), eps)
    }

    @Test
    fun panStopsAtTheEdges() {
        val w = ZoomWindow(0.4f, 0.6f)
        assertEquals(0.5f, w.pan(0.1f).start, eps)
        assertEquals(ZoomWindow(0.8f, 1f).start, w.pan(5f).start, eps)
        assertEquals(1f, w.pan(5f).end, eps)
        assertEquals(0f, w.pan(-5f).start, eps)
        assertEquals(0.2f, w.pan(-5f).width, eps)
    }

    @Test
    fun visibleSliceMatchesTheWindow() {
        val items = (0 until 100).toList()
        assertEquals((25 until 75).toList(), items.visibleIn(ZoomWindow(0.25f, 0.75f)))
        assertEquals(items, items.visibleIn(ZoomWindow()))
    }
}
