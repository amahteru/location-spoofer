package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.ui.unit.Density
import io.github.amahteru.locationspoofer.ui.components.AppMapController
import io.github.amahteru.locationspoofer.ui.components.MapCameraInsets
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import kotlin.math.cos

fun AppMapController.fitRoute(
    points: List<LatLng>,
    density: Density,
    insets: MapCameraInsets,
) {
    if (points.isEmpty()) return
    val centerLat = (points.minOf { it.lat } + points.maxOf { it.lat }) / 2
    val centerLng = (points.minOf { it.lng } + points.maxOf { it.lng }) / 2
    val halfLat = MIN_ROUTE_SPAN_M / 2 / METERS_PER_DEGREE
    val halfLng = halfLat / cos(Math.toRadians(centerLat))
    val area =
        points.map { it.lat to it.lng } +
            listOf(
                centerLat - halfLat to centerLng - halfLng,
                centerLat + halfLat to centerLng + halfLng,
            )
    with(density) {
        fitBounds(
            area,
            insets.left.roundToPx(),
            insets.top.roundToPx(),
            insets.right.roundToPx(),
            insets.bottom.roundToPx(),
        )
    }
}

private const val MIN_ROUTE_SPAN_M = 300.0
private const val METERS_PER_DEGREE = 111_320.0
