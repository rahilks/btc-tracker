package com.rahil.btctracker

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = ThemePrefs(this)
        setContent {
            BtcApp(
                initialMode = prefs.mode,
                onModeChange = { prefs.mode = it },
                onDarkChanged = { dark ->
                    // Status/navigation bar icons follow the app's theme, not the phone's.
                    val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                },
            )
        }
    }
}

/**
 * The whole app: theme (following the phone until the user picks one with
 * the toggle) around the price screen.
 */
@Composable
fun BtcApp(
    initialMode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit = {},
    onDarkChanged: (Boolean) -> Unit = {},
    vm: BtcViewModel = viewModel(),
) {
    var mode by remember { mutableStateOf(initialMode) }
    val dark = mode.isDark(isSystemInDarkTheme())
    LaunchedEffect(dark) { onDarkChanged(dark) }

    BtcTheme(dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BtcScreen(
                dark = dark,
                onToggleTheme = {
                    mode = if (dark) ThemeMode.LIGHT else ThemeMode.DARK
                    onModeChange(mode)
                },
                vm = vm,
            )
        }
    }
}

private val usd: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)

/** Whole dollars for big prices; cents (or finer) for early-history prices. */
private fun compactUsd(p: Double): String = when {
    p >= 1000 -> "$" + String.format(Locale.US, "%,.0f", p)
    p >= 1 -> "$" + String.format(Locale.US, "%,.2f", p)
    else -> "$" + String.format(Locale.US, "%.4f", p)
}

