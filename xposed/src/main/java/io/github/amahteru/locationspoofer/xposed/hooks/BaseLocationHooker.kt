package io.github.amahteru.locationspoofer.xposed.hooks

import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.*
import io.github.libxposed.api.XposedInterface

private data class MotionSnapshot(
    val motion: SpoofedMotion,
    val system: String,
    val timestamp: Long,
)

@Volatile private var cachedMotionSnapshot: MotionSnapshot? = null

internal fun LocationHooker.getCurrentSpoofedMotion(
    defaultSystem: String = "GCJ-02"
): SpoofedMotion? {
    val config = readConfig()?.takeIf { it.active } ?: return null
    return spoofedMotion(config, defaultSystem)
}

internal fun LocationHooker.spoofedMotion(
    config: SpoofConfig,
    defaultSystem: String,
): SpoofedMotion {
    val now = System.currentTimeMillis()
    val cached = cachedMotionSnapshot
    if (cached != null && cached.system == defaultSystem && (now - cached.timestamp) in 0..300L) {
        return cached.motion
    }

    val rawMotion = RouteEngine.calculateCurrentPosition(config, now)
    val finalCoords = getAppTargetCoordinate(rawMotion.lat, rawMotion.lng, defaultSystem)
    val jittered = getJitteredLocation(finalCoords.first, finalCoords.second)
    val motion = SpoofedMotion(jittered.first, jittered.second, rawMotion.bearing, rawMotion.speed)

    cachedMotionSnapshot = MotionSnapshot(motion, defaultSystem, now)
    return motion
}

internal typealias FakeGetter = (XposedInterface.Chain, SpoofConfig) -> Any?

internal fun LocationHooker.hookGetters(clazz: Class<*>, getters: Map<String, FakeGetter>) {
    for ((name, fake) in getters) {
        XposedHelpers.hookAllMethods(clazz, name) { chain, _ ->
            val config = readConfig()?.takeIf { it.active }
            return@hookAllMethods if (config != null) fake(chain, config)
            else chain.proceed(chain.args.toTypedArray())
        }
    }
}

internal fun LocationHooker.hookLocationAPIs(classLoader: ClassLoader, currentPkg: String) {
    hookLocationGetters(currentPkg)
    hookLocationProviders(classLoader, currentPkg)

    hookAllMapSdks(classLoader)
}

internal fun defaultCoordinateSystemOf(loc: Any?): String {
    val name = loc?.javaClass?.name ?: return "WGS-84"
    return when {
        name.contains("amap", ignoreCase = true) || name.contains("autonavi", ignoreCase = true) ->
            "GCJ-02"
        name.contains("baidu", ignoreCase = true) -> "BD-09"
        name.contains("tencent", ignoreCase = true) -> "GCJ-02"
        defaultCoordinateSystemOfProvider(
            try {
                (loc as? Location)?.provider
            } catch (_: Throwable) {
                null
            }
        ) == "BD-09" -> "BD-09"
        else -> "WGS-84"
    }
}

internal fun defaultCoordinateSystemOfProvider(provider: String?): String =
    if (provider?.lowercase() == "baidu") "BD-09" else "WGS-84"

internal fun isMockName(provider: String): Boolean =
    listOf("mock", "test", "fake").any { provider.contains(it, ignoreCase = true) }

internal fun putSatelliteExtras(extras: Bundle, satCount: Int) {
    extras.putInt("satellites", satCount)
    extras.putInt("satellites_in_view", satCount)
    extras.putInt("satellites_used_in_fix", satCount)
    extras.putInt("satellites_visible", satCount)
}

internal fun clearMockFlag(loc: Any) {
    runCatching { XposedHelpers.callMethod(loc, "setIsFromMockProvider", false) }
    try {
        XposedHelpers.callMethod(loc, "setMock", false)
    } catch (_: Throwable) {}
}

internal fun LocationHooker.applySpoofedFix(
    loc: Location,
    lat: Double,
    lng: Double,
    speed: Float,
    bearing: Float,
    accuracy: Float,
    config: SpoofConfig,
    time: Long = System.currentTimeMillis(),
    elapsedRealtimeNanos: Long = SystemClock.elapsedRealtimeNanos(),
) {
    loc.latitude = lat
    loc.longitude = lng
    loc.accuracy = accuracy
    loc.speed = speed
    loc.bearing = bearing
    loc.altitude = RouteEngine.realisticAltitude(config)
    loc.time = time
    loc.elapsedRealtimeNanos = elapsedRealtimeNanos
    try {
        val extras = loc.extras ?: Bundle()
        putSatelliteExtras(extras, config.satelliteCount)
        loc.extras = extras
    } catch (_: Throwable) {}
    runCatching { XposedHelpers.callMethod(loc, "removeMslAltitude") }
    runCatching { XposedHelpers.callMethod(loc, "removeMslAltitudeAccuracy") }
    clearMockFlag(loc)
}

internal fun LocationHooker.applySpoofedFix(
    loc: Location,
    motion: SpoofedMotion,
    config: SpoofConfig,
) =
    applySpoofedFix(
        loc,
        motion.lat,
        motion.lng,
        motion.speed,
        motion.bearing,
        getJitteredAccuracy(),
        config,
    )

internal fun LocationHooker.buildSpoofedLocation(
    provider: String?,
    motion: SpoofedMotion,
    config: SpoofConfig,
): Location =
    Location(provider?.takeIf { it.isNotBlank() } ?: LocationManager.GPS_PROVIDER).also {
        applySpoofedFix(it, motion, config)
    }
