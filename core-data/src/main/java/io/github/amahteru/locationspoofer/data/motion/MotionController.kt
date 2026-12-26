package io.github.amahteru.locationspoofer.data.motion

import android.util.Log
import io.github.amahteru.locationspoofer.data.model.RoutePoint
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import io.github.amahteru.locationspoofer.utils.GeoMath
import io.github.amahteru.locationspoofer.utils.MotionRealism
import io.github.amahteru.locationspoofer.utils.RoutePath
import kotlin.math.abs
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

class MotionController(
    private val sink: MotionSink,
    private val realismParams: () -> Pair<Int, Int>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val autoTick: Boolean = true,
) {
    interface MotionSink {
        suspend fun write(state: State, speedMs: Double, timestamp: Long)

        suspend fun saveRoute(name: String, points: List<RoutePoint>)
    }

    enum class Mode {
        IDLE,
        STATIC,
        ROUTE,
        MANUAL,
    }

    data class SpeedPreset(val name: String, val speedMs: Double)

    data class Route(
        val path: RoutePath,
        val stopAtDestination: Boolean,
        val startTimestamp: Long,
        val offset: Double = 0.0,
        val pausedAt: LatLng? = null,
        val arrived: Boolean = false,
    )

    data class State(
        val mode: Mode = Mode.IDLE,
        val lat: Double = 0.0,
        val lng: Double = 0.0,
        val bearing: Float = 0f,
        val route: Route? = null,
        val returning: Boolean = false,
        val preset: SpeedPreset = PRESETS.first(),
        val customPreset: SpeedPreset? = null,
        val recording: Boolean = false,
        val recordedDistanceM: Double = 0.0,
        val hasPendingRecording: Boolean = false,
    ) {
        val active: Boolean
            get() = mode != Mode.IDLE

        val hasRoute: Boolean
            get() = route != null

        val paused: Boolean
            get() = route?.pausedAt != null

        val arrived: Boolean
            get() = route?.arrived == true

        val awaitingDeparture: Boolean
            get() = paused && route?.offset == 0.0

        val joystickEnabled: Boolean
            get() = active && mode != Mode.ROUTE && !returning
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null

    private var joyBearing = 0.0
    private var joyIntensity = 0f
    private var lastTickTs = 0L

    private var lastWriteTs = 0L
    private var lastWrittenBearing = 0f
    private var lastWrittenSpeed = 0.0

    private val recorded = ArrayList<LatLng>()

    private var writes = Channel<suspend () -> Unit>(Channel.CONFLATED)
    private var writer: Job? = null

    @Synchronized
    fun onStaticStarted(lat: Double, lng: Double) {
        beginSession()
        _state.update {
            it.copy(mode = Mode.STATIC, lat = lat, lng = lng, route = null, returning = false)
        }
        stopTicking()
    }

    @Synchronized
    fun onRouteStarted(
        points: List<RoutePoint>,
        preset: SpeedPreset,
        stopAtDestination: Boolean,
        startTimestamp: Long,
        startPaused: Boolean = false,
    ) {
        val path = RoutePath(points.map { LatLng(it.lat, it.lng) })
        if (!path.isValid) return
        val start = path.points.first()
        beginRoute(
            Route(path, stopAtDestination, startTimestamp, pausedAt = start.takeIf { startPaused }),
            preset,
            start,
        )
    }

    @Synchronized
    fun onStopped() {
        beginSession()
        _state.update { it.copy(mode = Mode.IDLE, route = null, returning = false) }
        stopTicking()
    }

    @Synchronized
    fun restore(config: SpoofConfig) {
        val path = RoutePath(config.routePoints)
        if (!path.isValid) return onStaticStarted(config.lat, config.lng)
        val offset = config.routeDistanceOffset
        val pausedAt =
            path
                .positionAt(offset, config.stopAtDestination)
                .takeUnless { config.isRouteMode }
                ?.let { LatLng(it.lat, it.lng) }
        beginRoute(
            Route(path, config.stopAtDestination, config.startTimestamp, offset, pausedAt),
            if (config.isRouteMode) SpeedPreset(config.simMode, config.speedMs)
            else
                SpeedPreset(config.routeSimMode, config.routeSpeedMs).takeIf { it.speedMs > 0.0 }
                    ?: PRESETS.first(),
            LatLng(config.lat, config.lng),
        )
    }

    private fun beginRoute(route: Route, preset: SpeedPreset, position: LatLng) {
        beginSession()
        _state.update {
            it.copy(
                    mode = if (route.pausedAt != null) Mode.MANUAL else Mode.ROUTE,
                    lat = position.lat,
                    lng = position.lng,
                    route = route,
                    returning = false,
                    preset = preset,
                    customPreset = preset.takeIf { p -> PRESETS.none { it.name == p.name } },
                )
                .advanced(clock(), 0.0)
        }
        ensureTicking()
    }

    private fun beginSession() {
        if (_state.value.recording) finishRecording()
        joyIntensity = 0f
        writer?.cancel()
        val sessionWrites = Channel<suspend () -> Unit>(Channel.CONFLATED)
        writes = sessionWrites
        writer = scope.launch {
            for (write in sessionWrites) {
                try {
                    write()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("LocationSpoofer", "Motion config write failed", e)
                }
            }
        }
    }

    @Synchronized
    fun joystick(bearing: Double, intensity: Float) {
        val s = _state.value
        if (!s.joystickEnabled) return
        if (intensity > 0f && s.mode == Mode.STATIC) {
            _state.update { it.copy(mode = Mode.MANUAL) }
            ensureTicking()
        }
        val wasMoving = joyIntensity > 0f
        joyBearing = bearing
        joyIntensity = intensity.coerceIn(0f, 1f)
        if (wasMoving && joyIntensity == 0f) {
            requestWrite(_state.value, 0.0, clock())
        }
    }

    @Synchronized
    fun pause() {
        val s = _state.value
        val route = s.route ?: return
        if (s.mode != Mode.ROUTE) return
        val now = clock()
        val traveled = traveled(route, s.preset, now)
        val position = route.path.positionAt(traveled, route.stopAtDestination)
        val pausedAt = LatLng(position.lat, position.lng)
        joyIntensity = 0f
        val paused =
            s.copy(
                mode = Mode.MANUAL,
                lat = position.lat,
                lng = position.lng,
                bearing = position.bearing,
                route = route.copy(offset = traveled, pausedAt = pausedAt),
            )
        _state.value = paused
        requestWrite(paused, 0.0, now)
    }

    @Synchronized
    fun resume() {
        if (!_state.value.paused) return
        joyIntensity = 0f
        _state.update { it.copy(returning = true) }
        advance(clock(), 0.0)
    }

    @Synchronized
    fun setSpeedPreset(preset: SpeedPreset) {
        val now = clock()
        val next = _state.updateAndGet { s ->
            val route = s.route
            s.copy(
                preset = preset,
                route =
                    if (s.mode == Mode.ROUTE && route != null)
                        route.copy(
                            offset = traveled(route, s.preset, now),
                            startTimestamp = now,
                        )
                    else route,
            )
        }
        if (next.hasRoute) requestWrite(next, lastWrittenSpeed, now)
    }

    @Synchronized
    fun startRecording() {
        val s = _state.value
        if (!s.active || s.recording) return
        recorded.clear()
        recorded += LatLng(s.lat, s.lng)
        _state.update {
            it.copy(recording = true, recordedDistanceM = 0.0, hasPendingRecording = false)
        }
    }

    @Synchronized
    fun stopRecording() {
        if (_state.value.recording) finishRecording()
    }

    suspend fun saveRecording(name: String): Boolean {
        if (name.isBlank()) return false
        val points =
            synchronized(this) { recorded.map { RoutePoint(it.lat, it.lng) } }
                .takeIf { it.size >= 2 } ?: return false
        sink.saveRoute(name.trim(), points)
        discardRecording()
        return true
    }

    @Synchronized
    fun discardRecording() {
        recorded.clear()
        _state.update {
            it.copy(recording = false, hasPendingRecording = false, recordedDistanceM = 0.0)
        }
    }

    private fun finishRecording() {
        val s = _state.value
        appendRecordedPoint(LatLng(s.lat, s.lng), force = true)
        _state.update { it.copy(recording = false, hasPendingRecording = recorded.size >= 2) }
    }

    private fun traveled(route: Route, preset: SpeedPreset, now: Long): Double {
        val elapsed = (now - route.startTimestamp).coerceAtLeast(0L) / 1000.0
        val (level, pct) = realismParams()
        return route.offset +
            MotionRealism.session(route.startTimestamp, level, pct)
                .distance(preset.speedMs, elapsed)
    }

    private fun ensureTicking() {
        if (!autoTick || tickJob?.isActive == true) return
        lastTickTs = clock()
        tickJob = scope.launch {
            while (isActive) {
                tick(clock())
                delay(TICK_MS)
            }
        }
    }

    private fun stopTicking() {
        tickJob?.cancel()
        tickJob = null
    }

    @Synchronized
    internal fun tick(now: Long) {
        val seconds = ((now - lastTickTs).coerceIn(0L, 1000L)) / 1000.0
        lastTickTs = now
        advance(now, seconds)
        val s = _state.value
        if (s.recording) appendRecordedPoint(LatLng(s.lat, s.lng), force = false)
    }

    private fun advance(now: Long, seconds: Double) {
        val previous = _state.value
        val next = previous.advanced(now, seconds)
        if (next == previous) return
        _state.value = next
        when {
            next.mode == Mode.MANUAL -> writeMovement(next, previous.movementSpeed(), now)
            previous.mode == Mode.MANUAL -> requestWrite(next, next.preset.speedMs, now)
        }
    }

    private fun State.movementSpeed() =
        if (returning) preset.speedMs else preset.speedMs * joyIntensity

    private fun State.advanced(now: Long, seconds: Double): State {
        val here = LatLng(lat, lng)
        val route = route
        val target = route?.pausedAt
        val step = movementSpeed() * seconds
        return when {
            mode == Mode.ROUTE && route != null -> {
                val position =
                    route.path.positionAt(traveled(route, preset, now), route.stopAtDestination)
                copy(
                    lat = position.lat,
                    lng = position.lng,
                    bearing = position.bearing,
                    route = route.copy(arrived = position.arrived),
                )
            }

            returning && target != null ->
                if (GeoMath.distance(here, target) <= maxOf(step, 1.0))
                    copy(
                        mode = Mode.ROUTE,
                        lat = target.lat,
                        lng = target.lng,
                        route = route.copy(startTimestamp = now, pausedAt = null),
                        returning = false,
                    )
                else moved(here, GeoMath.bearing(here, target), step)

            mode == Mode.MANUAL && step > 0.0 -> moved(here, joyBearing.toFloat(), step)
            else -> this
        }
    }

    private fun State.moved(from: LatLng, bearing: Float, meters: Double): State {
        val next = GeoMath.destination(from, bearing.toDouble(), meters)
        return copy(lat = next.lat, lng = next.lng, bearing = bearing)
    }

    private fun writeMovement(state: State, speed: Double, now: Long) {
        val bearingChanged = angleDiff(state.bearing, lastWrittenBearing) >= 20f
        val speedChanged = abs(speed - lastWrittenSpeed) > maxOf(0.3 * lastWrittenSpeed, 0.2)
        val interval = now - lastWriteTs
        if (
            interval >= WRITE_INTERVAL_MS ||
                ((bearingChanged || speedChanged) && interval >= MIN_WRITE_INTERVAL_MS)
        ) {
            requestWrite(state, speed, now)
        }
    }

    private fun requestWrite(state: State, speed: Double, now: Long) {
        lastWriteTs = now
        lastWrittenBearing = state.bearing
        lastWrittenSpeed = speed
        writes.trySend { sink.write(state, speed, now) }
    }

    private fun appendRecordedPoint(p: LatLng, force: Boolean) {
        val last = recorded.lastOrNull()
        if (last == null) {
            recorded += p
            return
        }
        val d = GeoMath.distance(last, p)
        val turned =
            recorded.size >= 2 &&
                angleDiff(
                    GeoMath.bearing(recorded[recorded.size - 2], last),
                    GeoMath.bearing(last, p),
                ) >= 25f
        if (!(d >= 5.0 || (d >= 2.0 && turned) || (force && d >= 0.5))) return
        recorded += p
        _state.update { it.copy(recordedDistanceM = it.recordedDistanceM + d) }
    }

    private fun angleDiff(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    companion object {
        private const val TICK_MS = 100L
        private const val WRITE_INTERVAL_MS = 1000L
        private const val MIN_WRITE_INTERVAL_MS = 250L

        val PRESETS =
            listOf(
                SpeedPreset("WALKING", 1.4),
                SpeedPreset("RUNNING", 3.0),
                SpeedPreset("CYCLING", 5.5),
                SpeedPreset("DRIVING", 15.0),
            )
    }
}
