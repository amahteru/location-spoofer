package io.github.amahteru.locationspoofer.xposed.hooks

import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.RouteEngine
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.amahteru.locationspoofer.xposed.utils.attempt
import io.github.amahteru.locationspoofer.xposed.utils.getJitteredAccuracy
import java.lang.reflect.Proxy

internal const val TENCENT_COORDINATE_WGS84 = 0
internal const val TENCENT_COORDINATE_GCJ02 = 1

internal fun tencentCoordinateSystem(source: Any?): String {
    val type = source?.let {
        runCatching { XposedHelpers.callMethod(it, "getCoordinateType") }.getOrNull()
    }
    return if (type == TENCENT_COORDINATE_WGS84) "WGS-84" else "GCJ-02"
}

private fun isTencentListener(value: Any?): Boolean =
    LocationHooker.hasTypeByName(
        value?.javaClass,
        "com.tencent.map.geolocation.TencentLocationListener",
    )

internal fun LocationHooker.hookTencentSDK(classLoader: ClassLoader) {
    val tencentManagerClass =
        XposedHelpers.findClassIfExists(
            "com.tencent.map.geolocation.TencentLocationManager",
            classLoader,
        )
    if (
        tencentManagerClass != null &&
            hookedCallbackClasses.putIfAbsent(tencentManagerClass, true) == null
    ) {
        attempt {
            XposedHelpers.hookAllMethods(tencentManagerClass, "requestLocationUpdates") { chain, _
                ->
                val listener =
                    chain.args.firstOrNull { isTencentListener(it) }
                        ?: return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                val request = tencentRequests.start(chain.thisObject!!, listener)
                val result =
                    try {
                        chain.proceed(chain.args.toTypedArray())
                    } catch (e: Throwable) {
                        tencentRequests.drop(request)
                        throw e
                    }
                if (result is Int && result != 0) tencentRequests.drop(request)
                return@hookAllMethods result
            }
            XposedHelpers.hookAllMethods(tencentManagerClass, "requestSingleFreshLocation") {
                chain,
                _ ->
                chain.args
                    .firstOrNull { isTencentListener(it) }
                    ?.let { hookTencentListenerClass(it.javaClass) }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
            XposedHelpers.hookAllMethods(tencentManagerClass, "getLastKnownLocation") { chain, _ ->
                val location = chain.proceed(chain.args.toTypedArray())
                if (location != null) hookTencentLocationClass(location.javaClass)
                return@hookAllMethods location
            }
            XposedHelpers.hookAllMethods(tencentManagerClass, "removeUpdates") { chain, _ ->
                chain.args.forEach { if (it != null) tencentRequests.remove(it) }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        }
    }
}

private fun LocationHooker.hookTencentLocationClass(clazz: Class<*>) {
    if (hookedCallbackClasses.putIfAbsent(clazz, true) != null) return
    val getters: Map<String, (SpoofConfig, Any?, Any?) -> Any?> =
        mapOf(
            "getLatitude" to
                { _, location, real ->
                    getCurrentSpoofedMotion(tencentCoordinateSystem(location))?.lat ?: real
                },
            "getLongitude" to
                { _, location, real ->
                    getCurrentSpoofedMotion(tencentCoordinateSystem(location))?.lng ?: real
                },
            "getAltitude" to { config, _, _ -> RouteEngine.realisticAltitude(config) },
            "getSpeed" to { config, _, _ -> RouteEngine.calculateCurrentPosition(config).speed },
            "getBearing" to
                { config, _, _ ->
                    RouteEngine.calculateCurrentPosition(config).bearing
                },
            "getTime" to { _, _, _ -> System.currentTimeMillis() },
            "getAccuracy" to { _, _, _ -> getJitteredAccuracy() },
            "isMockGps" to { _, _, _ -> 0 },
        )
    for ((name, fake) in getters) {
        hookCallback(clazz, name) { chain, _ ->
            val real = chain.proceed(chain.args.toTypedArray())
            val config = readConfig()?.takeIf { it.active } ?: return@hookCallback real
            return@hookCallback fake(config, chain.thisObject, real)
        }
    }
    hookAddressFields(clazz)
}

internal fun LocationHooker.hookTencentListenerClass(listenerClass: Class<*>) {
    hookCallback(listenerClass, "onLocationChanged") { chain, _ ->
        tencentRequests.delivered(chain.thisObject)
        val location = chain.args.firstOrNull()
        if (location != null && !Proxy.isProxyClass(location.javaClass)) {
            hookTencentLocationClass(location.javaClass)
        }
        return@hookCallback chain.proceed(chain.args.toTypedArray())
    }
}
