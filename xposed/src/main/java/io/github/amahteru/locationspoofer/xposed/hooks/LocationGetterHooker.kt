package io.github.amahteru.locationspoofer.xposed.hooks

import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.*
import io.github.libxposed.api.XposedInterface

internal fun LocationHooker.hookLocationGetters(currentPkg: String) {
    if (currentPkg.substringBefore(":") == "io.github.amahteru.locationspoofer") return
    fun motion(chain: XposedInterface.Chain, config: SpoofConfig) =
        spoofedMotion(config, defaultCoordinateSystemOf(chain.thisObject))
    fun altitude(config: SpoofConfig): Double {
        val base = RouteEngine.realisticAltitude(config)
        return if (config.enableJitter && base > 0.0) base + (rng.nextDouble() - 0.5) else base
    }
    val getters =
        mapOf<String, FakeGetter>(
            "getLatitude" to { chain, config -> motion(chain, config).lat },
            "getLongitude" to { chain, config -> motion(chain, config).lng },
            "getSpeed" to { chain, config -> motion(chain, config).speed },
            "getBearing" to { chain, config -> motion(chain, config).bearing },
            "getAccuracy" to { _, _ -> getJitteredAccuracy() },
            "getAltitude" to { _, config -> altitude(config) },
            "getMslAltitudeMeters" to { _, config -> altitude(config) },
            "getSpeedAccuracyMetersPerSecond" to { _, _ -> getJitteredSpeedAccuracy() },
            "getBearingAccuracyDegrees" to { _, _ -> getJitteredBearingAccuracy() },
            "getVerticalAccuracyMeters" to { _, _ -> getJitteredVerticalAccuracy() },
            "getMslAltitudeAccuracyMeters" to { _, _ -> getJitteredVerticalAccuracy() },
            "getTime" to { _, _ -> System.currentTimeMillis() },
            "getElapsedRealtimeNanos" to { _, _ -> SystemClock.elapsedRealtimeNanos() },
            "getElapsedRealtimeMillis" to { _, _ -> SystemClock.elapsedRealtime() },
            "getElapsedRealtimeAgeMillis" to { _, _ -> 0L },
            "getExtras" to
                { chain, config ->
                    val extras = chain.proceed(chain.args.toTypedArray()) as? Bundle ?: Bundle()
                    extras.also { putSatelliteExtras(it, config.satelliteCount) }
                },
            "getProvider" to
                { chain, _ ->
                    val provider = chain.proceed(chain.args.toTypedArray()) as? String
                    if (provider != null && isMockName(provider)) LocationManager.GPS_PROVIDER
                    else provider
                },
            "hasAccuracy" to { _, _ -> true },
            "hasSpeed" to { _, _ -> true },
            "hasBearing" to { _, _ -> true },
            "hasAltitude" to { _, _ -> true },
            "hasSpeedAccuracy" to { _, _ -> true },
            "hasBearingAccuracy" to { _, _ -> true },
            "hasVerticalAccuracy" to { _, _ -> true },
            "hasMslAltitude" to { _, _ -> false },
            "hasMslAltitudeAccuracy" to { _, _ -> false },
            "isFromMockProvider" to { _, _ -> false },
            "isMock" to { _, _ -> false },
        )
    hookGetters(Location::class.java, getters)
}
