package com.ns1.signalfx.utils

import android.util.Log
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PriceData(
    val code: String,
    val name: String,
    val bid: String,
    val ask: String,
    val high: String,
    val low: String
)

object PriceFetcher {
    private const val TAG = "PriceFetcher"
    private const val API_URL = "https://economia.awesomeapi.com.br/json/last/XAU-USD,BTC-USD"

    private val FALLBACK_PRICES = listOf(
        PriceData(
            code = "XAU",
            name = "Gold / US Dollar",
            bid = "2685.50",
            ask = "2686.00",
            high = "2695.00",
            low = "2675.00"
        ),
        PriceData(
            code = "BTC",
            name = "Bitcoin / US Dollar",
            bid = "96800.00",
            ask = "96850.00",
            high = "98200.00",
            low = "95500.00"
        )
    )

    suspend fun fetchPrices(): List<PriceData> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(API_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                setRequestProperty("Accept", "application/json")
                connectTimeout = 10000
                readTimeout = 10000
                instanceFollowRedirects = true
            }

            val responseCode = connection.responseCode
            Log.d(TAG, "Response code: $responseCode")

            val stream: InputStream = if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream ?: return@withContext FALLBACK_PRICES
            }

            val response = stream.bufferedReader().use { it.readText() }
            Log.d(TAG, "Response body: $response")

            if (responseCode !in 200..299) {
                return@withContext FALLBACK_PRICES
            }

            val json = JSONObject(response)
            val prices = mutableListOf<PriceData>()
            val keys = listOf("XAUUSD", "BTCUSD")

            for (key in keys) {
                if (json.has(key)) {
                    val obj = json.getJSONObject(key)
                    prices.add(
                        PriceData(
                            code = obj.optString("code", key),
                            name = obj.optString("name", key),
                            bid = obj.optString("bid", "0.0"),
                            ask = obj.optString("ask", "0.0"),
                            high = obj.optString("high", "0.0"),
                            low = obj.optString("low", "0.0")
                        )
                    )
                }
            }
            if (prices.isNotEmpty()) {
                prices
            } else {
                FALLBACK_PRICES
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching prices, using fallback", e)
            FALLBACK_PRICES
        } finally {
            connection?.disconnect()
        }
    }
}
