package io.github.amahteru.locationspoofer.data.repository

import io.github.amahteru.locationspoofer.utils.WigleClient
import io.github.amahteru.locationspoofer.utils.WigleNetwork

class WifiRepository(private val wigleClient: WigleClient) {

    suspend fun fetchWifiData(lat: Double, lng: Double, token: String): List<WigleNetwork> =
        wigleClient.fetchWifiData(lat, lng, token)
}
