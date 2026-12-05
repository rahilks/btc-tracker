package com.rahil.btctracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class BtcApiParsingTest {

    @Test
    fun parsesCurrentPrice() {
        val body = """{"data":[{"id":1,"price":44727.19591852908}],"status":{"timestamp":"2026-12-05T01:10:26.397Z","error_code":"0","error_message":"","elapsed":5,"credit_count":1}}"""
        assertEquals(44727.19591852908, BtcApi.parseCurrentPrice(body), 1e-9)
    }

    @Test
    fun currentPriceErrorStatusThrows() {
        val body = """{"status":{"error_code":"500","error_message":"The system is busy, please try again later!"}}"""
        val e = assertThrows(IOException::class.java) { BtcApi.parseCurrentPrice(body) }
        assertEquals("The system is busy, please try again later!", e.message)
    }

    @Test
    fun parsesHistorySortedByTime() {
        val body = """{"data":{"points":{
            "1796346600":{"v":[53490.88,1,2,1,3],"c":[53490.88,1,2]},
            "1796346300":{"v":[52945.27,1,2,1,3],"c":[52945.27,1,2]},
            "junk":{"v":[1]}
        }},"status":{"error_code":"0","error_message":"SUCCESS"}}"""
        val pts = BtcApi.parseHistory(body)
        assertEquals(listOf(1796346300_000L, 1796346600_000L), pts.map { it.timeMillis })
        assertEquals(52945.27, pts[0].price, 1e-9)
    }

    @Test
    fun sixMonthsKeepsOnlyLast183Days() {
        val day = TimeUnit.DAYS.toMillis(1)
        val year = (0..365).map { PricePoint(it * day, it.toDouble()) }
        val trimmed = PriceRange.SIX_MONTHS.trim(year)
        assertEquals(184, trimmed.size)
        assertEquals(182L * day, trimmed.first().timeMillis)
        assertEquals(year, PriceRange.ONE_YEAR.trim(year))
    }

    @Test
    fun downsampleKeepsEndpoints() {
        val pts = (0 until 5000).map { PricePoint(it.toLong(), it.toDouble()) }
        val d = downsample(pts, 600)
        assertEquals(600, d.size)
        assertEquals(pts.first(), d.first())
        assertEquals(pts.last(), d.last())
    }

    @Test
    fun mergeLiveAppendsOnlyNewerPrice() {
        val h = listOf(PricePoint(1000, 1.0), PricePoint(2000, 2.0))
        assertEquals(3, mergeLive(h, 3.0, 3000).size)
        assertEquals(h, mergeLive(h, 3.0, 1500))
        assertEquals(h, mergeLive(h, null, null))
    }

    @Test
    fun changePercentNeedsTwoPoints() {
        assertEquals(null, UiState(livePrice = 5.0, lastUpdatedMillis = 1).changePercent)
        val s = UiState(points = listOf(PricePoint(0, 100.0)), livePrice = 50.0, lastUpdatedMillis = 1)
        assertEquals(-50.0, s.changePercent!!, 1e-9)
    }
}
