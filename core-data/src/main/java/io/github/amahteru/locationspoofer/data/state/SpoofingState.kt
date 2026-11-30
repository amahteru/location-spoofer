package io.github.amahteru.locationspoofer.data.state

import io.github.amahteru.locationspoofer.model.SignalEnvironment

object SpoofingState {
    var isActive = false
    var latitude = 0.0
    var longitude = 0.0
    var environment = SignalEnvironment()
    var startTimestamp = 0L
    var isRouteMode = false

    var realismLevel = -1
    var speedFluctuationPct = -1

    var routeDistanceOffset = 0.0
}
