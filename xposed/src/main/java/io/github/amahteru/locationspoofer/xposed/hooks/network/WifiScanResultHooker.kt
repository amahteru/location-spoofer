package io.github.amahteru.locationspoofer.xposed.hooks.network

import io.github.amahteru.locationspoofer.model.WifiAccessPoint
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.util.*
import kotlin.math.log
import java.lang.reflect.Array as ReflectArray

internal fun LocationHooker.hookWifiEnvironment(
    classLoader: ClassLoader,
    isCoreSystemProcess: Boolean = false
) {
    hookWifiScanResults(classLoader)
    hookWifiConnectionInfo(classLoader, isCoreSystemProcess)
    hookWifiState(classLoader, isCoreSystemProcess)
}

internal fun LocationHooker.hookWifiScanResults(classLoader: ClassLoader) {
    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiManager", classLoader, "getScanResults"
        ) { chain, method ->
            val config = readConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            if (!config.active || !config.mockWifi) {
                return@hookMethod chain.proceed(chain.args.toTypedArray())
            }
            val fakeList = ArrayList<Any>()
            val wifiObj = config.environment.wifi
            try {
                    val scanResultClass =
                        XposedHelpers.findClass("android.net.wifi.ScanResult", classLoader)
                    val baseTimestamp = android.os.SystemClock.elapsedRealtimeNanos()

                    fun addFakeScanResult(wifi: WifiAccessPoint) {
                        val fakeScanResult = XposedHelpers.newInstance(scanResultClass)
                        val ssidVal = wifi.ssid
                        val bssidVal = wifi.bssid
                        val finalSsid = if (ssidVal.isEmpty() || ssidVal == "<unknown ssid>") {
                            "WIFI_${bssidVal.takeLast(5).replace(":", "")}"
                        } else {
                            ssidVal
                        }
                        XposedHelpers.setObjectField(fakeScanResult, "SSID", finalSsid)
                        XposedHelpers.setObjectField(fakeScanResult, "BSSID", bssidVal)
                        val level = wifi.level
                        XposedHelpers.setIntField(fakeScanResult, "level", level)
                        XposedHelpers.setIntField(
                            fakeScanResult, "frequency",
                            wifi.frequency
                        )
                        XposedHelpers.setObjectField(
                            fakeScanResult, "capabilities",
                            wifi.capabilities
                        )
                        try {
                            val ieClass = XposedHelpers.findClassIfExists(
                                "android.net.wifi.ScanResult\$InformationElement",
                                classLoader
                            )
                            if (ieClass != null) {
                                val emptyIeArray = ReflectArray.newInstance(ieClass, 0)
                                XposedHelpers.setObjectField(fakeScanResult, "informationElements", emptyIeArray)
                            }
                        } catch (e: Throwable) {
                        }
                        try {
                            val rciClass = XposedHelpers.findClassIfExists(
                                "android.net.wifi.ScanResult\$RadioChainInfo",
                                classLoader
                            )
                            if (rciClass != null) {
                                val emptyRciArray = ReflectArray.newInstance(rciClass, 0)
                                XposedHelpers.setObjectField(fakeScanResult, "radioChainInfos", emptyRciArray)
                            }
                        } catch (e: Throwable) {
                        }
                        try {
                            val offsetNanos = (rng.nextInt(200_000) * 1000L)
                            XposedHelpers.setLongField(
                                fakeScanResult, "timestamp",
                                (baseTimestamp - offsetNanos) / 1000
                            )
                        } catch (e: Throwable) {
                        }
                        fakeList.add(fakeScanResult)
                    }

                    val connectedWifi = if (wifiObj.isConnected) wifiObj.connected else null
                    if (connectedWifi != null) {
                        addFakeScanResult(connectedWifi)
                    }
                    wifiObj.nearby.forEach(::addFakeScanResult)

                    if (fakeList.isEmpty()) {
                        val lat = config.lat
                        val lng = config.lng
                        val seed = ((lat * 100000).toLong() xor (lng * 100000).toLong())
                        val random = Random(seed)
                        for (i in 0 until 5) {
                            val ssid = "WIFI_${random.nextInt(9000) + 1000}"
                            val bssid = String.format(
                                "%02x:%02x:%02x:%02x:%02x:%02x",
                                random.nextInt(256), random.nextInt(256), random.nextInt(256),
                                random.nextInt(256), random.nextInt(256), random.nextInt(256)
                            )
                            val fakeWifi = WifiAccessPoint(
                                bssid = bssid,
                                ssid = ssid,
                                level = -40 - random.nextInt(50),
                                frequency = if (random.nextBoolean()) 2412 else 5180,
                                capabilities = "[WPA2-PSK-CCMP][ESS]"
                            )
                            addFakeScanResult(fakeWifi)
                        }
                    }
                } catch (e: Throwable) {
                }
            return@hookMethod fakeList
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }
}
