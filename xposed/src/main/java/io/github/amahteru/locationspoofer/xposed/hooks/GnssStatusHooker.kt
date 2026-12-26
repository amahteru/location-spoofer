package io.github.amahteru.locationspoofer.xposed.hooks

import android.location.GpsStatus
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers

internal fun LocationHooker.hookGnssStatus(classLoader: ClassLoader) {
    try {
        val locationManagerClazz =
            XposedHelpers.findClass("android.location.LocationManager", classLoader)

        try {
            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "registerGnssStatusCallback",
            ) { chain, method ->
                var callbackObj: Any? = null
                for (arg in chain.args) {
                    if (
                        arg != null &&
                            LocationHooker.hasTypeByName(
                                arg.javaClass,
                                "android.location.GnssStatus\$Callback",
                            )
                    ) {
                        callbackObj = arg
                        break
                    }
                }
                if (callbackObj != null) {
                    hookCallback(callbackObj.javaClass, "onSatelliteStatusChanged") { inner, _ ->
                        val args = inner.args.toTypedArray()
                        val config = readConfig()
                        if (config != null && config.active) {
                            args[0] =
                                GnssFastMockEngine.spoofedGnssStatus(
                                    config.satelliteCount,
                                    config.enableJitter,
                                )
                        }
                        return@hookCallback inner.proceed(args)
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (e: Throwable) {
            XposedBridge.log(e)
        }

        for ((register, type, received) in
            listOf(
                Triple(
                    "registerGnssMeasurementsCallback",
                    "GnssMeasurementsEvent",
                    "onGnssMeasurementsReceived",
                ),
                Triple(
                    "registerGnssNavigationMessageCallback",
                    "GnssNavigationMessage",
                    "onGnssNavigationMessageReceived",
                ),
            )) {
            XposedHelpers.hookAllMethods(locationManagerClazz, register) { chain, _ ->
                val callback =
                    chain.args.firstOrNull {
                        LocationHooker.hasTypeByName(
                            it?.javaClass,
                            "android.location.$type\$Callback",
                        )
                    }
                if (callback != null) {
                    for (name in listOf(received, "onStatusChanged")) {
                        hookCallback(callback.javaClass, name) { inner, _ ->
                            return@hookCallback if (readConfig()?.active == true) null
                            else inner.proceed(inner.args.toTypedArray())
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        }

        XposedHelpers.hookAllMethods(locationManagerClazz, "getGpsStatus") { chain, _ ->
            val status = chain.proceed(chain.args.toTypedArray()) as? GpsStatus
            val config = readConfig()
            if (status != null && config != null && config.active) {
                XposedHelpers.callMethod(
                    status,
                    "setStatus",
                    GnssFastMockEngine.spoofedGnssStatus(
                        config.satelliteCount,
                        config.enableJitter,
                    ),
                    status.timeToFirstFix,
                )
            }
            return@hookAllMethods status
        }

        XposedBridge.log("[LocationSpoofer] GnssStatus hooks installed (High-Performance Engine)")
    } catch (e: Throwable) {
        XposedBridge.log("[LocationSpoofer] GnssStatus hook failed: $e")
    }

    readConfig()
}
