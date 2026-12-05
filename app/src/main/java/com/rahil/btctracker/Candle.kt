package com.rahil.btctracker

import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** One OHLC candle; [timeMillis] is when its period opens. */
data class Candle(
    val timeMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
)

enum class ChartType { LINE, CANDLES }

/** Candle period. Periods are aligned in UTC, like CoinMarketCap's own candles. */
enum class Bucket {
    HOUR, FOUR_HOURS, DAY, WEEK, MONTH;

    /** Start of the period that contains [t]. */
    fun start(t: Long): Long = when (this) {
        HOUR -> floorTo(t, TimeUnit.HOURS.toMillis(1))
        FOUR_HOURS -> floorTo(t, TimeUnit.HOURS.toMillis(4))
        DAY -> floorTo(t, TimeUnit.DAYS.toMillis(1))
        // Epoch day 0 was a Thursday; shift so weeks start on Monday.
        WEEK -> floorTo(t - MONDAY_SHIFT, TimeUnit.DAYS.toMillis(7)) + MONDAY_SHIFT
        MONTH -> ZonedDateTime.ofInstant(Instant.ofEpochMilli(t), ZoneOffset.UTC)
            .withDayOfMonth(1).toLocalDate().atStartOfDay(ZoneOffset.UTC)
            .toInstant().toEpochMilli()
    }

    /** End (exclusive) of the period that starts at [start]. */
    fun end(start: Long): Long = when (this) {
        HOUR -> start + TimeUnit.HOURS.toMillis(1)
        FOUR_HOURS -> start + TimeUnit.HOURS.toMillis(4)
        DAY -> start + TimeUnit.DAYS.toMillis(1)
        WEEK -> start + TimeUnit.DAYS.toMillis(7)
        MONTH -> ZonedDateTime.ofInstant(Instant.ofEpochMilli(start), ZoneOffset.UTC)
            .plusMonths(1).toInstant().toEpochMilli()
    }

    private companion object {
        val MONDAY_SHIFT = TimeUnit.DAYS.toMillis(4)
        fun floorTo(t: Long, step: Long) = Math.floorDiv(t, step) * step
    }
}

/** Merges [candles] (sorted by time) into [bucket]-sized candles. */
fun aggregate(candles: List<Candle>, bucket: Bucket): List<Candle> {
    val out = ArrayList<Candle>()
    for (c in candles) {
        val start = bucket.start(c.timeMillis)
        val last = out.lastOrNull()
        if (last != null && last.timeMillis == start) {
            out[out.size - 1] = last.copy(
                high = maxOf(last.high, c.high),
                low = minOf(last.low, c.low),
                close = c.close,
            )
        } else {
            out += c.copy(timeMillis = start)
        }
    }
    return out
}

/**
 * Folds the live price into the newest candle, or opens a new candle when
 * the live price falls in a later period.
 */
fun mergeLiveCandle(candles: List<Candle>, bucket: Bucket, live: Double?, liveTime: Long?): List<Candle> {
    if (live == null || liveTime == null) return candles
    val last = candles.lastOrNull() ?: return candles
    if (liveTime < last.timeMillis) return candles
    return if (liveTime < bucket.end(last.timeMillis)) {
        candles.dropLast(1) + last.copy(high = maxOf(last.high, live), low = minOf(last.low, live), close = live)
    } else {
        candles + Candle(bucket.start(liveTime), last.close, maxOf(last.close, live), minOf(last.close, live), live)
    }
}
