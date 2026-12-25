package io.github.amahteru.locationspoofer.xposed.hooks

import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.RouteEngine
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.amahteru.locationspoofer.xposed.utils.getAppTargetCoordinate
import java.util.*

private const val NMEA_UNITS_PER_MINUTE = 100_000L

internal fun LocationHooker.hookNmea(classLoader: ClassLoader) {
    val transport =
        XposedHelpers.findClassIfExists(
            "android.location.LocationManager\$GnssNmeaTransport",
            classLoader,
        ) ?: return
    XposedHelpers.hookAllMethods(transport, "onNmeaReceived") { chain, _ ->
        val args = chain.args.toTypedArray()
        args[1] = spoofNmeaMessage(args[1] as String) ?: return@hookAllMethods null
        return@hookAllMethods chain.proceed(args)
    }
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
            fields[index] = nmeaAngle(targetLat, 2)
            fields[index + 1] = if (targetLat >= 0) "N" else "S"
            fields[index + 2] = nmeaAngle(targetLng, 3)
            fields[index + 3] = if (targetLng >= 0) "E" else "W"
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

private fun nmeaAngle(value: Double, degreeDigits: Int): String {
    val units = Math.round(Math.abs(value) * 60 * NMEA_UNITS_PER_MINUTE)
    val unitsPerDegree = 60 * NMEA_UNITS_PER_MINUTE
    return String.format(
        Locale.US,
        "%0${degreeDigits}d%08.5f",
        units / unitsPerDegree,
        (units % unitsPerDegree) / NMEA_UNITS_PER_MINUTE.toDouble(),
    )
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
