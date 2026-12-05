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
    val points: List<PricePoint> = emptyList(),
    val livePrice: Double? = null,
    val lastUpdatedMillis: Long? = null,
    val loading: Boolean = true,
    val error: String? = null,
) {
    /** Points to draw: history, with the live price as the newest point. */
    val chartPoints: List<PricePoint>
        get() = mergeLive(points, livePrice, lastUpdatedMillis)

    /** Change over the selected range, in percent. */
    val changePercent: Double?
        get() {
            val pts = chartPoints
            if (pts.size < 2) return null
            val first = pts.first().price
            val last = pts.last().price
            return if (first == 0.0) null else (last - first) / first * 100
        }
}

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
        selectRange(PriceRange.ONE_DAY)
        viewModelScope.launch {
            while (isActive) {
                refreshLivePrice()
                delay(livePollMillis)
            }
        }
    }

    fun selectRange(range: PriceRange) {
        _state.update { it.copy(range = range, points = emptyList(), loading = true, error = null) }
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            while (isActive) {
                loadHistory(range)
                delay(historyRefreshMillis)
            }
        }
    }

    fun retry() {
        selectRange(_state.value.range)
        viewModelScope.launch { refreshLivePrice() }
    }

    private suspend fun loadHistory(range: PriceRange) {
        try {
            val pts = api.fetchHistory(range)
            _state.update {
                if (it.range != range) it else it.copy(points = pts, loading = false, error = null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                if (it.range != range) it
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
