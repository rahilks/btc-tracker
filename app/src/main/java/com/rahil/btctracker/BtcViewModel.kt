package com.rahil.btctracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class UiState(
    val range: PriceRange = PriceRange.ONE_DAY,
    val chartType: ChartType = ChartType.LINE,
    val points: List<PricePoint> = emptyList(),
    val candles: List<Candle> = emptyList(),
    val livePrice: Double? = null,
    val lastUpdatedMillis: Long? = null,
    val loading: Boolean = true,
    val error: String? = null,
) {
    /** Line points to draw: history, with the live price as the newest point. */
    val chartPoints: List<PricePoint>
        get() = mergeLive(points, livePrice, lastUpdatedMillis)

    /** Candles to draw: history, with the live price folded into the newest candle. */
    val chartCandles: List<Candle>
        get() = mergeLiveCandle(candles, range.bucket, livePrice, lastUpdatedMillis)

    /** True when the selected chart type has enough data to draw. */
    val hasChart: Boolean
        get() = when (chartType) {
            ChartType.LINE -> chartPoints.size >= 2
            ChartType.CANDLES -> chartCandles.isNotEmpty()
        }

    /** Lowest and highest price in the selected chart, or null without data. */
    val lowHigh: Pair<Double, Double>?
        get() = when (chartType) {
            ChartType.LINE -> lowHighOfPoints(chartPoints)
            ChartType.CANDLES -> lowHighOfCandles(chartCandles)
        }

    /** Change over the selected range, in percent. */
    val changePercent: Double?
        get() {
            val (first, last) = when (chartType) {
                ChartType.LINE -> {
                    val pts = chartPoints
                    if (pts.size < 2) return null
                    pts.first().price to pts.last().price
                }
                ChartType.CANDLES -> {
                    val cs = chartCandles
                    if (cs.isEmpty()) return null
                    cs.first().open to cs.last().close
                }
            }
            return if (first == 0.0) null else (last - first) / first * 100
        }
}

/** Lowest and highest price of [points], or null with fewer than two. */
fun lowHighOfPoints(points: List<PricePoint>): Pair<Double, Double>? =
    points.takeIf { it.size >= 2 }?.let { pts -> pts.minOf { it.price } to pts.maxOf { it.price } }

/** Lowest low and highest high of [candles], or null when empty. */
fun lowHighOfCandles(candles: List<Candle>): Pair<Double, Double>? =
    candles.takeIf { it.isNotEmpty() }?.let { cs -> cs.minOf { it.low } to cs.maxOf { it.high } }

/** Appends the live price to [history] when it is newer than its last point. */
fun mergeLive(history: List<PricePoint>, live: Double?, liveTime: Long?): List<PricePoint> {
    if (live == null || liveTime == null) return history
    val last = history.lastOrNull()
    if (last != null && liveTime <= last.timeMillis) return history
    return history + PricePoint(liveTime, live)
}

class BtcViewModel(
    private val api: PriceSource = BtcApi(),
    private val livePollMillis: Long = 15_000,
    private val historyRefreshMillis: Long = 5 * 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var historyJob: Job? = null

    init {
        reloadHistory()
        viewModelScope.launch {
            while (isActive) {
                refreshLivePrice()
                delay(livePollMillis)
            }
        }
    }

    fun selectRange(range: PriceRange) {
        _state.update { it.copy(range = range) }
        reloadHistory()
    }

    fun selectChartType(type: ChartType) {
        if (_state.value.chartType == type) return
        _state.update { it.copy(chartType = type) }
        reloadHistory()
    }

    fun retry() {
        reloadHistory()
        viewModelScope.launch { refreshLivePrice() }
    }

    private fun reloadHistory() {
        _state.update { it.copy(points = emptyList(), candles = emptyList(), loading = true, error = null) }
        val range = _state.value.range
        val type = _state.value.chartType
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            while (isActive) {
                loadHistory(range, type)
                delay(historyRefreshMillis)
            }
        }
    }

    private suspend fun loadHistory(range: PriceRange, type: ChartType) {
        fun UiState.isCurrent() = this.range == range && this.chartType == type
        try {
            when (type) {
                ChartType.LINE -> {
                    val pts = api.fetchHistory(range)
                    _state.update { if (!it.isCurrent()) it else it.copy(points = pts, loading = false, error = null) }
                }
                ChartType.CANDLES -> {
                    val cs = api.fetchCandles(range)
                    _state.update { if (!it.isCurrent()) it else it.copy(candles = cs, loading = false, error = null) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                if (!it.isCurrent()) it
                else it.copy(loading = false, error = "Couldn't load chart: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private suspend fun refreshLivePrice() {
        try {
            val price = api.fetchCurrentPrice()
            _state.update { it.copy(livePrice = price, lastUpdatedMillis = clock()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(error = it.error ?: "Couldn't load live price: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }
}
