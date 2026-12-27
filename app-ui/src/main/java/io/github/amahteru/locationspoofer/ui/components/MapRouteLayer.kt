package io.github.amahteru.locationspoofer.ui.components

import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng

class MapRouteLayer {
    private var line: AppMapPolyline? = null
    private val markers = MapMarkerLayer()

    fun update(
        map: AppMapController,
        points: List<LatLng>,
        palette: MapPalette,
        showWaypoints: Boolean = true,
        extraMarkers: Map<Any, MapMarkerSpec> = emptyMap(),
    ) {
        val path = points.map { it.lat to it.lng }
        if (path.size >= 2) {
            line?.setPoints(path)
                ?: run { line = map.addPolyline(path, palette.route, MAP_LINE_WIDTH_DP) }
        } else {
            line?.remove()
            line = null
        }
        markers.update(
            map,
            buildMap {
                points.forEachIndexed { index, point ->
                    val style =
                        when {
                            index == 0 -> palette.start
                            index == points.lastIndex -> palette.end
                            !showWaypoints -> return@forEachIndexed
                            else -> palette.waypoint(index + 1)
                        }
                    put(index, MapMarkerSpec(point.lat, point.lng, style))
                }
                putAll(extraMarkers)
            },
        )
    }

    fun reset() {
        line = null
        markers.reset()
    }
}
