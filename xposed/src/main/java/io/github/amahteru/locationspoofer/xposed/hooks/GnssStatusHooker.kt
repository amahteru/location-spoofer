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

        fun suppressRealCallbackWhenActive(callback: Any, vararg methodNames: String) {
            for (methodName in methodNames) {
                hookCallback(callback.javaClass, methodName) { innerChain, _ ->
                    return@hookCallback if (readConfig()?.active == true) null
                    else innerChain.proceed(innerChain.args.toTypedArray())
                }
            }
        }

        try {
            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "registerGnssMeasurementsCallback",
            ) { chain, method ->
                val callback =
                    chain.args.firstOrNull { arg ->
                        arg != null &&
                            LocationHooker.hasTypeByName(
                                arg.javaClass,
                                "android.location.GnssMeasurementsEvent\$Callback",
                            )
                    }
                if (callback != null) {
                    suppressRealCallbackWhenActive(
                        callback,
                        "onGnssMeasurementsReceived",
                        "onStatusChanged",
                    )
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (e: Throwable) {
            XposedBridge.log(e)
        }

        try {
            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "registerGnssNavigationMessageCallback",
            ) { chain, method ->
                val callback =
                    chain.args.firstOrNull { arg ->
                        arg != null &&
                            LocationHooker.hasTypeByName(
                                arg.javaClass,
                                "android.location.GnssNavigationMessage\$Callback",
                            )
                    }
                if (callback != null) {
                    suppressRealCallbackWhenActive(
                        callback,
                        "onGnssNavigationMessageReceived",
                        "onStatusChanged",
                    )
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (e: Throwable) {
            XposedBridge.log(e)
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
