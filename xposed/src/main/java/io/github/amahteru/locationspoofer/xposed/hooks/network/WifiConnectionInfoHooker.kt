package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.net.wifi.WifiInfo
import android.net.wifi.WifiSsid
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.model.WifiAccessPoint
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers

private val disconnectedWifi =
    WifiAccessPoint(
        bssid = "",
        level = -127,
        frequency = -1,
        macAddress = "02:00:00:00:00:00",
        linkSpeed = -1,
        networkId = -1,
        wifiStandard = 0,
    )

internal fun SpoofConfig.connectedWifi(): WifiAccessPoint? =
    environment.wifi.connected?.takeIf { environment.wifi.isConnected }

private const val UNKNOWN_SSID = "<unknown ssid>"
private const val MAX_SSID_BYTES = 32

private fun WifiAccessPoint.quotedSsid(): String =
    if (ssid.isEmpty() || ssid == UNKNOWN_SSID) UNKNOWN_SSID else "\"$ssid\""

internal fun wifiSsidOf(text: String): WifiSsid {
    val bytes = text.takeUnless { it == UNKNOWN_SSID }.orEmpty().toByteArray()
    return WifiSsid.fromBytes(bytes.copyOf(minOf(bytes.size, MAX_SSID_BYTES)))
}

internal fun WifiAccessPoint.applyTo(info: WifiInfo) {
    val values =
        listOf(
            "setSSID" to wifiSsidOf(ssid),
            "setBSSID" to bssid.ifEmpty { null },
            "setMacAddress" to macAddress,
            "setRssi" to level,
            "setFrequency" to frequency,
            "setLinkSpeed" to linkSpeed,
            "setNetworkId" to networkId,
            "setWifiStandard" to wifiStandard,
        )
    for ((setter, value) in values) {
        runCatching { XposedHelpers.callMethod(info, setter, value) }
    }
}

internal fun LocationHooker.hookWifiConnectionInfo(classLoader: ClassLoader) {
    try {
        val wifiInfoMethods =
            listOf(
                "getBSSID",
                "getMacAddress",
                "getSSID",
                "getNetworkId",
                "getRssi",
                "getLinkSpeed",
                "getFrequency",
                "getIpAddress",
            )
        for (method in wifiInfoMethods) {
            try {
                XposedHelpers.hookMethod(
                    "android.net.wifi.WifiInfo",
                    classLoader,
                    method,
                ) { chain, method ->
                    val config =
                        wifiConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
                    val connectedWifi = config.connectedWifi() ?: disconnectedWifi

                    when (method.name) {
                        "getBSSID" -> return@hookMethod connectedWifi.bssid.ifEmpty { null }

                        "getMacAddress" -> return@hookMethod connectedWifi.macAddress

                        "getSSID" -> return@hookMethod connectedWifi.quotedSsid()

                        "getNetworkId" -> return@hookMethod connectedWifi.networkId

                        "getRssi" -> return@hookMethod connectedWifi.level

                        "getLinkSpeed" -> return@hookMethod connectedWifi.linkSpeed

                        "getFrequency" -> return@hookMethod connectedWifi.frequency

                        "getIpAddress" ->
                            return@hookMethod if (connectedWifi === disconnectedWifi) 0
                            else 0x6401A8C0
                    }
                    return@hookMethod chain.proceed(chain.args.toTypedArray())
                }
            } catch (_: Throwable) {}
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiInfo",
            classLoader,
            "getSupplicantState",
        ) { chain, method ->
            val config =
                wifiConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            val state = if (config.connectedWifi() != null) "COMPLETED" else "DISCONNECTED"
            try {
                val enumClass =
                    XposedHelpers.findClass(
                        "android.net.wifi.SupplicantState",
                        classLoader,
                    )
                return@hookMethod enumClass.getField(state).get(null)
            } catch (_: Throwable) {}
            return@hookMethod chain.proceed(chain.args.toTypedArray())
        }
    } catch (_: Throwable) {}

    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiManager",
            classLoader,
            "getConnectionInfo",
        ) { chain, method ->
            val config =
                wifiConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            val info =
                chain.proceed(chain.args.toTypedArray()) as? WifiInfo ?: WifiInfo.Builder().build()
            (config.connectedWifi() ?: disconnectedWifi).applyTo(info)
            return@hookMethod info
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }
}
