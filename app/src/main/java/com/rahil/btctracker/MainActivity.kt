package com.rahil.btctracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

private val Up = Color(0xFF16C784)
private val Down = Color(0xFFEA3943)
private val BtcOrange = Color(0xFFF7931A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = BtcOrange)) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0E1117)) {
                    BtcScreen()
                }
            }
        }
    }
}

private val usd: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)

private fun formatTime(millis: Long, range: PriceRange): String {
    val pattern = if (range == PriceRange.ONE_DAY) "MMM d, h:mm a" else "MMM d, yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

@Composable
fun BtcScreen(vm: BtcViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var scrub by remember { mutableStateOf<PricePoint?>(null) }
    val chartPoints = state.chartPoints
    val change = state.changePercent
    val color = if ((change ?: 0.0) >= 0) Up else Down

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(20.dp)
    ) {
        Text("Bitcoin · BTC", color = Color.Gray, fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))

        val shownPrice = scrub?.price ?: state.livePrice ?: chartPoints.lastOrNull()?.price
        Text(
            shownPrice?.let(usd::format) ?: "—",
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.testTag("price"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (scrub != null) {
                Text(formatTime(scrub!!.timeMillis, state.range), color = Color.Gray)
            } else {
                change?.let {
                    Text(
                        String.format(Locale.US, "%s%,.2f%% (%s)", if (it >= 0) "▲ " else "▼ ", kotlin.math.abs(it), state.range.label),
                        color = color,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("change"),
                    )
                }
            }
        }
        state.lastUpdatedMillis?.let {
            Text(
                "Live · updated " + SimpleDateFormat("h:mm:ss a", Locale.getDefault()).format(Date(it)),
                color = Color.Gray, fontSize = 12.sp,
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
                state.loading && chartPoints.size < 2 -> CircularProgressIndicator(color = BtcOrange)
                chartPoints.size >= 2 -> PriceChart(
                    points = chartPoints,
                    lineColor = color,
                    modifier = Modifier.fillMaxSize(),
                    onScrub = { scrub = it },
                )
            }
            if (state.error != null && chartPoints.size < 2) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.error!!, color = Down)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = vm::retry) { Text("Retry") }
                }
            }
        }

        if (chartPoints.size >= 2) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Low " + usd.format(chartPoints.minOf { it.price }), color = Color.Gray, fontSize = 13.sp)
                Text("High " + usd.format(chartPoints.maxOf { it.price }), color = Color.Gray, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            PriceRange.entries.forEach { r ->
                FilterChip(
                    selected = r == state.range,
                    onClick = { scrub = null; vm.selectRange(r) },
                    label = { Text(r.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BtcOrange,
                        selectedLabelColor = Color.Black,
                        labelColor = Color.LightGray,
                    ),
                    modifier = Modifier.testTag("range_${r.label}"),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Data: CoinMarketCap",
            color = Color.DarkGray, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}
