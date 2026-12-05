package com.rahil.btctracker

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where the ViewModel gets prices from; faked in tests. */
interface PriceSource {
    suspend fun fetchCurrentPrice(): Double
    suspend fun fetchHistory(range: PriceRange): List<PricePoint>
}

/** Talks to CoinMarketCap's public (no API key) endpoints. */
class BtcApi(
    private val priceUrl: String = PRICE_URL,
    private val chartUrl: String = CHART_URL,
) : PriceSource {
    /** Latest BTC price in USD, from the simple price endpoint. */
    override suspend fun fetchCurrentPrice(): Double = withContext(Dispatchers.IO) {
        parseCurrentPrice(get(priceUrl))
    }

    /** Historical prices for [range], sorted oldest first. */
    override suspend fun fetchHistory(range: PriceRange): List<PricePoint> = withContext(Dispatchers.IO) {
        range.trim(parseHistory(get("$chartUrl&range=${range.apiRange}")))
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
