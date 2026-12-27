package io.github.amahteru.locationspoofer.data.model

import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng

data class SavedRoute(val name: String, val points: List<LatLng>, val id: Long)
