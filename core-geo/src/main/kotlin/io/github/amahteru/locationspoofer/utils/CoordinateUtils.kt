package io.github.amahteru.locationspoofer.utils

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

object CoordinateUtils {

    private const val PI = Math.PI
    private const val A = 6378245.0
    private const val EE = 0.00669342162296594
    private const val BD_PI = PI * 3000.0 / 180.0

    @Serializable data class LatLng(val lat: Double, val lng: Double)

    fun format(value: Double): String = String.format(Locale.US, "%.6f", value)

    fun wgs84ToGcj02(wgsLat: Double, wgsLng: Double): LatLng {
        if (outOfChina(wgsLat, wgsLng)) return LatLng(wgsLat, wgsLng)
        val dLat = transformLat(wgsLng - 105.0, wgsLat - 35.0)
        val dLng = transformLng(wgsLng - 105.0, wgsLat - 35.0)
        val radLat = wgsLat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        val newLat = wgsLat + (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI)
        val newLng = wgsLng + (dLng * 180.0) / (A / sqrtMagic * cos(radLat) * PI)
        return LatLng(newLat, newLng)
    }

    fun gcj02ToWgs84(gcjLat: Double, gcjLng: Double): LatLng {
        if (outOfChina(gcjLat, gcjLng)) return LatLng(gcjLat, gcjLng)
        var wgsLat = gcjLat
        var wgsLng = gcjLng
        for (i in 0 until 3) {
            val curr = wgs84ToGcj02(wgsLat, wgsLng)
            wgsLat -= (curr.lat - gcjLat)
            wgsLng -= (curr.lng - gcjLng)
        }
        return LatLng(wgsLat, wgsLng)
    }

    fun gcj02ToBd09(gcjLat: Double, gcjLng: Double): LatLng {
        val x = gcjLng
        val y = gcjLat
        val z = sqrt(x * x + y * y) + 0.00002 * sin(y * BD_PI)
        val theta = Math.atan2(y, x) + 0.000003 * cos(x * BD_PI)
        val bdLng = z * cos(theta) + 0.0065
        val bdLat = z * sin(theta) + 0.006
        return LatLng(bdLat, bdLng)
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLng(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }

    private fun outOfChina(lat: Double, lng: Double): Boolean {
        var isOutside = true
        var previous = chinaOutline.last()
        for (point in chinaOutline) {
            if ((point.lat > lat) != (previous.lat > lat)) {
                val ratio = (lat - point.lat) / (previous.lat - point.lat)
                if (lng < point.lng + ratio * (previous.lng - point.lng)) isOutside = !isOutside
            }
            previous = point
        }
        return isOutside
    }

    private val chinaOutline =
        ("73.4,39.2 73.8,40.2 74.7,40.7 76.2,40.7 76.7,41.2 77.9,41.3 79.8,42.2 80.4,43.4 " +
                "79.7,45.1 82.0,45.6 83.0,47.4 85.1,47.3 85.5,48.5 86.9,49.3 87.9,49.4 88.9,48.4 " +
                "90.5,47.8 91.3,46.8 91.3,45.4 93.5,45.2 95.5,44.5 96.5,43.1 101.6,42.8 104.9,41.9 " +
                "106.7,42.5 110.2,43.0 111.3,43.8 111.2,44.5 111.7,45.2 113.5,45.0 114.5,45.6 " +
                "115.6,45.7 116.5,46.5 118.7,47.0 118.9,47.4 118.3,47.7 115.8,47.5 115.3,48.2 " +
                "116.6,50.0 117.9,49.8 118.8,50.3 120.1,52.0 119.8,52.9 120.8,53.5 123.4,53.8 " +
                "125.8,53.2 126.7,52.3 127.9,49.9 130.8,49.1 131.4,48.0 134.3,48.6 135.0,48.3 " +
                "134.9,47.6 133.3,44.9 132.0,45.0 131.4,44.6 131.5,43.4 131.1,42.5 130.5,42.2 " +
                "130.0,42.3 128.3,41.2 126.8,41.3 123.7,39.3 123.4,38.7 122.6,38.8 121.6,38.3 " +
                "121.8,38.0 123.0,37.7 122.8,36.7 121.4,36.3 120.0,35.0 122.9,30.9 122.0,28.1 " +
                "120.3,26.3 120.1,25.2 116.7,22.6 112.9,21.2 111.1,21.0 110.9,20.5 111.3,19.4 " +
                "110.7,18.5 109.6,17.8 108.3,18.4 108.2,19.4 109.1,20.5 108.6,21.1 106.6,21.7 " +
                "106.1,22.6 105.2,22.9 104.0,22.3 102.6,22.3 102.0,22.1 101.8,20.9 100.1,21.2 " +
                "99.0,21.9 99.1,22.7 98.4,23.7 97.3,23.9 97.3,24.8 98.2,25.9 98.4,27.1 97.7,28.0 " +
                "96.4,28.2 95.9,29.0 94.5,28.8 92.0,27.5 89.9,28.0 88.8,27.1 88.2,27.6 86.0,27.6 " +
                "81.9,29.9 81.0,29.8 78.7,31.1 78.1,32.5 78.7,33.1 78.4,34.2 77.6,35.2 76.0,35.6 " +
                "75.4,36.5 74.3,36.9 74.5,38.1 73.7,38.4")
            .split(' ')
            .map { point ->
                val (lng, lat) = point.split(',').map { it.toDouble() }
                LatLng(lat, lng)
            }
}
