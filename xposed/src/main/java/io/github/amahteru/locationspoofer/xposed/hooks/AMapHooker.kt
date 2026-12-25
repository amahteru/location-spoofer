package io.github.amahteru.locationspoofer.xposed.hooks

import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.LocationRequests
import io.github.amahteru.locationspoofer.xposed.utils.RouteEngine
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.amahteru.locationspoofer.xposed.utils.getJitteredAccuracy

private val amapAddressFields =
    listOf(
        "Country",
        "Province",
        "City",
        "District",
        "Street",
        "Road",
        "Address",
        "CityCode",
        "AdCode",
        "PoiName",
        "AoiName",
        "Description",
        "Floor",
        "BuildingId",
    )

internal fun LocationHooker.hookAMapSDK(classLoader: ClassLoader) {
    val amapLocClass = "com.amap.api.location.AMapLocation"
    val amapLocClazz = XposedHelpers.findClassIfExists(amapLocClass, classLoader)

    if (amapLocClazz != null && hookedCallbackClasses.putIfAbsent(amapLocClazz, true) == null) {
        try {
            try {
                XposedHelpers.hookAllConstructors(amapLocClazz) { chain, _ ->
                    val result = chain.proceed(chain.args.toTypedArray())
                    val amapLoc = chain.thisObject
                    if (amapLoc != null) {
                        val config = readConfig()
                        if (config != null && config.active) {
                            val motion = getCurrentSpoofedMotion("GCJ-02")
                            if (motion != null) {
                                runCatching {
                                    XposedHelpers.callMethod(amapLoc, "setLatitude", motion.lat)
                                }
                                runCatching {
                                    XposedHelpers.callMethod(amapLoc, "setLongitude", motion.lng)
                                }
                                runCatching {
                                    XposedHelpers.setDoubleField(amapLoc, "mLatitude", motion.lat)
                                }
                                runCatching {
                                    XposedHelpers.setDoubleField(amapLoc, "mLongitude", motion.lng)
                                }
                                runCatching {
                                    XposedHelpers.callMethod(amapLoc, "setLocationType", 1)
                                }
                                runCatching {
                                    XposedHelpers.callMethod(amapLoc, "setGpsAccuracyStatus", 1)
                                }
                                try {
                                    XposedHelpers.callMethod(
                                        amapLoc,
                                        "setSatellites",
                                        config.satelliteCount,
                                    )
                                } catch (_: Throwable) {}
                                val accuracy = getJitteredAccuracy()
                                try {
                                    XposedHelpers.callMethod(amapLoc, "setAccuracy", accuracy)
                                } catch (_: Throwable) {}
                            }
                        }
                    }
                    return@hookAllConstructors result
                }
            } catch (_: Throwable) {}

            XposedHelpers.hookAllMethods(amapLocClazz, "getLatitude") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                if (currentPackageName.substringBefore(":") == "io.github.amahteru.locationspoofer")
                    return@hookAllMethods result
                val motion = getCurrentSpoofedMotion("GCJ-02")
                if (motion != null) {
                    result = motion.lat
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getLongitude") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                if (currentPackageName.substringBefore(":") == "io.github.amahteru.locationspoofer")
                    return@hookAllMethods result
                val motion = getCurrentSpoofedMotion("GCJ-02")
                if (motion != null) {
                    result = motion.lng
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getAccuracy") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                if (currentPackageName.substringBefore(":") == "io.github.amahteru.locationspoofer")
                    return@hookAllMethods result
                val config = readConfig()
                if (config != null && config.active) {
                    result = getJitteredAccuracy()
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getSpeed") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                if (currentPackageName.substringBefore(":") == "io.github.amahteru.locationspoofer")
                    return@hookAllMethods result
                val motion = getCurrentSpoofedMotion("GCJ-02")
                if (motion != null) {
                    result = motion.speed
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getBearing") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                if (currentPackageName.substringBefore(":") == "io.github.amahteru.locationspoofer")
                    return@hookAllMethods result
                val motion = getCurrentSpoofedMotion("GCJ-02")
                if (motion != null) {
                    result = motion.bearing
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getSatellites") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = config.satelliteCount
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getGpsAccuracyStatus") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = 1
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getLocationType") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = 1
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getAltitude") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = RouteEngine.realisticAltitude(config)
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getTime") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = System.currentTimeMillis()
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getErrorCode") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = 0
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "isMock") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = false
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "isFixLastLocation") { chain, _ ->
                var result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    result = false
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(amapLocClazz, "getMockData") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active) {
                    return@hookAllMethods null
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            hookAddressFields(amapLocClazz)
            for (methodName in listOf("toJson", "toString")) {
                XposedHelpers.hookAllMethods(amapLocClazz, methodName) { chain, _ ->
                    val config = readConfig()
                    val loc = chain.thisObject
                    if (config != null && config.active && loc != null) {
                        for (field in amapAddressFields) {
                            val value = config.address.fieldValue("get$field")
                            runCatching { XposedHelpers.callMethod(loc, "set$field", value) }
                        }
                        val number = config.address.streetNum
                        runCatching { XposedHelpers.callMethod(loc, "setNumber", number) }
                    }
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
            }
            XposedBridge.log(
                "[LocationSpoofer] AMapLocation hooks installed on ${amapLocClazz.name}"
            )
        } catch (e: Throwable) {
            XposedBridge.log("[LocationSpoofer] AMapLocation hook failed: $e")
        }
    }

    val clientClazz =
        XposedHelpers.findClassIfExists(
            "com.amap.api.location.AMapLocationClient",
            classLoader,
        )
    if (clientClazz != null && hookedCallbackClasses.putIfAbsent(clientClazz, true) == null) {
        try {
            XposedHelpers.hookAllMethods(clientClazz, "setLocationListener") { chain, _ ->
                val listener = chain.args.getOrNull(0)
                if (listener != null) amapRequests.attach(chain.thisObject!!, listener)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(clientClazz, "unRegisterLocationListener") { chain, _ ->
                val listener = chain.args.getOrNull(0)
                if (listener != null) amapRequests.detach(chain.thisObject!!, listener)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(clientClazz, "setLocationOption") { chain, _ ->
                val option = chain.args.getOrNull(0)
                if (option != null) {
                    val isOnce =
                        listOf("isOnceLocation", "isOnceLocationLatest").any { getter ->
                            runCatching { XposedHelpers.callMethod(option, getter) == true }
                                .getOrDefault(false)
                        }
                    amapRequests.configure(
                        chain.thisObject!!,
                        if (isOnce) 1 else LocationRequests.UNLIMITED,
                    )
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(clientClazz, "startLocation") { chain, _ ->
                amapRequests.resume(chain.thisObject!!)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(clientClazz, "stopLocation") { chain, _ ->
                amapRequests.pause(chain.thisObject!!)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(clientClazz, "onDestroy") { chain, _ ->
                amapRequests.forget(chain.thisObject!!)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }

            XposedHelpers.hookAllMethods(clientClazz, "getLastKnownLocation") { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (config != null && config.active) {
                    val motion = getCurrentSpoofedMotion("GCJ-02")
                    if (motion != null) {
                        val amapLoc =
                            result
                                ?: try {
                                    val locCls =
                                        XposedHelpers.findClass(
                                            "com.amap.api.location.AMapLocation",
                                            classLoader,
                                        )
                                    locCls.getConstructor(String::class.java).newInstance("gps")
                                } catch (_: Throwable) {
                                    null
                                }
                        if (amapLoc != null) {
                            runCatching {
                                XposedHelpers.callMethod(amapLoc, "setLatitude", motion.lat)
                            }
                            runCatching {
                                XposedHelpers.callMethod(amapLoc, "setLongitude", motion.lng)
                            }
                            runCatching {
                                XposedHelpers.setDoubleField(amapLoc, "mLatitude", motion.lat)
                            }
                            runCatching {
                                XposedHelpers.setDoubleField(amapLoc, "mLongitude", motion.lng)
                            }
                            runCatching { XposedHelpers.callMethod(amapLoc, "setLocationType", 1) }
                            runCatching {
                                XposedHelpers.callMethod(amapLoc, "setGpsAccuracyStatus", 1)
                            }
                            try {
                                XposedHelpers.callMethod(
                                    amapLoc,
                                    "setSatellites",
                                    config.satelliteCount,
                                )
                            } catch (_: Throwable) {}
                            val accuracy = getJitteredAccuracy()
                            runCatching {
                                XposedHelpers.callMethod(amapLoc, "setAccuracy", accuracy)
                            }
                            return@hookAllMethods amapLoc
                        }
                    }
                }
                return@hookAllMethods result
            }

            XposedHelpers.hookAllMethods(clientClazz, "setMockEnable") { chain, _ ->
                val config = readConfig()
                val args = chain.args.toTypedArray()
                if (config != null && config.active && args.isNotEmpty()) {
                    args[0] = true
                }
                return@hookAllMethods chain.proceed(args)
            }
        } catch (_: Throwable) {}
    }

    val reportClazz =
        XposedHelpers.findClassIfExists(
            "com.amap.api.location.AMapLocationQualityReport",
            classLoader,
        )
    if (reportClazz != null && hookedCallbackClasses.putIfAbsent(reportClazz, true) == null) {
        try {
            XposedHelpers.hookAllMethods(reportClazz, "isWifiAble") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active) true
                else chain.proceed(chain.args.toTypedArray())
            }
            XposedHelpers.hookAllMethods(reportClazz, "isInstalledHighDangerMockApp") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active) false
                else chain.proceed(chain.args.toTypedArray())
            }
            XposedHelpers.hookAllMethods(reportClazz, "getGPSSatellites") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active) config.satelliteCount
                else chain.proceed(chain.args.toTypedArray())
            }
            XposedHelpers.hookAllMethods(reportClazz, "getGPSStatus") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active) 0 else chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }
}

internal fun LocationHooker.hookAMapListenerClass(listenerClass: Class<*>) {
    if (hookedCallbackClasses.putIfAbsent(listenerClass, true) != null) return
    XposedHelpers.hookAllMethods(listenerClass, "onLocationChanged") { chain, _ ->
        amapRequests.delivered(chain.thisObject)
        val config = readConfig()
        val amapLoc = chain.args.getOrNull(0)
        val motion = getCurrentSpoofedMotion("GCJ-02")
        if (config != null && amapLoc != null && motion != null) {
            val values =
                listOf(
                    "setLatitude" to motion.lat,
                    "setLongitude" to motion.lng,
                    "setAccuracy" to getJitteredAccuracy(),
                    "setSpeed" to motion.speed,
                    "setBearing" to motion.bearing,
                    "setAltitude" to RouteEngine.realisticAltitude(config),
                    "setTime" to System.currentTimeMillis(),
                    "setSatellites" to config.satelliteCount,
                    "setGpsAccuracyStatus" to 1,
                    "setLocationType" to 1,
                )
            for ((setter, value) in values) {
                runCatching { XposedHelpers.callMethod(amapLoc, setter, value) }
            }
            runCatching { XposedHelpers.setDoubleField(amapLoc, "mLatitude", motion.lat) }
            runCatching { XposedHelpers.setDoubleField(amapLoc, "mLongitude", motion.lng) }
        }
        return@hookAllMethods chain.proceed(chain.args.toTypedArray())
    }
}
