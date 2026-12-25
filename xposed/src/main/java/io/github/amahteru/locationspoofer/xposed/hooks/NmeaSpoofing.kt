package io.github.amahteru.locationspoofer.xposed.hooks

import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.RouteEngine
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.getAppTargetCoordinate
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.*

internal fun LocationHooker.createOnNmeaMessageListenerProxy(
    original: Any,
    classLoader: ClassLoader,
): Any {
    val interfaceClass = classLoader.loadClass("android.location.OnNmeaMessageListener")
    val proxy =
        Proxy.newProxyInstance(
            classLoader,
            arrayOf(interfaceClass),
            object : InvocationHandler {
                override fun invoke(
                    proxy: Any,
                    method: Method,
                    args: Array<out Any>?,
                ): Any? {
                    if (method.name == "onNmeaMessage" && args != null && args.size >= 1) {
                        val originalMsg = args[0] as? String
                        if (originalMsg != null) {
                            val spoofedMsg = spoofNmeaMessage(originalMsg)
                            if (spoofedMsg == null) return null
                            val newArgs = arrayOfNulls<Any>(args.size)
                            for (i in args.indices) {
                                newArgs[i] = if (i == 0) spoofedMsg else args[i]
                            }
                            return method.invoke(original, *newArgs)
                        }
                    }
                    val methodArgs =
                        if (args == null) emptyArray<Any>() else Array(args.size) { i -> args[i] }
                    return method.invoke(original, *methodArgs)
                }
            },
        )
    return proxy
}

internal fun LocationHooker.createGpsStatusNmeaListenerProxy(
    original: Any,
    classLoader: ClassLoader,
): Any {
    val interfaceClass = classLoader.loadClass("android.location.GpsStatus\$NmeaListener")
    val proxy =
        Proxy.newProxyInstance(
            classLoader,
            arrayOf(interfaceClass),
            object : InvocationHandler {
                override fun invoke(
                    proxy: Any,
                    method: Method,
                    args: Array<out Any>?,
                ): Any? {
                    if (method.name == "onNmeaReceived" && args != null && args.size >= 2) {
                        val originalMsg = args[1] as? String
                        if (originalMsg != null) {
                            val spoofedMsg = spoofNmeaMessage(originalMsg)
                            if (spoofedMsg == null) return null
                            val newArgs = arrayOfNulls<Any>(args.size)
                            for (i in args.indices) {
                                newArgs[i] = if (i == 1) spoofedMsg else args[i]
                            }
                            return method.invoke(original, *newArgs)
                        }
                    }
                    val methodArgs =
                        if (args == null) emptyArray<Any>() else Array(args.size) { i -> args[i] }
                    return method.invoke(original, *methodArgs)
                }
            },
        )
    return proxy
}

internal fun LocationHooker.spoofNmeaMessage(sentence: String): String? {
    try {
        val config = readConfig() ?: return sentence
        if (!config.active) return sentence

        val motion = RouteEngine.calculateCurrentPosition(config)
        val targetCoords = getAppTargetCoordinate(motion.lat, motion.lng, "WGS-84")
        val targetLat = targetCoords.first
        val targetLng = targetCoords.second

        val parts = sentence.split("*")
        val mainPart = parts[0]
        val fields = mainPart.split(",").toMutableList()

        fun putPosition(index: Int) {
            val (latStr, latDir) = convertToNmeaLatitude(targetLat)
            val (lngStr, lngDir) = convertToNmeaLongitude(targetLng)
            fields[index] = latStr
            fields[index + 1] = latDir
            fields[index + 2] = lngStr
            fields[index + 3] = lngDir
        }

        val knots = String.format(Locale.US, "%.2f", motion.speed * 1.943844f)
        val course = String.format(Locale.US, "%.1f", motion.bearing)
        when (val type = fields[0].takeLast(3)) {
            "RMC" -> {
                fields[2] = "A"
                putPosition(3)
                fields[7] = knots
                fields[8] = course
                if (fields.size > 12) fields[12] = "A"
            }

            "GGA",
            "GNS" -> {
                putPosition(2)
                fields[6] = if (type == "GGA") "1" else "A".repeat(maxOf(1, fields[6].length))
                fields[7] = config.satelliteCount.toString()
                fields[8] = "0.8"
                fields[9] = String.format(Locale.US, "%.1f", RouteEngine.realisticAltitude(config))
            }

            "GLL" -> {
                putPosition(1)
                fields[6] = "A"
                if (fields.size > 7) fields[7] = "A"
            }

            "VTG" -> {
                fields[1] = course
                fields[3] = ""
                fields[5] = knots
                fields[7] = String.format(Locale.US, "%.2f", motion.speed * 3.6f)
                if (fields.size > 9) fields[9] = "A"
            }

            "ZDA" -> return sentence
            else -> return null
        }

        val newMainPart = fields.joinToString(",")
        val newChecksum = calculateNmeaChecksum(newMainPart)

        val tail =
            if (parts.size > 1) {
                val rawTail = parts[1]
                val lineEnding = rawTail.substring(Math.min(2, rawTail.length))
                "*$newChecksum$lineEnding"
            } else {
                "*$newChecksum"
            }
        return newMainPart + tail
    } catch (e: Exception) {
        XposedBridge.log(e)
        return null
    }
}

internal fun LocationHooker.convertToNmeaLatitude(lat: Double): Pair<String, String> {
    val absLat = Math.abs(lat)
    val degrees = absLat.toInt()
    val minutes = (absLat - degrees) * 60.0
    val latStr = String.format(Locale.US, "%02d%08.5f", degrees, minutes)
    val dir = if (lat >= 0) "N" else "S"
    return Pair(latStr, dir)
}

internal fun LocationHooker.convertToNmeaLongitude(lng: Double): Pair<String, String> {
    val absLng = Math.abs(lng)
    val degrees = absLng.toInt()
    val minutes = (absLng - degrees) * 60.0
    val lngStr = String.format(Locale.US, "%03d%08.5f", degrees, minutes)
    val dir = if (lng >= 0) "E" else "W"
    return Pair(lngStr, dir)
}

internal fun LocationHooker.calculateNmeaChecksum(sentence: String): String {
    var checksum = 0
    val startIndex = if (sentence.startsWith("$")) 1 else 0
    val endIndex = sentence.indexOf('*')
    val limit = if (endIndex != -1) endIndex else sentence.length
    for (i in startIndex until limit) {
        checksum = checksum xor sentence[i].code
    }
    return String.format(Locale.US, "%02X", checksum)
}
