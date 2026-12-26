package io.github.amahteru.locationspoofer.xposed.hooks

import io.github.amahteru.locationspoofer.model.SpoofConfig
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
            XposedHelpers.hookAllConstructors(amapLocClazz) { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray())
                chain.thisObject?.let { spoofAMapLocation(it) }
                return@hookAllConstructors result
            }

            fun motion(config: SpoofConfig) = spoofedMotion(config, "GCJ-02")
            if (currentPackageName.substringBefore(":") != "io.github.amahteru.locationspoofer") {
                hookGetters(
                    amapLocClazz,
                    mapOf(
                        "getLatitude" to { _, config -> motion(config).lat },
                        "getLongitude" to { _, config -> motion(config).lng },
                        "getSpeed" to { _, config -> motion(config).speed },
                        "getBearing" to { _, config -> motion(config).bearing },
                        "getAccuracy" to { _, _ -> getJitteredAccuracy() },
                    ),
                )
            }
            hookGetters(
                amapLocClazz,
                mapOf(
                    "getSatellites" to { _, config -> config.satelliteCount },
                    "getGpsAccuracyStatus" to { _, _ -> 1 },
                    "getLocationType" to { _, _ -> 1 },
                    "getAltitude" to { _, config -> RouteEngine.realisticAltitude(config) },
                    "getTime" to { _, _ -> System.currentTimeMillis() },
                    "getErrorCode" to { _, _ -> 0 },
                    "isMock" to { _, _ -> false },
                    "isFixLastLocation" to { _, _ -> false },
                    "getMockData" to { _, _ -> null },
                ),
            )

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
                if (readConfig()?.active != true) return@hookAllMethods result
                val location =
                    result
                        ?: runCatching {
                            XposedHelpers.findClass(amapLocClass, classLoader)
                                .getConstructor(String::class.java)
                                .newInstance("gps")
                        }
                            .getOrNull()
                return@hookAllMethods location?.also { spoofAMapLocation(it) }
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

private fun LocationHooker.spoofAMapLocation(location: Any) {
    val config = readConfig()?.takeIf { it.active } ?: return
    val motion = spoofedMotion(config, "GCJ-02")
    val setters =
        listOf(
            "setLatitude" to motion.lat,
            "setLongitude" to motion.lng,
            "setLocationType" to 1,
            "setGpsAccuracyStatus" to 1,
            "setSatellites" to config.satelliteCount,
            "setAccuracy" to getJitteredAccuracy(),
        )
    for ((setter, value) in setters) {
        runCatching { XposedHelpers.callMethod(location, setter, value) }
    }
    runCatching { XposedHelpers.setDoubleField(location, "mLatitude", motion.lat) }
    runCatching { XposedHelpers.setDoubleField(location, "mLongitude", motion.lng) }
}

internal fun LocationHooker.hookAMapListenerClass(listenerClass: Class<*>) {
    hookCallback(listenerClass, "onLocationChanged") { chain, _ ->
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
        return@hookCallback chain.proceed(chain.args.toTypedArray())
    }
}
