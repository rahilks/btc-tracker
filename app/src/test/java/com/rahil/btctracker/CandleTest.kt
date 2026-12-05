package com.rahil.btctracker

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class CandleTest {
    private fun t(iso: String) = Instant.parse(iso).toEpochMilli()
    private fun c(iso: String, o: Double, h: Double, l: Double, cl: Double) = Candle(t(iso), o, h, l, cl)

    @Test
    fun parsesOhlc() {
        val body = """{"data":{"id":1,"quotes":[
          {"timeOpen":"2026-11-06T00:00:00.000Z","quote":{"open":2.0,"high":4.0,"low":1.0,"close":3.0}},
          {"timeOpen":"2026-11-05T00:00:00.000Z","quote":{"open":80405.28,"high":80833.61,"low":75114.28,"close":75942.12}}
        ]},"status":{"error_code":"0","error_message":"SUCCESS"}}"""
        val cs = BtcApi.parseOhlc(body)
        assertEquals(c("2026-11-05T00:00:00Z", 80405.28, 80833.61, 75114.28, 75942.12), cs[0])
        assertEquals(t("2026-11-06T00:00:00Z"), cs[1].timeMillis)
    }

    @Test
    fun aggregatesFourHourCandles() {
        val hourly = listOf(
            c("2026-12-01T00:00:00Z", 10.0, 12.0, 9.0, 11.0),
            c("2026-12-01T01:00:00Z", 11.0, 15.0, 10.0, 14.0),
            c("2026-12-01T03:00:00Z", 14.0, 14.5, 8.0, 9.0),
            c("2026-12-01T04:00:00Z", 9.0, 10.0, 7.0, 8.0),
        )
        assertEquals(
            listOf(
                c("2026-12-01T00:00:00Z", 10.0, 15.0, 8.0, 9.0),
                c("2026-12-01T04:00:00Z", 9.0, 10.0, 7.0, 8.0),
            ),
            aggregate(hourly, Bucket.FOUR_HOURS),
        )
    }

    @Test
    fun weeksStartMondayAndMonthsStartOnThe1st() {
        // 2026-12-04 is a Friday; its week starts Monday 2026-11-30.
        assertEquals(t("2026-11-30T00:00:00Z"), Bucket.WEEK.start(t("2026-12-04T15:00:00Z")))
        assertEquals(t("2026-12-07T00:00:00Z"), Bucket.WEEK.end(t("2026-11-30T00:00:00Z")))
        assertEquals(t("2026-02-01T00:00:00Z"), Bucket.MONTH.start(t("2026-02-28T23:59:59Z")))
        assertEquals(t("2026-03-01T00:00:00Z"), Bucket.MONTH.end(t("2026-02-01T00:00:00Z")))
    }

    @Test
    fun liveCandleUpdatesCurrentPeriodOrOpensNext() {
        val cs = listOf(c("2026-12-05T00:00:00Z", 10.0, 12.0, 9.0, 11.0))
        // Same hour: fold in.
        assertEquals(
            listOf(c("2026-12-05T00:00:00Z", 10.0, 12.0, 8.0, 8.0)),
            mergeLiveCandle(cs, Bucket.HOUR, 8.0, t("2026-12-05T00:40:00Z")),
        )
        // Next hour: new candle opening at the previous close.
        assertEquals(
            cs + c("2026-12-05T01:00:00Z", 11.0, 13.0, 11.0, 13.0),
            mergeLiveCandle(cs, Bucket.HOUR, 13.0, t("2026-12-05T01:10:00Z")),
        )
        assertEquals(cs, mergeLiveCandle(cs, Bucket.HOUR, null, null))
    }
}
