package io.github.amahteru.locationspoofer.data.model

enum class SimMode(val speedMs: Double) {
    WALKING(1.4),
    RUNNING(3.0),
    CYCLING(5.5),
    DRIVING(15.0),
    CUSTOM(0.0),
}
