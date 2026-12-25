package io.github.amahteru.locationspoofer.xposed.hooks

import android.location.GnssStatus
import kotlin.math.PI
import kotlin.math.sin

object GnssFastMockEngine {
    private const val MAX_SATELLITES = 32
    private const val ORBIT_MS = 43_200_000L
    private const val ELEVATION_SWING = 5.0

    private val CONSTELLATION_TYPES =
        intArrayOf(
            5,
            5,
            5,
            5,
            5,
            5,
            5,
            5,
            5,
            5,
            5,
            5,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            3,
            3,
            3,
            3,
            6,
            6,
            6,
            6,
        )

    private val SVID_LIST =
        intArrayOf(
            1,
            2,
            3,
            5,
            6,
            7,
            8,
            9,
            10,
            11,
            13,
            14,
            1,
            3,
            6,
            7,
            8,
            9,
            11,
            14,
            17,
            19,
            21,
            22,
            1,
            2,
            3,
            4,
            1,
            2,
            3,
            5,
        )

    private val BASE_ELEVATIONS =
        floatArrayOf(
            78f,
            65f,
            54f,
            42f,
            38f,
            72f,
            58f,
            49f,
            33f,
            61f,
            45f,
            29f,
            82f,
            69f,
            51f,
            44f,
            36f,
            75f,
            63f,
            47f,
            31f,
            59f,
            41f,
            25f,
            55f,
            43f,
            35f,
            28f,
            60f,
            48f,
            39f,
            22f,
        )

    private val BASE_AZIMUTHS =
        floatArrayOf(
            12f,
            45f,
            78f,
            112f,
            145f,
            178f,
            212f,
            245f,
            278f,
            312f,
            335f,
            25f,
            35f,
            68f,
            95f,
            132f,
            165f,
            198f,
            232f,
            265f,
            298f,
            325f,
            15f,
            52f,
            85f,
            175f,
            265f,
            345f,
            45f,
            135f,
            225f,
            315f,
        )

    private val JITTER_TABLE =
        floatArrayOf(
            -0.8f,
            0.5f,
            1.2f,
            -0.3f,
            0.9f,
            -1.1f,
            0.4f,
            -0.6f,
            1.1f,
            -0.9f,
            0.7f,
            -0.4f,
            1.3f,
            -1.2f,
            0.3f,
            -0.2f,
        )

    fun spoofedGnssStatus(targetCount: Int, enableJitter: Boolean): GnssStatus {
        val now = System.currentTimeMillis()
        val second = (now / 1000L).toInt()
        val orbit = (now % ORBIT_MS).toDouble() / ORBIT_MS
        val builder = GnssStatus.Builder()
        for (i in 0 until targetCount.coerceIn(4, MAX_SATELLITES)) {
            val type = CONSTELLATION_TYPES[i]
            val elevation =
                (BASE_ELEVATIONS[i] + ELEVATION_SWING * sin(2 * PI * orbit + i)).toFloat()
            val azimuth = ((BASE_AZIMUTHS[i] + 360 * orbit) % 360).toFloat()
            val jitter = if (enableJitter) JITTER_TABLE[(second + i) and 15] else 0f
            val cn0 = (34f + (elevation / 90f) * 8f + jitter).coerceIn(30f, 43.5f)
            val carrierFrequency =
                when (type) {
                    GnssStatus.CONSTELLATION_BEIDOU -> 1561098000f
                    GnssStatus.CONSTELLATION_GLONASS -> 1602000000f
                    else -> 1575420000f
                }
            builder.addSatellite(
                type,
                SVID_LIST[i],
                cn0,
                elevation,
                azimuth,
                true,
                true,
                elevation > 18f,
                true,
                carrierFrequency,
                true,
                (cn0 - 2.5f).coerceAtLeast(26f),
            )
        }
        return builder.build()
    }
}