private fun formatTime(millis: Long, range: PriceRange, candle: Boolean = false): String {
    val pattern = when {
        range == PriceRange.ALL && candle -> "MMM yyyy"
        range == PriceRange.ONE_DAY || range == PriceRange.ONE_MONTH && candle -> "MMM d, h:mm a"
        else -> "MMM d, yyyy"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

@Composable
private fun ChartTypeToggle(selected: ChartType, onSelect: (ChartType) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChartType.entries.forEach { t ->
            FilterChip(
                selected = t == selected,
                onClick = { onSelect(t) },
                label = { Text(if (t == ChartType.LINE) "Line" else "Candles", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.secondaryContainer,
                    selectedLabelColor = colors.onSecondaryContainer,
                    labelColor = colors.onSurfaceVariant,
                ),
                modifier = Modifier
                    .height(30.dp)
                    .testTag("type_${t.name.lowercase()}"),
            )
        }
    }
}

@Composable
fun BtcScreen(
    dark: Boolean,
    onToggleTheme: () -> Unit,
    vm: BtcViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var scrubPoint by remember { mutableStateOf<PricePoint?>(null) }
    var scrubCandle by remember { mutableStateOf<Candle?>(null) }
    // The zoom resets whenever the range or chart type changes.
    var zoom by remember(state.range, state.chartType) { mutableStateOf(ZoomWindow()) }

    val allPoints = state.chartPoints
    val allCandles = state.chartCandles
    val itemCount = if (state.chartType == ChartType.LINE) allPoints.size else allCandles.size
    val visiblePoints = allPoints.visibleIn(zoom)
    val visibleCandles = allCandles.visibleIn(zoom)

    val onZoom: (Float, Float) -> Unit = { factor, focus ->
        zoom = zoom.zoom(factor, focus, minZoomWidth(itemCount))
    }
    // Dragging right shows earlier data.
    val onPan: (Float) -> Unit = { fraction -> zoom = zoom.pan(-fraction * zoom.width) }
    val onResetZoom: () -> Unit = { zoom = ZoomWindow() }

    val change = state.changePercent
    val color = if ((change ?: 0.0) >= 0) Up else Down

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Bitcoin · BTC", color = colors.onSurfaceVariant, fontSize = 16.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChartTypeToggle(state.chartType) {
                    scrubPoint = null; scrubCandle = null
                    vm.selectChartType(it)
                }
                ThemeToggleButton(dark, onToggleTheme)
            }
        }
        Spacer(Modifier.height(4.dp))

        val shownPrice = scrubCandle?.close ?: scrubPoint?.price ?: state.livePrice
            ?: allPoints.lastOrNull()?.price ?: allCandles.lastOrNull()?.close
        Text(
            shownPrice?.let(usd::format) ?: "—",
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            modifier = Modifier.testTag("price"),
        )
        val sc = scrubCandle
        val sp = scrubPoint
        when {
            sc != null -> {
                Text(formatTime(sc.timeMillis, state.range, candle = true), color = colors.onSurfaceVariant)
                Text(
                    "O ${compactUsd(sc.open)}  H ${compactUsd(sc.high)}  L ${compactUsd(sc.low)}  C ${compactUsd(sc.close)}",
                    color = if (sc.close >= sc.open) Up else Down,
                    fontSize = 13.sp,
                    modifier = Modifier.testTag("ohlc"),
                )
            }
            sp != null -> Text(formatTime(sp.timeMillis, state.range), color = colors.onSurfaceVariant)
            else -> change?.let {
                Text(
                    String.format(Locale.US, "%s%,.2f%% (%s)", if (it >= 0) "▲ " else "▼ ", kotlin.math.abs(it), state.range.label),
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("change"),
                )
            }
        }
        state.lastUpdatedMillis?.let {
            Text(
                "Live · updated " + SimpleDateFormat("h:mm:ss a", Locale.getDefault()).format(Date(it)),
                color = colors.onSurfaceVariant, fontSize = 12.sp,
            )
        }

        Spacer(Modifier.height(24.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.hasChart && state.chartType == ChartType.LINE -> PriceChart(
                    points = visiblePoints,
                    lineColor = color,
                    modifier = Modifier.fillMaxSize(),
                    onScrub = { scrubPoint = it },
                    onZoom = onZoom,
                    onPan = onPan,
                    onDoubleTap = onResetZoom,
                )
                state.hasChart -> CandleChart(
                    candles = visibleCandles,
                    upColor = Up,
                    downColor = Down,
                    modifier = Modifier.fillMaxSize(),
                    onScrub = { scrubCandle = it },
                    onZoom = onZoom,
                    onPan = onPan,
                    onDoubleTap = onResetZoom,
                )
                state.loading -> CircularProgressIndicator(color = BtcOrange)
            }
            if (state.error != null && !state.hasChart) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.error!!, color = Down)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = vm::retry,
                        colors = ButtonDefaults.buttonColors(containerColor = BtcOrange, contentColor = colors.onPrimary),
                    ) { Text("Retry") }
                }
            }
            if (zoom.isZoomed && state.hasChart) {
                AssistChip(
                    onClick = onResetZoom,
                    label = { Text("Reset zoom", fontSize = 12.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = colors.secondaryContainer,
                        labelColor = colors.onSecondaryContainer,
                    ),
                    border = null,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("reset_zoom"),
                )
            }
        }

        // Low/high of what is on screen, so it matches the zoomed chart.
        val lowHigh = if (state.chartType == ChartType.LINE) lowHighOfPoints(visiblePoints)
        else lowHighOfCandles(visibleCandles)
        lowHigh?.let { (low, high) ->
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Low " + usd.format(low), color = colors.onSurfaceVariant, fontSize = 13.sp)
                Text("High " + usd.format(high), color = colors.onSurfaceVariant, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            PriceRange.entries.forEach { r ->
                FilterChip(
                    selected = r == state.range,
                    onClick = { scrubPoint = null; scrubCandle = null; vm.selectRange(r) },
                    label = { Text(r.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BtcOrange,
                        selectedLabelColor = colors.onPrimary,
                        labelColor = colors.onSurfaceVariant,
                    ),
                    modifier = Modifier.testTag("range_${r.label}"),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Pinch to zoom · double-tap to reset · Data: CoinMarketCap",
            color = colors.outline, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}
