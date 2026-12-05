package com.rahil.btctracker

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Where the ViewModel gets prices from; faked in tests. */
interface PriceSource {
    suspend fun fetchCurrentPrice(): Double
    suspend fun fetchHistory(range: PriceRange): List<PricePoint>
    suspend fun fetchCandles(range: PriceRange): List<Candle>
}

/** Talks to CoinMarketCap's public (no API key) endpoints. */
class BtcApi(
    private val priceUrl: String = PRICE_URL,
    private val chartUrl: String = CHART_URL,
    private val ohlcUrl: String = OHLC_URL,
    private val clock: () -> Long = System::currentTimeMillis,
) : PriceSource {
    // All-time candles take ~9 requests; old history doesn't change, so keep them a while.
    @Volatile private var allCache: Pair<Long, List<Candle>>? = null
    /** Latest BTC price in USD, from the simple price endpoint. */
    override suspend fun fetchCurrentPrice(): Double = withContext(Dispatchers.IO) {
        parseCurrentPrice(get(priceUrl))
    }

    /** Historical prices for [range], sorted oldest first. */
    override suspend fun fetchHistory(range: PriceRange): List<PricePoint> = withContext(Dispatchers.IO) {
        range.trim(parseHistory(get("$chartUrl&range=${range.apiRange}")))
    }

    /** OHLC candles for [range], aggregated to [PriceRange.bucket], oldest first. */
    override suspend fun fetchCandles(range: PriceRange): List<Candle> = withContext(Dispatchers.IO) {
        val now = clock()
        if (range == PriceRange.ALL) {
            allCache?.let { (at, cached) -> if (now - at < ALL_CACHE_MILLIS) return@withContext cached }
        }
        val start = range.ohlcSpanMillis?.let { now - it } ?: BTC_FIRST_QUOTE_MILLIS
        // The endpoint returns at most ~730 quotes and thins out longer spans,
        // so split long spans into windows it returns in full.
        val windows = generateSequence(start) { it + MAX_WINDOW_MILLIS }
            .takeWhile { it < now }
            .map { it to minOf(it + MAX_WINDOW_MILLIS, now) }
            .toList()
        val raw = coroutineScope {
            windows.map { (from, to) ->
                async {
                    parseOhlc(get("$ohlcUrl&interval=${range.ohlcInterval}&timeStart=${from / 1000}&timeEnd=${to / 1000}"))
                }
            }.awaitAll()
        }.flatten().distinctBy { it.timeMillis }.sortedBy { it.timeMillis }
        aggregate(raw, range.bucket).also {
            if (range == PriceRange.ALL) allCache = now to it
        }
    }

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val PRICE_URL = "https://pro-api.coinmarketcap.com/public-api/v1/simple/price?ids=1"
        const val CHART_URL = "https://api.coinmarketcap.com/data-api/v3/cryptocurrency/detail/chart?id=1"
        const val OHLC_URL = "https://api.coinmarketcap.com/data-api/v3/cryptocurrency/historical?id=1&convertId=2781"

        private val MAX_WINDOW_MILLIS = TimeUnit.DAYS.toMillis(700)
        private val ALL_CACHE_MILLIS = TimeUnit.HOURS.toMillis(1)
        /** 2010-07-13, the first day CoinMarketCap has BTC prices for. */
        private const val BTC_FIRST_QUOTE_MILLIS = 1_278_979_200_000L

        /** Parses `{"data":{"quotes":[{"timeOpen":"...","quote":{"open":..,"high":..,"low":..,"close":..}}]}}`. */
        fun parseOhlc(body: String): List<Candle> {
            val root = JSONObject(body)
            checkStatus(root)
            val quotes = root.optJSONObject("data")?.optJSONArray("quotes") ?: return emptyList()
            val out = ArrayList<Candle>(quotes.length())
            for (i in 0 until quotes.length()) {
                val item = quotes.getJSONObject(i)
                val q = item.getJSONObject("quote")
                out += Candle(
                    timeMillis = Instant.parse(item.getString("timeOpen")).toEpochMilli(),
                    open = q.getDouble("open"),
                    high = q.getDouble("high"),
                    low = q.getDouble("low"),
                    close = q.getDouble("close"),
                )
            }
            out.sortBy { it.timeMillis }
            return out
        }

        /** Parses `{"data":[{"id":1,"price":123.4}],"status":{...}}`. */
        fun parseCurrentPrice(body: String): Double {
            val root = JSONObject(body)
            checkStatus(root)
            val data = root.getJSONArray("data")
            for (i in 0 until data.length()) {
                val item = data.getJSONObject(i)
                if (item.optInt("id") == 1) return item.getDouble("price")
            }
            throw IOException("BTC (id 1) missing from response")
        }

        /** Parses `{"data":{"points":{"<epochSeconds>":{"v":[price, ...]}}}}`. */
        fun parseHistory(body: String): List<PricePoint> {
            val root = JSONObject(body)
            checkStatus(root)
            val points = root.getJSONObject("data").getJSONObject("points")
            val out = ArrayList<PricePoint>(points.length())
            val keys = points.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val seconds = key.toLongOrNull() ?: continue
                val v = points.getJSONObject(key).optJSONArray("v") ?: continue
                if (v.length() == 0) continue
                out += PricePoint(seconds * 1000, v.getDouble(0))
            }
            out.sortBy { it.timeMillis }
            return out
        }

        private fun checkStatus(root: JSONObject) {
            val status = root.optJSONObject("status") ?: return
            val code = status.optString("error_code", "0")
            if (code != "0") {
                throw IOException(status.optString("error_message").ifBlank { "API error $code" })
            }
        }
    }
}
