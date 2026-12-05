package com.rahil.btctracker

import java.util.concurrent.TimeUnit

/**
 * Chart ranges shown in the UI.
 *
 * For candles, [ohlcInterval] is what is fetched ("hourly" or "daily"),
 * [ohlcSpanMillis] how far back (null = all history), and [bucket] the
 * candle size drawn.
 *
 * [apiRange] is the range token the CoinMarketCap chart endpoint accepts.
 * The endpoint has no 6-month range, so 6M fetches 1Y and keeps the last
 * [keepLastMillis] of it.
 */
enum class PriceRange(
    val label: String,
    val apiRange: String,
    val keepLastMillis: Long?,
    val ohlcInterval: String,
    val ohlcSpanMillis: Long?,
    val bucket: Bucket,
) {
    ONE_DAY("1D", "1D", null, "hourly", TimeUnit.DAYS.toMillis(1), Bucket.HOUR),
    ONE_MONTH("1M", "1M", null, "hourly", TimeUnit.DAYS.toMillis(30), Bucket.FOUR_HOURS),
    SIX_MONTHS("6M", "1Y", TimeUnit.DAYS.toMillis(183), "daily", TimeUnit.DAYS.toMillis(183), Bucket.DAY),
    ONE_YEAR("1Y", "1Y", null, "daily", TimeUnit.DAYS.toMillis(365), Bucket.WEEK),
    ALL("All", "ALL", null, "daily", null, Bucket.MONTH);

    /** Trims [points] (sorted by time) to this range, if it needs trimming. */
    fun trim(points: List<PricePoint>): List<PricePoint> {
        val keep = keepLastMillis ?: return points
        val last = points.lastOrNull() ?: return points
        val cutoff = last.timeMillis - keep
        return points.filter { it.timeMillis >= cutoff }
    }
}

data class PricePoint(val timeMillis: Long, val price: Double)
