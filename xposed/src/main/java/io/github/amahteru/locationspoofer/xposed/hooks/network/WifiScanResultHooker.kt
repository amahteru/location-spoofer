package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.model.WifiAccessPoint
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.lang.reflect.Array as ReflectArray
import java.util.*

internal fun LocationHooker.hookWifiEnvironment(
    classLoader: ClassLoader,
    isCoreSystemProcess: Boolean = false,
) {
    hookWifiScanResults(classLoader)
    hookWifiConnectionInfo(classLoader, isCoreSystemProcess)
    hookWifiState(classLoader, isCoreSystemProcess)
}

internal fun LocationHooker.hookWifiScanResults(classLoader: ClassLoader) {
    try {
        XposedHelpers.hookMethod(
            "android.net.wifi.WifiManager",
            classLoader,
            "getScanResults",
        ) { chain, method ->
            val config = readConfig() ?: return@hookMethod chain.proceed(chain.args.toTypedArray())
            if (!config.active || !config.mockWifi) {
                return@hookMethod chain.proceed(chain.args.toTypedArray())
            }
            return@hookMethod try {
                ArrayList(buildFakeScanResults(classLoader, config))
            } catch (e: Throwable) {
                ArrayList<Any>()
            }
        }
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }
}

internal fun LocationHooker.buildFakeScanResults(
    classLoader: ClassLoader,
    config: SpoofConfig,
): List<Any> {
    val scanResultClass = XposedHelpers.findClass("android.net.wifi.ScanResult", classLoader)
    val baseTimestamp = SystemClock.elapsedRealtimeNanos()
    val wifi = config.environment.wifi
    val accessPoints = listOfNotNull(wifi.connected.takeIf { wifi.isConnected }) + wifi.nearby
    return accessPoints
        .ifEmpty { placeholderAccessPoints(config.lat, config.lng) }
        .map { buildFakeScanResult(scanResultClass, classLoader, it, baseTimestamp) }
}

private fun LocationHooker.buildFakeScanResult(
    scanResultClass: Class<*>,
    classLoader: ClassLoader,
    wifi: WifiAccessPoint,
    baseTimestamp: Long,
): Any {
    val fakeScanResult = XposedHelpers.newInstance(scanResultClass)
    val ssid =
        wifi.ssid.takeUnless { it.isEmpty() || it == "<unknown ssid>" }
            ?: "WIFI_${wifi.bssid.takeLast(5).replace(":", "")}"
    XposedHelpers.setObjectField(fakeScanResult, "SSID", ssid)
    XposedHelpers.setObjectField(fakeScanResult, "BSSID", wifi.bssid)
    XposedHelpers.setIntField(fakeScanResult, "level", wifi.level)
    XposedHelpers.setIntField(fakeScanResult, "frequency", wifi.frequency)
    XposedHelpers.setObjectField(fakeScanResult, "capabilities", wifi.capabilities)
    try {
        XposedHelpers.findClassIfExists(
                "android.net.wifi.ScanResult\$InformationElement",
                classLoader,
            )
            ?.let {
                XposedHelpers.setObjectField(
                    fakeScanResult,
                    "informationElements",
                    ReflectArray.newInstance(it, 0),
                )
            }
    } catch (e: Throwable) {}
    try {
        XposedHelpers.findClassIfExists("android.net.wifi.ScanResult\$RadioChainInfo", classLoader)
            ?.let {
                XposedHelpers.setObjectField(
                    fakeScanResult,
                    "radioChainInfos",
                    ReflectArray.newInstance(it, 0),
                )
            }
    } catch (e: Throwable) {}
    try {
        val offsetNanos = rng.nextInt(200_000) * 1000L
        XposedHelpers.setLongField(
            fakeScanResult,
            "timestamp",
            (baseTimestamp - offsetNanos) / 1000,
        )
    } catch (e: Throwable) {}
    return fakeScanResult
}

private fun placeholderAccessPoints(lat: Double, lng: Double): List<WifiAccessPoint> {
    val random = Random((lat * 100000).toLong() xor (lng * 100000).toLong())
    return List(5) {
        val ssid = "WIFI_${random.nextInt(9000) + 1000}"
        val bssid =
            String.format(
                "%02x:%02x:%02x:%02x:%02x:%02x",
                random.nextInt(256),
                random.nextInt(256),
                random.nextInt(256),
                random.nextInt(256),
                random.nextInt(256),
                random.nextInt(256),
            )
        WifiAccessPoint(
            bssid = bssid,
            ssid = ssid,
            level = -40 - random.nextInt(50),
            frequency = if (random.nextBoolean()) 2412 else 5180,
            capabilities = "[WPA2-PSK-CCMP][ESS]",
        )
    }
}
