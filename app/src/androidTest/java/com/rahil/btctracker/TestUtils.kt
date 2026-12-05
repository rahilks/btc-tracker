package com.rahil.btctracker

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Text of the node whose text starts with [prefix], e.g. "Low $1,234.00". */
fun ComposeContentTestRule.textStartingWith(prefix: String): String =
    onNodeWithText(prefix, substring = true).fetchSemanticsNode()
        .config[SemanticsProperties.Text].joinToString("") { it.text }

/** "Low $1,234.50" -> 1234.5 */
fun dollars(text: String): Double = text.substringAfter('$').replace(",", "").toDouble()

/** Saves the screen to the app's external files dir (adb-pullable) and returns the bitmap. */
fun ComposeContentTestRule.saveScreenshot(name: String): Bitmap {
    val bmp = onRoot().captureToImage().asAndroidBitmap()
    val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("screenshots")!!
    File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return bmp
}
