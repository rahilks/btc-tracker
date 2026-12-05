package com.rahil.btctracker

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Captures the README screenshots with live data. Skipped unless run with
 * `-Pandroid.testInstrumentationRunnerArguments.screenshots=true`; the images
 * land in the app's external files dir under screenshots/.
 */
@RunWith(AndroidJUnit4::class)
class ReadmeScreenshots {
    @get:Rule val rule = createComposeRule()

    @Test
    fun capture() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("screenshots") == "true")
        rule.setContent { BtcApp(initialMode = ThemeMode.DARK, vm = BtcViewModel()) }

        fun waitForChart(tag: String) {
            rule.waitUntil(90_000) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
            rule.waitUntil(30_000) { rule.onAllNodes(hasTestTag("change")).fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
        }
        fun range(label: String, tag: String) {
            rule.onNodeWithTag("range_$label").performClick()
            waitForChart(tag)
        }
        fun pinchOut(tag: String) = rule.onNodeWithTag(tag).performTouchInput {
            // Zoom ~3x on the right third, where the recent action is.
            val c = Offset(width * 0.7f, height / 2f)
            pinch(c - Offset(60f, 0f), c - Offset(180f, 0f), c + Offset(60f, 0f), c + Offset(180f, 0f), 500)
        }
        fun pressAndShoot(tag: String, xFraction: Float, name: String) {
            rule.onNodeWithTag(tag).performTouchInput { down(Offset(width * xFraction, height / 2f)) }
            rule.waitForIdle()
            rule.saveScreenshot(name)
            rule.onNodeWithTag(tag).performTouchInput { up() }
            rule.waitForIdle()
        }

        // Dark mode: line
        waitForChart("price_chart")
        rule.saveScreenshot("line-1d")
        pressAndShoot("price_chart", 0.45f, "line-scrub")
        range("1Y", "price_chart")
        pinchOut("price_chart"); rule.waitForIdle()
        rule.saveScreenshot("line-zoomed")

        // Dark mode: candles
        rule.onNodeWithTag("type_candles").performClick()
        range("1D", "candle_chart")
        rule.saveScreenshot("candles-1d")
        pressAndShoot("candle_chart", 0.55f, "candles-scrub")
        range("1M", "candle_chart")
        pinchOut("candle_chart"); rule.waitForIdle()
        rule.saveScreenshot("candles-zoomed")

        // Light mode
        rule.onNodeWithTag("theme_toggle").performClick()
        range("6M", "candle_chart")
        rule.saveScreenshot("light-candles-6m")
        rule.onNodeWithTag("type_line").performClick()
        range("All", "price_chart")
        rule.saveScreenshot("light-line-all")
    }
}
