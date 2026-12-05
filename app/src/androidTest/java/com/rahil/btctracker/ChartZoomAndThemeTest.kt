package com.rahil.btctracker

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Deterministic data: price rises by $1 per point, so the visible low/high reveal the zoom. */
private class FakeSource : PriceSource {
    override suspend fun fetchCurrentPrice() = 300.0
    override suspend fun fetchHistory(range: PriceRange) =
        List(200) { PricePoint(it * 1000L, 100.0 + it) }
    override suspend fun fetchCandles(range: PriceRange) =
        List(60) { Candle(it * 3_600_000L, 100.0 + it, 101.5 + it, 99.5 + it, 100.5 + it) }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ChartZoomAndThemeTest {
    @get:Rule val rule = createComposeRule()

    private fun start(mode: ThemeMode = ThemeMode.DARK, onModeChange: (ThemeMode) -> Unit = {}) {
        rule.setContent { BtcApp(initialMode = mode, onModeChange = onModeChange, vm = BtcViewModel(FakeSource())) }
    }

    private fun pinchOut(tag: String) = rule.onNodeWithTag(tag).performTouchInput {
        pinch(
            start0 = center - Offset(40f, 0f), end0 = center - Offset(width * 0.45f, 0f),
            start1 = center + Offset(40f, 0f), end1 = center + Offset(width * 0.45f, 0f),
            durationMillis = 500,
        )
    }

    @Test
    fun lineChart_pinchZooms_dragPans_doubleTapResets() {
        start()
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("price_chart")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Low $100.00").assertExists()
        rule.onNodeWithTag("reset_zoom").assertDoesNotExist()

        pinchOut("price_chart")
        rule.waitForIdle()
        rule.onNodeWithTag("reset_zoom").assertExists()
        val zoomedLow = dollars(rule.textStartingWith("Low "))
        val zoomedHigh = dollars(rule.textStartingWith("High "))
        assertTrue("zoom should hide the oldest prices, low was $zoomedLow", zoomedLow > 100.0)
        assertTrue("zoom should narrow the range", zoomedHigh - zoomedLow < 150.0)
        rule.saveScreenshot("test-line-zoomed")

        // Dragging right shows earlier (lower) prices.
        rule.onNodeWithTag("price_chart").performTouchInput { swipeRight(durationMillis = 300) }
        rule.waitForIdle()
        val pannedLow = dollars(rule.textStartingWith("Low "))
        assertTrue("pan should move to earlier prices: $pannedLow vs $zoomedLow", pannedLow < zoomedLow)

        rule.onNodeWithTag("price_chart").performTouchInput { doubleClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("reset_zoom").assertDoesNotExist()
        rule.onNodeWithText("Low $100.00").assertExists()
    }

    @Test
    fun candleChart_pinchZooms_resetChipResets() {
        start()
        rule.onNodeWithTag("type_candles").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("candle_chart")).fetchSemanticsNodes().isNotEmpty() }
        val fullLow = dollars(rule.textStartingWith("Low "))
        assertEquals(99.5, fullLow, 0.001)

        pinchOut("candle_chart")
        rule.waitForIdle()
        rule.onNodeWithTag("reset_zoom").assertExists()
        assertTrue(dollars(rule.textStartingWith("Low ")) > fullLow)
        rule.saveScreenshot("test-candles-zoomed")

        rule.onNodeWithTag("reset_zoom").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("reset_zoom").assertDoesNotExist()
        assertEquals(fullLow, dollars(rule.textStartingWith("Low ")), 0.001)
    }

    @Test
    fun themeToggle_switchesBetweenLightAndDark() {
        var saved: ThemeMode? = null
        start(ThemeMode.LIGHT) { saved = it }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("price_chart")).fetchSemanticsNodes().isNotEmpty() }

        val light = rule.saveScreenshot("test-light")
        assertEquals(android.graphics.Color.WHITE, light.getPixel(2, light.height / 2))
        rule.onNodeWithContentDescription("Switch to dark mode").assertExists()

        rule.onNodeWithTag("theme_toggle").performClick()
        rule.waitForIdle()
        val dark = rule.saveScreenshot("test-dark")
        assertEquals(0xFF0E1117.toInt(), dark.getPixel(2, dark.height / 2))
        assertEquals(ThemeMode.DARK, saved)
        rule.onNodeWithContentDescription("Switch to light mode").assertExists()

        rule.onNodeWithTag("theme_toggle").performClick()
        rule.waitForIdle()
        assertEquals(ThemeMode.LIGHT, saved)
    }
}
