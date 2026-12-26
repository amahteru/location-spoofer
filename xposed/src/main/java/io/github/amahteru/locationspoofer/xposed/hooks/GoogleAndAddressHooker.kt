package io.github.amahteru.locationspoofer.xposed.hooks

import android.location.Location
import io.github.amahteru.locationspoofer.model.SpoofAddress
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.LocationRequests
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.amahteru.locationspoofer.xposed.utils.attempt
import java.lang.reflect.Method
import java.lang.reflect.Proxy

private val addressGetters =
    listOf(
        "getCity",
        "getProvince",
        "getDistrict",
        "getAddress",
        "getAddrStr",
        "getCountry",
        "getCountryCode",
        "getNation",
        "getStreet",
        "getRoad",
        "getStreetNum",
        "getStreetNumber",
        "getStreetNo",
        "getCityCode",
        "getAdCode",
        "getPoiName",
        "getAoiName",
        "getTown",
        "getTownCode",
        "getVillage",
        "getLocationDescribe",
        "getDescription",
        "getFloor",
        "getBuildingId",
        "getBuildingID",
        "getBuildingName",
        "getPoiList",
        "getPoiRegion",
    )

internal fun SpoofAddress.fieldValue(getter: String): String =
    when (getter) {
        "getCity" -> city
        "getProvince" -> province
        "getDistrict" -> district
        "getAddress",
        "getAddrStr" -> text
        "getCountry",
        "getNation" -> country
        "getStreet",
        "getRoad" -> street
        "getStreetNum",
        "getStreetNumber",
        "getStreetNo" -> streetNum
        "getPoiName",
        "getAoiName" -> poiName
        "getLocationDescribe",
        "getDescription" -> if (poiName.isNotEmpty()) "在${poiName}附近" else ""
        else -> ""
    }

private fun buildBaiduAddress(addressClass: Class<*>, address: SpoofAddress): Any? {
    val builderClass =
        XposedHelpers.findClass("${addressClass.name}\$Builder", addressClass.classLoader)
    val builder = XposedHelpers.newInstance(builderClass)
    for (field in listOf("country", "province", "city", "district", "street", "streetNumber")) {
        val getter = "get" + field.replaceFirstChar { it.uppercase() }
        XposedHelpers.callMethod(builder, field, address.fieldValue(getter))
    }
    return XposedHelpers.callMethod(builder, "build")
}

internal fun LocationHooker.hookAddressFields(clazz: Class<*>) {
    for (getter in addressGetters) {
        XposedHelpers.hookAllMethods(clazz, getter) { chain, method ->
            val config = readConfig()
            if (config == null || !config.active) {
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
            val type = (method as Method).returnType
            return@hookAllMethods when {
                type == String::class.java -> config.address.fieldValue(getter)
                type.name == "com.baidu.location.Address" ->
                    runCatching { buildBaiduAddress(type, config.address) }.getOrNull()
                type == List::class.java -> emptyList<Any>()
                else -> LocationHooker.primitiveDefault(type)
            }
        }
    }
}

internal fun LocationHooker.hookGoogleFusedLocation(classLoader: ClassLoader) {
    try {
        val clientClazz =
            XposedHelpers.findClass(
                "com.google.android.gms.location.FusedLocationProviderClient",
                classLoader,
            )
        if (hookedCallbackClasses.putIfAbsent(clientClazz, true) != null) return
        hookFusedClientClass(clientClazz)
        XposedHelpers.hookAllMethods(
            XposedHelpers.findClass(
                "com.google.android.gms.location.LocationServices",
                classLoader,
            ),
            "getFusedLocationProviderClient",
        ) { chain, _ ->
            chain.proceed(chain.args.toTypedArray())?.also {
                if (hookedCallbackClasses.putIfAbsent(it.javaClass, true) == null)
                    hookFusedClientClass(it.javaClass)
            }
        }
        XposedBridge.log("[LocationSpoofer] Google FusedLocationProvider hooks installed")
    } catch (_: Throwable) {
        XposedBridge.log("[LocationSpoofer] Google Play Services location not found, skipped")
    }
}

private fun LocationHooker.hookFusedClientClass(clientClazz: Class<*>) {
    XposedHelpers.hookAllMethods(clientClazz, "requestLocationUpdates") { chain, _ ->
        val callback =
            chain.args.firstOrNull {
                LocationHooker.hasTypeByName(
                    it?.javaClass,
                    "com.google.android.gms.location.LocationCallback",
                )
            } ?: return@hookAllMethods chain.proceed(chain.args.toTypedArray())
        val options = chain.args[0]!!
        val maxUpdates = runCatching { XposedHelpers.callMethod(options, "getNumUpdates") as Int }
        val expiresAt = runCatching {
            XposedHelpers.callMethod(options, "getExpirationTime") as Long
        }
        val request =
            fusedRequests.start(
                owner = chain.thisObject!!,
                listener = callback,
                maxUpdates = maxUpdates.getOrDefault(LocationRequests.UNLIMITED),
                expiresAt = expiresAt.getOrDefault(Long.MAX_VALUE),
            )
        return@hookAllMethods try {
            chain.proceed(chain.args.toTypedArray())?.also { task ->
                onPermissionDenied(task) { fusedRequests.drop(request) }
            }
        } catch (e: Throwable) {
            fusedRequests.drop(request)
            throw e
        }
    }

    XposedHelpers.hookAllMethods(clientClazz, "removeLocationUpdates") { chain, _ ->
        chain.args.forEach { if (it != null) fusedRequests.remove(it) }
        return@hookAllMethods chain.proceed(chain.args.toTypedArray())
    }
}

private fun onPermissionDenied(task: Any, action: () -> Unit) {
    attempt {
        val loader = task.javaClass.classLoader
        val type = XposedHelpers.findClass("com.google.android.gms.tasks.OnFailureListener", loader)
        val listener =
            Proxy.newProxyInstance(loader, arrayOf(type)) { proxy, method, args ->
                when (method.name) {
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.getOrNull(0)
                    "toString" -> type.name
                    else -> if (args?.firstOrNull() is SecurityException) action() else null
                }
            }
        XposedHelpers.callMethod(task, "addOnFailureListener", listener)
    }
}

internal fun LocationHooker.hookFusedCallbackClass(callbackClass: Class<*>) {
    hookCallback(callbackClass, "onLocationResult") { chain, _ ->
        fusedRequests.delivered(chain.thisObject)
        val config = readConfig()
        val result = chain.args.getOrNull(0)
        if (
            config != null &&
                config.active &&
                result != null &&
                currentPackageName.substringBefore(":") != "io.github.amahteru.locationspoofer"
        ) {
            attempt {
                val locations = XposedHelpers.callMethod(result, "getLocations") as? List<*>
                for (loc in locations.orEmpty().filterIsInstance<Location>()) {
                    val motion = getCurrentSpoofedMotion("WGS-84") ?: break
                    applySpoofedFix(loc, motion, config)
                }
            }
        }
        return@hookCallback chain.proceed(chain.args.toTypedArray())
    }
}
