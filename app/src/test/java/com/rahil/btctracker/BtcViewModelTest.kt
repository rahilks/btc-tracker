package com.rahil.btctracker

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class BtcViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)

    private class FakeSource : PriceSource {
        var price = 100.0
        var failHistory = false
        val requested = mutableListOf<PriceRange>()
        override suspend fun fetchCurrentPrice() = price
        override suspend fun fetchHistory(range: PriceRange): List<PricePoint> {
            requested += range
            if (failHistory) throw IOException("boom")
            return listOf(PricePoint(1, 50.0), PricePoint(2, 80.0))
        }
        val candleRequests = mutableListOf<PriceRange>()
        override suspend fun fetchCandles(range: PriceRange): List<Candle> {
            candleRequests += range
            return listOf(Candle(0, 40.0, 60.0, 30.0, 50.0))
        }
    }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsHistoryAndLivePriceAndPolls() {
        val fake = FakeSource()
        var now = 10L
        val vm = BtcViewModel(fake, livePollMillis = 15_000, clock = { now })
        scope.runCurrent()

        val s = vm.state.value
        assertFalse(s.loading)
        assertEquals(PriceRange.ONE_DAY, s.range)
        assertEquals(100.0, s.livePrice!!, 0.0)
        // 50 -> 100 (live appended) = +100%
        assertEquals(3, s.chartPoints.size)
        assertEquals(100.0, s.changePercent!!, 1e-9)

        fake.price = 120.0
        now = 20L
        scope.advanceTimeBy(15_001)
        assertEquals(120.0, vm.state.value.livePrice!!, 0.0)
    }

    @Test
    fun selectRangeFetchesThatRange() {
        val fake = FakeSource()
        val vm = BtcViewModel(fake)
        scope.runCurrent()
        PriceRange.entries.forEach { vm.selectRange(it); scope.runCurrent() }
        assertEquals(listOf(PriceRange.ONE_DAY) + PriceRange.entries, fake.requested)
        assertEquals(PriceRange.ALL, vm.state.value.range)
    }

    @Test
    fun historyErrorIsReported() {
        val fake = FakeSource().apply { failHistory = true }
        val vm = BtcViewModel(fake)
        scope.runCurrent()
        assertNotNull(vm.state.value.error)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun candlesModeFetchesCandlesAndFoldsInLivePrice() {
        val fake = FakeSource()
        // Live time 30 min into the first (hourly) candle's period.
        val vm = BtcViewModel(fake, clock = { 30 * 60_000L })
        scope.runCurrent()
        vm.selectChartType(ChartType.CANDLES)
        scope.runCurrent()

        val s = vm.state.value
        assertEquals(listOf(PriceRange.ONE_DAY), fake.candleRequests)
        assertEquals(1, s.chartCandles.size)
        // Live price 100 becomes the close and the new high.
        assertEquals(Candle(0, 40.0, 100.0, 30.0, 100.0), s.chartCandles.single())
        assertEquals(30.0 to 100.0, s.lowHigh)
        assertEquals(150.0, s.changePercent!!, 1e-9)

        vm.selectRange(PriceRange.ONE_YEAR)
        scope.runCurrent()
        assertEquals(listOf(PriceRange.ONE_DAY, PriceRange.ONE_YEAR), fake.candleRequests)
    }
}
