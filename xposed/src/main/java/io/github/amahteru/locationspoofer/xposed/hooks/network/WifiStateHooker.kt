package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.net.wifi.WifiManager
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.amahteru.locationspoofer.xposed.utils.attempt
import java.lang.reflect.Array as ReflectArray
import java.util.*

internal fun LocationHooker.hookWifiState(classLoader: ClassLoader) {
    val fakes =
        mapOf<String, () -> Any>(
            "getWifiState" to { WifiManager.WIFI_STATE_ENABLED },
            "isWifiEnabled" to { true },
            "getConfiguredNetworks" to { ArrayList<Any>() },
        )
    for ((name, fake) in fakes) {
        XposedHelpers.hookMethod("android.net.wifi.WifiManager", classLoader, name) { chain, _ ->
            return@hookMethod if (wifiConfig() != null) fake()
            else chain.proceed(chain.args.toTypedArray())
        }
    }

    XposedHelpers.hookMethod(
        "android.net.wifi.WifiManager",
        classLoader,
        "getDhcpInfo",
    ) { chain, _ ->
        if (wifiConfig() == null) {
            return@hookMethod chain.proceed(chain.args.toTypedArray())
        }
        attempt {
            val dhcpClass = XposedHelpers.findClass("android.net.DhcpInfo", classLoader)
            val dhcp = XposedHelpers.newInstance(dhcpClass)
            XposedHelpers.setIntField(dhcp, "ipAddress", 0x6401A8C0.toInt())
            XposedHelpers.setIntField(
                dhcp,
                "gateway",
                0x0101A8C0,
            )
            XposedHelpers.setIntField(
                dhcp,
                "netmask",
                0x00FFFFFF,
            )
            XposedHelpers.setIntField(
                dhcp,
                "dns1",
                0x0101A8C0,
            )
            XposedHelpers.setIntField(dhcp, "dns2", 0x08080808)
            XposedHelpers.setIntField(dhcp, "serverAddress", 0x0101A8C0)
            return@hookMethod dhcp
        }
        return@hookMethod chain.proceed(chain.args.toTypedArray())
    }

    XposedHelpers.hookMethod(
        "android.net.NetworkInfo",
        classLoader,
        "getExtraInfo",
    ) { chain, _ ->
        val config = wifiConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
        val connectedWifi = config.connectedWifi()
        if (connectedWifi != null) {
            val ssidVal = connectedWifi.ssid
            return@hookMethod if (ssidVal.isEmpty() || ssidVal == "<unknown ssid>") "<unknown ssid>"
            else "\"$ssidVal\""
        } else {
            return@hookMethod null
        }
    }

    XposedHelpers.hookMethod(
        "android.net.wifi.ScanResult",
        classLoader,
        "getInformationElements",
    ) { chain, _ ->
        val result =
            try {
                chain.proceed(chain.args.toTypedArray())
            } catch (e: Throwable) {
                null
            }
        return@hookMethod result ?: Collections.emptyList<Any>()
    }

    try {
        val wifiScannerClass =
            XposedHelpers.findClassIfExists("android.net.wifi.WifiScanner", classLoader)
        if (wifiScannerClass != null) {
            XposedHelpers.hookAllMethods(wifiScannerClass, "startScan") { chain, _ ->
                val config =
                    wifiConfig() ?: return@hookAllMethods chain.proceed(chain.args.toTypedArray())

                val listener = chain.args.lastOrNull() ?: return@hookAllMethods null
                try {
                    val scanResultClass =
                        XposedHelpers.findClass("android.net.wifi.ScanResult", classLoader)
                    val scanDataClass =
                        XposedHelpers.findClass(
                            "android.net.wifi.WifiScanner\$ScanData",
                            classLoader,
                        )
                    val fakeList = buildFakeScanResults(classLoader, config)
                    val scanResultArray = ReflectArray.newInstance(scanResultClass, fakeList.size)
                    fakeList.forEachIndexed { i, result ->
                        ReflectArray.set(scanResultArray, i, result)
                    }
                    val scanDataArray = ReflectArray.newInstance(scanDataClass, 1)
                    ReflectArray.set(
                        scanDataArray,
                        0,
                        XposedHelpers.newInstance(scanDataClass, 0, 0, scanResultArray),
                    )
                    XposedHelpers.callMethod(listener, "onResults", scanDataArray)
                } catch (e: Throwable) {
                    XposedBridge.log("[LocationSpoofer] WifiScanner 伪造失败: $e")
                }
                return@hookAllMethods null
            }
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    XposedBridge.log("[LocationSpoofer] Wi-Fi environment hooks installed")
}
