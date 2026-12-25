package io.github.amahteru.locationspoofer.xposed.hooks

import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.*
import io.github.libxposed.api.XposedInterface
import java.text.SimpleDateFormat
import java.util.*

private fun baiduCoorTypeOf(source: Any?): String {
    val type = runCatching { XposedHelpers.callMethod(source!!, "getCoorType") as? String }
    return type.getOrNull()?.lowercase()?.takeIf { it in setOf("wgs84", "gcj02", "bd09", "bd09mc") }
        ?: "bd09ll"
}

private fun LocationHooker.baiduMotion(coorType: String, config: SpoofConfig): SpoofedMotion {
    val system =
        when (coorType) {
            "wgs84" -> "WGS-84"
            "gcj02" -> "GCJ-02"
            else -> "BD-09"
        }
    val motion = spoofedMotion(config, system)
    if (coorType != "bd09" && coorType != "bd09mc") return motion
    val (lat, lng) = bd09llToBd09mc(motion.lat, motion.lng)
    return motion.copy(lat = lat, lng = lng)
}

internal fun LocationHooker.hookBaiduSDK(classLoader: ClassLoader) {
    val baiduLocClass = "com.baidu.location.BDLocation"

    val baiduClazz = XposedHelpers.findClassIfExists(baiduLocClass, classLoader)
    if (baiduClazz != null && hookedCallbackClasses.putIfAbsent(baiduClazz, true) == null) {
        try {
            XposedHelpers.hookAllConstructors(baiduClazz) { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray())
                chain.thisObject?.let { spoofBdLocation(it) }
                return@hookAllConstructors result
            }

            fun motion(chain: XposedInterface.Chain, config: SpoofConfig) =
                baiduMotion(baiduCoorTypeOf(chain.thisObject), config)
            hookGetters(
                baiduClazz,
                mapOf(
                    "getLatitude" to { chain, config -> motion(chain, config).lat },
                    "getLongitude" to { chain, config -> motion(chain, config).lng },
                    "getSpeed" to { chain, config -> motion(chain, config).speed * 3.6f },
                    "getDirection" to { chain, config -> motion(chain, config).bearing },
                    "getCoorType" to
                        { chain, _ ->
                            val type = chain.proceed(chain.args.toTypedArray()) as? String
                            if (type.isNullOrEmpty() || type == "null") "bd09ll" else type
                        },
                    "getLocType" to
                        { chain, _ ->
                            val type = chain.proceed(chain.args.toTypedArray())
                            if (type == 161 || type == 601) type else 61
                        },
                    "getRadius" to { _, _ -> getJitteredAccuracy() },
                    "getTime" to { _, _ -> baiduTime() },
                    "getSatelliteNumber" to { _, config -> config.satelliteCount },
                    "getMockGps" to { _, _ -> 0 },
                    "getGpsCheckStatus" to { _, _ -> 1 },
                    "getGpsAccuracyStatus" to { _, _ -> 1 },
                    "hasSpeed" to { _, _ -> true },
                    "hasSateNumber" to { _, _ -> true },
                    "hasAddr" to { _, _ -> true },
                    "hasAddress" to { _, _ -> true },
                ),
            )

            hookAddressFields(baiduClazz)

            XposedBridge.log("[LocationSpoofer] BDLocation method hooks installed")
        } catch (e: Throwable) {
            XposedBridge.log("[LocationSpoofer] BDLocation method hook failed: $e")
        }
    }

    val locationClientClass =
        XposedHelpers.findClassIfExists(
            "com.baidu.location.LocationClient",
            classLoader,
        )
    if (
        locationClientClass != null &&
            hookedCallbackClasses.putIfAbsent(locationClientClass, true) == null
    ) {
        try {
            XposedHelpers.hookAllMethods(
                locationClientClass,
                "registerLocationListener",
            ) { chain, _ ->
                val listener = chain.args[0]
                if (listener != null) baiduRequests.attach(chain.thisObject!!, listener)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
            XposedHelpers.hookAllMethods(
                locationClientClass,
                "unRegisterLocationListener",
            ) { chain, _ ->
                val listener = chain.args[0]
                if (listener != null) baiduRequests.detach(chain.thisObject!!, listener)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
            for (methodName in listOf("start", "restart", "requestLocation")) {
                XposedHelpers.hookAllMethods(locationClientClass, methodName) { chain, _ ->
                    val result = chain.proceed(chain.args.toTypedArray())
                    val client = chain.thisObject!!
                    if (methodName != "requestLocation" || result == 0) {
                        baiduRequests.configure(client, baiduMaxUpdates(client))
                        baiduRequests.resume(client)
                    }
                    return@hookAllMethods result
                }
            }
            XposedHelpers.hookAllMethods(locationClientClass, "stop") { chain, _ ->
                baiduRequests.pause(chain.thisObject!!)
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
            XposedHelpers.hookAllMethods(
                locationClientClass,
                "getLastKnownLocation",
            ) { chain, method ->
                val result = chain.proceed(chain.args.toTypedArray())
                if (readConfig()?.active == true) {
                    return@hookAllMethods result?.also { spoofBdLocation(it) }
                        ?: buildBdLocation(chain.thisObject!!, classLoader)
                }
                return@hookAllMethods result
            }
        } catch (_: Throwable) {}
    }

    val myLocationDataClass =
        XposedHelpers.findClassIfExists("com.baidu.mapapi.map.MyLocationData", classLoader)
    XposedBridge.log(
        "[LocationSpoofer] MyLocationData class found=${myLocationDataClass != null} classLoader=$classLoader"
    )
    if (
        myLocationDataClass != null &&
            hookedCallbackClasses.putIfAbsent(myLocationDataClass, true) == null
    ) {
        try {
            XposedHelpers.hookAllConstructors(myLocationDataClass) { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray())
                val obj = chain.thisObject
                if (obj != null) {
                    val config = readConfig()
                    if (config != null && config.active) {
                        val motion = getCurrentSpoofedMotion("BD-09")
                        if (motion != null) {
                            XposedBridge.logOpenCellIdEvery(
                                "baidu_myLocationData_ctor",
                                "MyLocationData constructor inject lat=${motion.lat} lng=${motion.lng}",
                            )
                            runCatching {
                                XposedHelpers.setDoubleField(obj, "latitude", motion.lat)
                            }
                            try {
                                XposedHelpers.setDoubleField(obj, "longitude", motion.lng)
                            } catch (_: Throwable) {}
                        }
                    }
                }
                return@hookAllConstructors result
            }
        } catch (_: Throwable) {}
    }

    val baiduMapClass =
        XposedHelpers.findClassIfExists("com.baidu.mapapi.map.BaiduMap", classLoader)
    XposedBridge.log(
        "[LocationSpoofer] BaiduMap class found=${baiduMapClass != null} classLoader=$classLoader"
    )
    if (baiduMapClass != null && hookedCallbackClasses.putIfAbsent(baiduMapClass, true) == null) {
        try {
            XposedHelpers.hookAllMethods(baiduMapClass, "setMyLocationData") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && chain.args.isNotEmpty()) {
                    val data = chain.args[0]
                    if (data != null) {
                        val motion = getCurrentSpoofedMotion("BD-09")
                        if (motion != null) {
                            val beforeLat =
                                try {
                                    XposedHelpers.getObjectField(data, "latitude")
                                } catch (_: Throwable) {
                                    null
                                }
                            val beforeLng =
                                try {
                                    XposedHelpers.getObjectField(data, "longitude")
                                } catch (_: Throwable) {
                                    null
                                }
                            XposedBridge.logOpenCellIdEvery(
                                "baidu_setMyLocationData",
                                "setMyLocationData before=($beforeLat,$beforeLng) inject=(${motion.lat},${motion.lng})",
                            )
                            runCatching {
                                XposedHelpers.setDoubleField(data, "latitude", motion.lat)
                            }
                            try {
                                XposedHelpers.setDoubleField(data, "longitude", motion.lng)
                            } catch (_: Throwable) {}
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }
}

private fun baiduTime(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

internal fun LocationHooker.spoofBdLocation(bdLoc: Any, coorType: String = baiduCoorTypeOf(bdLoc)) {
    val config = readConfig()?.takeIf { it.active } ?: return
    val motion = baiduMotion(coorType, config)
    XposedBridge.logOpenCellIdEvery(
        "baidu_spoofBdLocation",
        "spoofBdLocation inject=(${motion.lat},${motion.lng},$coorType)",
    )
    val setters =
        listOf(
            "setLatitude" to motion.lat,
            "setLongitude" to motion.lng,
            "setLocType" to 61,
            "setCoorType" to coorType,
            "setRadius" to getJitteredAccuracy(),
            "setSpeed" to motion.speed * 3.6f,
            "setDirection" to motion.bearing,
            "setSatelliteNumber" to config.satelliteCount,
            "setGpsCheckStatus" to 1,
            "setMockGps" to 0,
            "setTime" to baiduTime(),
        )
    for ((setter, value) in setters) {
        runCatching { XposedHelpers.callMethod(bdLoc, setter, value) }
    }
    val fields =
        listOf(
            "mLatitude" to motion.lat,
            "mLongitude" to motion.lng,
            "latitude" to motion.lat,
            "longitude" to motion.lng,
            "mLocType" to 61,
            "locType" to 61,
            "mCoorType" to coorType,
        )
    for ((field, value) in fields) {
        runCatching { XposedHelpers.setObjectField(bdLoc, field, value) }
    }
}

internal fun LocationHooker.buildBdLocation(client: Any, loader: ClassLoader?): Any =
    XposedHelpers.findClass("com.baidu.location.BDLocation", loader)
        .getConstructor()
        .newInstance()
        .also {
            val option = runCatching { XposedHelpers.callMethod(client, "getLocOption") }
            spoofBdLocation(it, baiduCoorTypeOf(option.getOrNull()))
        }

internal fun isBaiduOnceClient(client: Any): Boolean =
    runCatching {
            val option = XposedHelpers.callMethod(client, "getLocOption")!!
            XposedHelpers.callMethod(option, "isOnceLocation") == true
        }
        .getOrDefault(false)

private fun baiduMaxUpdates(client: Any): Int {
    if (isBaiduOnceClient(client)) return 1
    val isSingle =
        runCatching {
                val option = XposedHelpers.callMethod(client, "getLocOption")!!
                (XposedHelpers.callMethod(option, "getScanSpan") as Int) < 1000 &&
                    XposedHelpers.callMethod(option, "isLocationNotify") == false &&
                    XposedHelpers.callMethod(option, "getAutoNotifyMinTimeInterval") == 0
            }
            .getOrDefault(false)
    return if (isSingle) 1 else LocationRequests.UNLIMITED
}

internal fun LocationHooker.hookBaiduListenerClass(listenerClass: Class<*>) {
    hookCallback(listenerClass, "onReceiveLocation") { chain, _ ->
        baiduRequests.delivered(chain.thisObject)
        val bdLoc = chain.args.getOrNull(0)
        if (bdLoc != null) spoofBdLocation(bdLoc)
        return@hookCallback chain.proceed(chain.args.toTypedArray())
    }
}
