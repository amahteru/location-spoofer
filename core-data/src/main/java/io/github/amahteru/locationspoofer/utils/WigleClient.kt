package io.github.amahteru.locationspoofer.utils

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class WigleNetwork(val ssid: String, val bssid: String, val frequency: Int)

class WigleClient {
    private val client = OkHttpClient()
    private val apiJson = Json { ignoreUnknownKeys = true }

    suspend fun fetchWifiData(lat: Double, lng: Double, token: String): List<WigleNetwork> =
        withContext(Dispatchers.IO) {
            val latrange1 = lat - 0.002
            val latrange2 = lat + 0.002
            val longrange1 = lng - 0.002
            val longrange2 = lng + 0.002

            val url =
                "https://api.wigle.net/api/v2/network/search?latrange1=$latrange1&latrange2=$latrange2&longrange1=$longrange1&longrange2=$longrange2"

            val request =
                Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Basic $token")
                    .addHeader("Accept", "application/json")
                    .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("WiGLE ${response.code}")
                apiJson
                    .decodeFromString<WigleResponse>(response.body.string())
                    .results
                    .filter { it.netid.isNotEmpty() && it.channel > 0 }
                    .take(MAX_RESULTS)
                    .map {
                        WigleNetwork(it.ssid.orEmpty(), it.netid, channelToFrequency(it.channel))
                    }
            }
        }

    @Serializable private data class WigleResponse(val results: List<WigleResult> = emptyList())

    @Serializable
    private data class WigleResult(
        val netid: String = "",
        val ssid: String? = null,
        val channel: Int = 0,
    )

    private fun channelToFrequency(channel: Int): Int =
        when {
            channel == 14 -> 2484
            channel < 14 -> 2407 + channel * 5
            else -> 5000 + channel * 5
        }

    private companion object {
        const val MAX_RESULTS = 10
    }
}
