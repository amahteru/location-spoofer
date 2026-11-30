package io.github.amahteru.locationspoofer.utils

import io.github.amahteru.locationspoofer.model.CellTower
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.*

class OpenCellIdClient {
    private val client = OkHttpClient()

    suspend fun fetchCellData(lat: Double, lng: Double, token: String): List<CellTower> =
        withContext(Dispatchers.IO) {
            for (box in buildSearchBoxes(lat, lng)) {
                val url =
                    "https://opencellid.org/cell/getInArea?key=$token&BBOX=${box.latMin},${box.lonMin},${box.latMax},${box.lonMax}&format=json&limit=20"
                val request = Request.Builder()
                    .url(url)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("OpenCellID ${response.code}")
                    val cells = Json.parseToJsonElement(response.body.string()).jsonObject["cells"] as? JsonArray
                    if (!cells.isNullOrEmpty()) {
                        val normalizedCells = normalizeOpenCellIdCells(cells)
                        if (normalizedCells.isNotEmpty()) return@withContext normalizedCells
                    }
                }
            }
            emptyList()
        }

    private data class BBox(
        val latMin: Double,
        val lonMin: Double,
        val latMax: Double,
        val lonMax: Double
    )

    private fun buildSearchBoxes(lat: Double, lng: Double): List<BBox> {
        val initialHalfSpan = 0.005
        val gridHalfSpan = 0.008
        val gridStep = gridHalfSpan * 2
        val boxes = mutableListOf(bbox(lat, lng, initialHalfSpan))

        for (ring in 0..2) {
            for (x in -ring..ring) {
                for (y in -ring..ring) {
                    if (ring > 0 && kotlin.math.abs(x) != ring && kotlin.math.abs(y) != ring) continue
                    val centerLat = lat + y * gridStep
                    val centerLng = lng + x * gridStep
                    val box = bbox(centerLat, centerLng, gridHalfSpan)
                    if (boxes.none { it == box }) boxes.add(box)
                }
            }
        }

        return boxes
    }

    private fun bbox(lat: Double, lng: Double, halfSpan: Double): BBox {
        return BBox(
            latMin = (lat - halfSpan).coerceAtLeast(-90.0),
            lonMin = (lng - halfSpan).coerceAtLeast(-180.0),
            latMax = (lat + halfSpan).coerceAtMost(90.0),
            lonMax = (lng + halfSpan).coerceAtMost(180.0)
        )
    }

    private fun normalizeOpenCellIdCells(cells: JsonArray): List<CellTower> =
        cells.mapIndexedNotNull { i, element ->
            val source = element as? JsonObject ?: return@mapIndexedNotNull null
            val type = normalizeRadioType(source.string("radio") ?: source.string("type") ?: "LTE")
            val mcc = source.positiveInt("mcc", default = 460)
            val mnc = source.positiveInt("mnc", "net", default = 0)
            val area = source.positiveInt("tac", "lac", "area", default = 0)
            val cellId = source.positiveInt("ci", "cid", "cellid", "cell", default = 0)
            if (area <= 0 || cellId <= 0) return@mapIndexedNotNull null

            CellTower(
                type = type,
                mcc = mcc,
                mnc = mnc,
                tac = area,
                lac = area,
                ci = cellId,
                cid = cellId,
                pci = source.positiveInt("pci", default = (cellId % 504).coerceIn(0, 503)),
                dbm = signalDbm(source, i),
                isRegistered = i == 0
            )
        }

    private fun normalizeRadioType(radio: String): String {
        return when (radio.uppercase(Locale.US)) {
            "GSM" -> "GSM"
            "UMTS", "WCDMA" -> "WCDMA"
            "NR", "NR5G", "5G" -> "NR"
            "CDMA" -> "CDMA"
            else -> "LTE"
        }
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }

    private fun JsonObject.positiveInt(vararg keys: String, default: Int): Int =
        keys.firstNotNullOfOrNull { key -> int(key)?.takeIf { it > 0 } } ?: default

    private fun signalDbm(source: JsonObject, index: Int): Int =
        listOf("dbm", "averageSignalStrength", "signal")
            .firstNotNullOfOrNull { key -> source.int(key)?.takeIf { it in -140..-40 } }
            ?: (-70 - index * 3).coerceAtLeast(-110)
}
