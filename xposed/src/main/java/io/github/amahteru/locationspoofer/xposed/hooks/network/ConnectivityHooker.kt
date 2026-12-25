package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.annotation.SuppressLint
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.net.wifi.WifiInfo
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.net.NetworkInterface
import java.util.*

private fun connectedWifiNetworkInfo(): NetworkInfo =
    NetworkInfo(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "").also {
        it.setDetailedState(NetworkInfo.DetailedState.CONNECTED, null, null)
        XposedHelpers.callMethod(it, "setIsAvailable", true)
    }

@SuppressLint("MissingPermission")
private fun isDefaultPhysicalNetwork(
    manager: ConnectivityManager,
    network: Any?,
    capabilities: NetworkCapabilities,
): Boolean =
    !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
        manager.activeNetwork == network

internal fun LocationHooker.hookConnectivityLayer(classLoader: ClassLoader) {
    val managerClass = XposedHelpers.findClass("android.net.ConnectivityManager", classLoader)

    for (name in listOf("getActiveNetworkInfo", "getNetworkInfo")) {
        XposedHelpers.hookAllMethods(managerClass, name) { chain, _ ->
            val asked = chain.args.firstOrNull() ?: ConnectivityManager.TYPE_WIFI
            val isWifi = asked == ConnectivityManager.TYPE_WIFI
            return@hookAllMethods if (isWifi && wifiConfig()?.connectedWifi() != null)
                connectedWifiNetworkInfo()
            else chain.proceed(chain.args.toTypedArray())
        }
    }

    XposedHelpers.hookAllMethods(managerClass, "getNetworkCapabilities") { chain, _ ->
        val result = chain.proceed(chain.args.toTypedArray())
        val config = wifiConfig() ?: return@hookAllMethods result
        val capabilities = result as? NetworkCapabilities ?: return@hookAllMethods result
        val wifi = config.connectedWifi()
        val isWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val manager = chain.thisObject as ConnectivityManager
        when {
            wifi == null ->
                if (isWifi) XposedHelpers.callMethod(capabilities, "setTransportInfo", null)
            isWifi || isDefaultPhysicalNetwork(manager, chain.args[0], capabilities) -> {
                val info = capabilities.transportInfo as? WifiInfo ?: WifiInfo.Builder().build()
                wifi.applyTo(info)
                if (!isWifi) {
                    val wifiOnly = intArrayOf(NetworkCapabilities.TRANSPORT_WIFI)
                    XposedHelpers.callMethod(capabilities, "setTransportTypes", wifiOnly)
                }
                XposedHelpers.callMethod(capabilities, "setTransportInfo", info)
            }
        }
        return@hookAllMethods capabilities
    }

    try {
        XposedHelpers.hookMethod(
            "java.net.NetworkInterface",
            classLoader,
            "getNetworkInterfaces",
        ) { chain, method ->
            val result = chain.proceed(chain.args.toTypedArray())
            if (wifiConfig() == null) return@hookMethod result
            val enumResult = result as? Enumeration<*> ?: return@hookMethod result
            val filtered =
                Collections.list(enumResult).filter { iface ->
                    val name =
                        try {
                            (iface as NetworkInterface).name
                        } catch (e: Throwable) {
                            ""
                        }
                    !name.startsWith("wlan") && !name.startsWith("p2p") && !name.startsWith("swlan")
                }
            return@hookMethod Collections.enumeration(filtered)
        }
    } catch (_: Throwable) {}

    XposedBridge.log("[LocationSpoofer] Connectivity layer hooks installed")
}
