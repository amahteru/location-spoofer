package io.github.amahteru.locationspoofer.data.state

object SpoofingState {
    var isActive = false
    var latitude = 0.0
    var longitude = 0.0
    var wifiJson = "{}"
    var cellJson = "[]"
    var bluetoothJson = "[]"
    var startTimestamp = 0L
    var isRouteMode = false

    var realismLevel = -1
    var speedFluctuationPct = -1

    var routeDistanceOffset = 0.0
}
