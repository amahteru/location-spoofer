package io.github.amahteru.locationspoofer.ui.components

import io.github.amahteru.locationspoofer.data.db.CollectionRouteRecord
import io.github.amahteru.locationspoofer.data.model.geometry

object CollectionRouteMapHelper {
    const val MAX_ROUTES = 20

    fun draw(controller: AppMapController, route: CollectionRouteRecord, palette: MapPalette) {
        val points = route.geometry()
        if (points.size < 2) return
        controller.addPolyline(points.map { it.lat to it.lng }, palette.route, MAP_LINE_WIDTH_DP)
        controller.addMarker(points.first().lat, points.first().lng, palette.start)
        controller.addMarker(points.last().lat, points.last().lng, palette.end)
    }
}
