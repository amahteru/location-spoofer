package io.github.amahteru.locationspoofer.xposed.hooks.network

import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.lang.reflect.Array as ReflectArray
import java.util.*

internal fun LocationHooker.hookWifiState(
    classLoader: ClassLoader,
    isCoreSystemProcess: Boolean = false,
) {
    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiManager",
            classLoader,
            "getWifiState",
        ) { chain, method ->
            val config = readConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            if (config.active && config.mockWifi) {
                return@hookMethod 3
            }
            return@hookMethod chain.proceed(chain.args.toTypedArray())
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiManager",
            classLoader,
            "isWifiEnabled",
        ) { chain, method ->
            val config = readConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            if (config.active && config.mockWifi) {
                return@hookMethod true
            }
            return@hookMethod chain.proceed(chain.args.toTypedArray())
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiManager",
            classLoader,
            "getConfiguredNetworks",
        ) { chain, method ->
            val config = readConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            if (!config.active) return@hookMethod chain.proceed(chain.args.toTypedArray())
            return@hookMethod ArrayList<Any>()
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiManager",
            classLoader,
            "getDhcpInfo",
        ) { chain, method ->
            val config = readConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            if (!config.active) return@hookMethod chain.proceed(chain.args.toTypedArray())
            try {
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
            } catch (_: Throwable) {}
            return@hookMethod chain.proceed(chain.args.toTypedArray())
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    try {
        XposedHelpers.hookMethod(
            "android.net.NetworkInfo",
            classLoader,
            "getExtraInfo",
        ) { chain, method ->
            val config = readConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            if (!config.active) return@hookMethod chain.proceed(chain.args.toTypedArray())
            val mockWifi = config.mockWifi
            val wifiObj = if (mockWifi) config.environment.wifi else null
            val isConnected = wifiObj?.isConnected ?: false
            val connectedWifi = if (isConnected) wifiObj.connected else null
            if (connectedWifi != null) {
                val ssidVal = connectedWifi.ssid
                return@hookMethod if (ssidVal.isEmpty() || ssidVal == "<unknown ssid>")
                    "<unknown ssid>"
                else "\"$ssidVal\""
            } else {
                return@hookMethod null
            }
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }

    try {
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
    } catch (_: Throwable) {}

    if (!isCoreSystemProcess) {
        try {
            val wifiScannerClass =
                XposedHelpers.findClassIfExists("android.net.wifi.WifiScanner", classLoader)
            if (wifiScannerClass != null) {
                XposedHelpers.hookAllMethods(wifiScannerClass, "startScan") { chain, method ->
                    val config =
                        readConfig()
                            ?: return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                    if (!config.active)
                        return@hookAllMethods chain.proceed(chain.args.toTypedArray())

                    val listener = chain.args.lastOrNull() ?: return@hookAllMethods null
                    try {
                        val scanResultClass =
                            XposedHelpers.findClass("android.net.wifi.ScanResult", classLoader)
                        val scanDataClass =
                            XposedHelpers.findClass(
                                "android.net.wifi.WifiScanner\$ScanData",
                                classLoader,
                            )
                        val fakeList =
                            if (config.mockWifi) buildFakeScanResults(classLoader, config)
                            else emptyList()
                        val scanResultArray =
                            ReflectArray.newInstance(scanResultClass, fakeList.size)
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
                        if (config.mockWifi)
                            XposedBridge.log("[LocationSpoofer] WifiScanner 伪造失败: $e")
                    }
                    return@hookAllMethods null
                }
            }
        } catch (e: Throwable) {
            XposedBridge.log(e)
        }
    }

    XposedBridge.log("[LocationSpoofer] Wi-Fi environment hooks installed")
}
