package io.github.amahteru.locationspoofer.xposed.hooks

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.util.concurrent.Executor

internal fun LocationHooker.hookLocationProviders(classLoader: ClassLoader, currentPkg: String) {
    try {
        try {
            val locationManagerClazz =
                XposedHelpers.findClass("android.location.LocationManager", classLoader)
            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "addNmeaListener",
            ) { chain, method ->
                val args = chain.args.toTypedArray()
                for (i in args.indices) {
                    val arg = args[i] ?: continue

                    val isOnNmea =
                        try {
                            LocationHooker.hasTypeByName(
                                arg.javaClass,
                                "android.location.OnNmeaMessageListener",
                            )
                        } catch (e: Exception) {
                            false
                        }

                    val isGpsNmea =
                        try {
                            LocationHooker.hasTypeByName(
                                arg.javaClass,
                                "android.location.GpsStatus\$NmeaListener",
                            )
                        } catch (e: Exception) {
                            false
                        }

                    if (isOnNmea) {
                        args[i] =
                            nmeaListenerProxies.getOrPut(arg) {
                                createOnNmeaMessageListenerProxy(arg, classLoader)
                            }
                    } else if (isGpsNmea) {
                        args[i] =
                            nmeaListenerProxies.getOrPut(arg) {
                                createGpsStatusNmeaListenerProxy(arg, classLoader)
                            }
                    }
                }

                return@hookAllMethods chain.proceed(args)
            }

            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "removeNmeaListener",
            ) { chain, method ->
                val args = chain.args.toTypedArray()
                for (i in args.indices) {
                    val arg = args[i] ?: continue
                    nmeaListenerProxies.remove(arg)?.let { args[i] = it }
                }
                return@hookAllMethods chain.proceed(args)
            }
        } catch (e: Throwable) {
            XposedBridge.log(e)
        }

        try {
            val locationManagerClazz =
                XposedHelpers.findClass("android.location.LocationManager", classLoader)
            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "requestLocationUpdates",
            ) { chain, _ ->
                val args = chain.args.toTypedArray()
                val provider = args.firstOrNull() as? String
                val options = args.firstNotNullOfOrNull { it as? LocationRequest }
                val listener = args.firstNotNullOfOrNull { it as? LocationListener }
                if (
                    provider == null ||
                        options == null ||
                        listener == null ||
                        isMapSdkListener(listener)
                ) {
                    return@hookAllMethods chain.proceed(args)
                }
                val now = SystemClock.elapsedRealtime()
                val request =
                    locationRequests.start(
                        owner = chain.thisObject!!,
                        listener = listener,
                        tag = provider,
                        maxUpdates = options.maxUpdates,
                        expiresAt = now + minOf(options.durationMillis, Long.MAX_VALUE - now),
                    )
                return@hookAllMethods try {
                    chain.proceed(args)
                } catch (e: Throwable) {
                    locationRequests.drop(request)
                    throw e
                }
            }

            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "removeUpdates",
            ) { chain, _ ->
                chain.args.forEach { if (it != null) locationRequests.remove(it) }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(
                locationManagerClazz,
                "getCurrentLocation",
            ) { chain, method ->
                val config = readConfig()
                if (
                    config != null &&
                        config.active &&
                        currentPkg.substringBefore(":") != "io.github.amahteru.locationspoofer"
                ) {
                    val provider = chain.args.getOrNull(0) as? String ?: "gps"
                    val motion =
                        getCurrentSpoofedMotion(defaultCoordinateSystemOfProvider(provider))
                    if (motion != null) {
                        var consumerArg: Any? = null
                        var executorArg: Executor? = null
                        for (arg in chain.args) {
                            if (arg is Executor) {
                                executorArg = arg
                            } else if (
                                arg != null &&
                                    (arg.javaClass.name.contains("Consumer") ||
                                        LocationHooker.hasTypeByName(
                                            arg.javaClass,
                                            "java.util.function.Consumer",
                                        ) ||
                                        LocationHooker.hasTypeByName(
                                            arg.javaClass,
                                            "androidx.core.util.Consumer",
                                        ))
                            ) {
                                consumerArg = arg
                            }
                        }
                        if (consumerArg != null) {
                            val fakeLoc = buildSpoofedLocation(provider, motion, config)

                            val runDispatch = Runnable {
                                try {
                                    XposedHelpers.callMethod(consumerArg, "accept", fakeLoc)
                                } catch (_: Throwable) {}
                            }
                            if (executorArg != null) {
                                executorArg.execute(runDispatch)
                            } else {
                                Handler(Looper.getMainLooper()).post(runDispatch)
                            }
                            return@hookAllMethods null
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (e: Throwable) {
            XposedBridge.log(
                "[LocationSpoofer] Failed to hook requestLocationUpdates/getCurrentLocation: $e"
            )
        }

        try {
            val locationManagerClazz2 =
                XposedHelpers.findClass("android.location.LocationManager", classLoader)
            XposedHelpers.hookAllMethods(
                locationManagerClazz2,
                "getLastKnownLocation",
            ) { chain, method ->
                var result = chain.proceed(chain.args.toTypedArray())

                val hostPkg = currentPkg.substringBefore(":")
                if (hostPkg == "io.github.amahteru.locationspoofer") return@hookAllMethods result

                val config = readConfig()
                if (config == null || !config.active) return@hookAllMethods result
                val provider = chain.args.getOrNull(0) as? String ?: "gps"
                val motion =
                    getCurrentSpoofedMotion(defaultCoordinateSystemOfProvider(provider))
                        ?: return@hookAllMethods result
                try {
                    result = buildSpoofedLocation(provider, motion, config)
                } catch (e2: Throwable) {
                    XposedBridge.log("[LocationSpoofer] getLastKnownLocation build error: $e2")
                }
                return@hookAllMethods result
            }
        } catch (e: Throwable) {
            XposedBridge.log("[LocationSpoofer] Failed to hook getLastKnownLocation: $e")
        }

        try {
            val lmClazz = XposedHelpers.findClass("android.location.LocationManager", classLoader)
            XposedHelpers.hookAllMethods(lmClazz, "isLocationEnabled") { chain, _ ->
                val config = readConfig()
                if (
                    config != null &&
                        config.active &&
                        currentPkg.substringBefore(":") != "io.github.amahteru.locationspoofer"
                ) {
                    return@hookAllMethods true
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(lmClazz, "isProviderEnabled") { chain, _ ->
                val config = readConfig()
                if (
                    config != null &&
                        config.active &&
                        currentPkg.substringBefore(":") != "io.github.amahteru.locationspoofer"
                ) {
                    return@hookAllMethods true
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            for (methodName in arrayOf("getAllProviders", "getProviders")) {
                XposedHelpers.hookAllMethods(lmClazz, methodName) { chain, _ ->
                    val result = chain.proceed(chain.args.toTypedArray())
                    val config = readConfig()
                    if (
                        config == null ||
                            !config.active ||
                            currentPkg.substringBefore(":") == "io.github.amahteru.locationspoofer"
                    ) {
                        return@hookAllMethods result
                    }
                    val list = result as? List<*> ?: return@hookAllMethods result
                    val cleaned =
                        list
                            .filterIsInstance<String>()
                            .filterNot {
                                it.contains("mock", ignoreCase = true) ||
                                    it.contains("test", ignoreCase = true) ||
                                    it.contains("fake", ignoreCase = true)
                            }
                            .toMutableList()
                    if (!cleaned.contains(LocationManager.GPS_PROVIDER)) {
                        cleaned.add(LocationManager.GPS_PROVIDER)
                    }
                    return@hookAllMethods cleaned
                }
            }
        } catch (_: Throwable) {}
    } catch (e: Throwable) {
        XposedBridge.log(e)
    }
}

private fun isMapSdkListener(listener: Any): Boolean =
    listOf(
            "com.amap.api.location.AMapLocationListener",
            "com.baidu.location.BDLocationListener",
            "com.baidu.location.BDAbstractLocationListener",
            "com.tencent.map.geolocation.TencentLocationListener",
        )
        .any { LocationHooker.hasTypeByName(listener.javaClass, it) }

internal fun LocationHooker.hookLocationListenerClass(listenerClass: Class<*>) {
    if (hookedCallbackClasses.putIfAbsent(listenerClass, true) != null) return
    XposedHelpers.hookAllMethods(listenerClass, "onLocationChanged") { chain, _ ->
        val firstArg = chain.args.firstOrNull()
        if (firstArg is Location) locationRequests.delivered(chain.thisObject)
        val config = readConfig()
        if (
            config != null &&
                config.active &&
                currentPackageName.substringBefore(":") != "io.github.amahteru.locationspoofer"
        ) {
            val locations =
                when (firstArg) {
                    is Location -> listOf(firstArg)
                    is List<*> -> firstArg.filterIsInstance<Location>()
                    else -> emptyList()
                }
            for (loc in locations) {
                val motion = getCurrentSpoofedMotion(defaultCoordinateSystemOf(loc)) ?: break
                applySpoofedFix(loc, motion, config)
            }
        }
        return@hookAllMethods chain.proceed(chain.args.toTypedArray())
    }
}
