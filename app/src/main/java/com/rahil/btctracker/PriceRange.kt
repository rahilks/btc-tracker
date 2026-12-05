package com.rahil.btctracker

import java.util.concurrent.TimeUnit

/**
 * Chart ranges shown in the UI.
 *
 * [apiRange] is the range token the CoinMarketCap chart endpoint accepts.
 * The endpoint has no 6-month range, so 6M fetches 1Y and keeps the last
 * [keepLastMillis] of it.
 */
enum class PriceRange(val label: String, val apiRange: String, val keepLastMillis: Long?) {
    ONE_DAY("1D", "1D", null),
    ONE_MONTH("1M", "1M", null),
    SIX_MONTHS("6M", "1Y", TimeUnit.DAYS.toMillis(183)),
    ONE_YEAR("1Y", "1Y", null),
    ALL("All", "ALL", null);

    /** Trims [points] (sorted by time) to this range, if it needs trimming. */
    fun trim(points: List<PricePoint>): List<PricePoint> {
        val keep = keepLastMillis ?: return points
        val last = points.lastOrNull() ?: return points
        val cutoff = last.timeMillis - keep
        return points.filter { it.timeMillis >= cutoff }
    }
}

data class PricePoint(val timeMillis: Long, val price: Double)
