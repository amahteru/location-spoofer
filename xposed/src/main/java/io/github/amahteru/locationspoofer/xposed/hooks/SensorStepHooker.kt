package io.github.amahteru.locationspoofer.xposed.hooks

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.RouteEngine
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.lang.reflect.Field
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

object SensorStepHooker {
    data class CapturedSensorListener(
        val listener: SensorEventListener,
        val sensor: Sensor,
        val handler: Handler?,
    ) {
        var deliveredSteps = -1L
    }

    val capturedListeners = CopyOnWriteArrayList<CapturedSensorListener>()

    private const val MOCK_SENSOR_START_STEPS = 2350f
    private const val MIN_MOVING_SPEED = 0.05
    private var finishedSteps = 0.0
    private var segmentSteps = 0.0
    private var segmentStart = 0L
    @Volatile private var realCounter: Float? = null

    private val noiseRng = Random()

    private val mockSensors = ConcurrentHashMap<Int, Sensor>()

    private val handleToTypeMap = ConcurrentHashMap<Int, Int>()

    private val simulatedSensors =
        mapOf(
            Sensor.TYPE_STEP_COUNTER to "Step Counter Sensor",
            Sensor.TYPE_STEP_DETECTOR to "Step Detector Sensor",
            Sensor.TYPE_ACCELEROMETER to "Accelerometer Sensor",
            Sensor.TYPE_GYROSCOPE to "Gyroscope Sensor",
            Sensor.TYPE_ROTATION_VECTOR to "Rotation Vector Sensor",
        )

    private fun currentConfig(): SpoofConfig? =
        (XposedHelpers.module as? LocationHooker)?.readConfig()?.takeIf {
            it.active && it.enableStepSimulation
        }

    private fun stepSimulationActive(): Boolean = currentConfig() != null

    fun hookSensorStepSimulation(classLoader: ClassLoader) {
        XposedHelpers.hookAllMethods(SensorManager::class.java, "getDefaultSensor") { chain, _ ->
            return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                ?: mockSensor(chain.args[0] as Int)
        }
        XposedHelpers.hookAllMethods(SensorManager::class.java, "getSensorList") { chain, _ ->
            val sensors = chain.proceed(chain.args.toTypedArray()) as List<*>
            return@hookAllMethods sensors.ifEmpty {
                listOfNotNull(mockSensor(chain.args[0] as Int))
            }
        }
        hookSensorListeners(classLoader)
        hookSensorEventQueue(classLoader)
    }

    private fun hookSensorListeners(classLoader: ClassLoader) {
        val managerClass =
            XposedHelpers.findClassIfExists("android.hardware.SystemSensorManager", classLoader)
                ?: return
        XposedHelpers.hookAllMethods(managerClass, "registerListenerImpl") { chain, _ ->
            val listener = chain.args[0] as? SensorEventListener
            val sensor = chain.args[1] as? Sensor
            if (listener != null && sensor != null && sensor.type in simulatedSensors) {
                if (capturedListeners.none { it.listener === listener && it.sensor === sensor }) {
                    val handler = chain.args.firstNotNullOfOrNull { it as? Handler }
                    capturedListeners.add(CapturedSensorListener(listener, sensor, handler))
                }
                if (isMock(sensor)) return@hookAllMethods true
                getSensorHandle(sensor)?.let { handleToTypeMap[it] = sensor.type }
            }
            return@hookAllMethods chain.proceed(chain.args.toTypedArray())
        }
        XposedHelpers.hookAllMethods(managerClass, "unregisterListenerImpl") { chain, _ ->
            val sensor = chain.args[1] as? Sensor
            capturedListeners.removeAll {
                it.listener === chain.args[0] && (sensor == null || it.sensor === sensor)
            }
            return@hookAllMethods if (sensor != null && isMock(sensor)) null
            else chain.proceed(chain.args.toTypedArray())
        }
    }

    private fun hookSensorEventQueue(classLoader: ClassLoader) {
        try {
            val eventQueueClass =
                XposedHelpers.findClassIfExists(
                    "android.hardware.SystemSensorManager\$SensorEventQueue",
                    classLoader,
                )
                    ?: XposedHelpers.findClassIfExists(
                        "android.hardware.SystemSensorManager\$BaseEventQueue",
                        classLoader,
                    )
                    ?: return

            XposedHelpers.hookAllMethods(eventQueueClass, "dispatchSensorEvent") { chain, _ ->
                val type = handleToTypeMap[chain.args.firstOrNull() as? Int ?: -1]
                val values = chain.args.getOrNull(1) as? FloatArray
                if (type == null || values == null) {
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
                if (type == Sensor.TYPE_STEP_COUNTER) {
                    realCounter = values[0]
                    values[0] = reportedSteps(values[0])
                } else if (stepSimulationActive()) {
                    if (type == Sensor.TYPE_STEP_DETECTOR) return@hookAllMethods null
                    motionValues(type, System.currentTimeMillis())?.let {
                        System.arraycopy(it, 0, values, 0, minOf(values.size, it.size))
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }

    internal fun saveReloadState(): Array<Any?> =
        arrayOf(
            capturedListeners
                .map { arrayOf<Any?>(it.listener, it.sensor, it.handler) }
                .toTypedArray(),
            finishedSteps,
            segmentSteps,
            segmentStart,
            mockSensors.values.toTypedArray(),
            handleToTypeMap.map { arrayOf(it.key, it.value) }.toTypedArray(),
            realCounter,
        )

    internal fun clearReloadState() {
        capturedListeners.clear()
    }

    internal fun restoreReloadState(value: Any?) {
        val state = value as? Array<*> ?: return
        (state.getOrNull(0) as? Array<*>)?.filterIsInstance<Array<*>>()?.forEach {
            val sensor = it[1] as? Sensor ?: return@forEach
            capturedListeners.add(
                CapturedSensorListener(it[0] as SensorEventListener, sensor, it[2] as? Handler)
            )
        }
        finishedSteps = state[1] as Double
        segmentSteps = state[2] as Double
        segmentStart = state[3] as Long
        (state[4] as? Array<*>)?.filterIsInstance<Sensor>()?.forEach { mockSensors[it.type] = it }
        (state[5] as? Array<*>)?.filterIsInstance<Array<*>>()?.forEach {
            handleToTypeMap[it[0] as Int] = it[1] as Int
        }
        realCounter = state[6] as? Float
    }

    @Synchronized
    internal fun simulatedSteps(now: Long = System.currentTimeMillis()): Double {
        val config = currentConfig()
        if (config != null && config.speedMs > MIN_MOVING_SPEED) {
            if (segmentStart != config.startTimestamp) {
                segmentStart = config.startTimestamp
                finishedSteps += segmentSteps
                segmentSteps = 0.0
            }
            val steps =
                RouteEngine.realismSession(config)
                    .steps(
                        calculateAutoCadence(config.speedMs).toDouble(),
                        RouteEngine.movingSeconds(config, now),
                    )
            segmentSteps = maxOf(segmentSteps, steps)
        }
        return finishedSteps + segmentSteps
    }

    private fun reportedSteps(real: Float): Float = real + simulatedSteps().toLong()

    private fun motionValues(type: Int, now: Long): FloatArray? {
        val config = currentConfig() ?: return null
        val speed = RouteEngine.calculateCurrentPosition(config, now).speed.toDouble()
        if (speed <= MIN_MOVING_SPEED) return null
        val steps = simulatedSteps(now)
        val session = RouteEngine.realismSession(config)
        return when (type) {
            Sensor.TYPE_ACCELEROMETER -> session.accelerometer(steps, speed, noiseRng)
            Sensor.TYPE_GYROSCOPE -> session.gyroscope(steps, speed, noiseRng)
            Sensor.TYPE_ROTATION_VECTOR -> session.rotationVector(steps, speed, noiseRng)
            else -> null
        }
    }

    fun calculateAutoCadence(speedMs: Double): Int {
        return when {
            speedMs <= 0.8 -> 95
            speedMs <= 1.5 -> (100 + (speedMs - 0.8) / 0.7 * 25).toInt()
            speedMs <= 2.8 -> (135 + (speedMs - 1.5) / 1.3 * 25).toInt()
            speedMs <= 4.0 -> (160 + (speedMs - 2.8) / 1.2 * 20).toInt()
            speedMs <= 5.5 -> (180 + (speedMs - 4.0) / 1.5 * 15).toInt()
            else -> 200
        }
    }

    private fun deliverSensorEvent(entry: CapturedSensorListener, values: FloatArray) {
        val event = createSensorEvent(entry.sensor, values) ?: return
        val targetHandler = entry.handler ?: Handler(Looper.getMainLooper())
        targetHandler.post {
            try {
                entry.listener.onSensorChanged(event)
            } catch (_: Throwable) {}
        }
    }

    fun hasStepWork(config: SpoofConfig): Boolean =
        config.active &&
            config.enableStepSimulation &&
            config.speedMs > MIN_MOVING_SPEED &&
            capturedListeners.isNotEmpty()

    fun dispatchStepEvents() {
        val now = System.currentTimeMillis()
        val totalSteps = simulatedSteps(now).toLong()
        for (entry in capturedListeners) {
            val sensor = entry.sensor
            val previousSteps = entry.deliveredSteps
            entry.deliveredSteps = totalSteps
            when (sensor.type) {
                Sensor.TYPE_STEP_COUNTER -> {
                    val real = if (isMock(sensor)) MOCK_SENSOR_START_STEPS else realCounter
                    if (real != null && totalSteps != previousSteps) {
                        deliverSensorEvent(entry, floatArrayOf(real + totalSteps))
                    }
                }
                Sensor.TYPE_STEP_DETECTOR ->
                    if (previousSteps in 0 until totalSteps)
                        deliverSensorEvent(entry, floatArrayOf(1.0f))
                else -> motionValues(sensor.type, now)?.let { deliverSensorEvent(entry, it) }
            }
        }
    }

    private fun getSensorHandle(sensor: Sensor): Int? {
        return try {
            val handleField = Sensor::class.java.getDeclaredField("mHandle")
            handleField.isAccessible = true
            handleField.getInt(sensor)
        } catch (_: Throwable) {
            null
        }
    }

    private fun isMock(sensor: Sensor): Boolean = mockSensors[sensor.type] === sensor

    private fun mockSensor(type: Int): Sensor? {
        val name = simulatedSensors[type]?.takeIf { stepSimulationActive() } ?: return null
        return runCatching {
                mockSensors.getOrPut(type) {
                    val constructor = Sensor::class.java.getDeclaredConstructor()
                    constructor.isAccessible = true
                    constructor.newInstance().also {
                        setSensorField(it, "mType", type)
                        setSensorField(it, "mName", name)
                        setSensorField(it, "mVendor", "Android")
                        setSensorField(it, "mVersion", 1)
                        setSensorField(it, "mResolution", 1.0f)
                        setSensorField(it, "mPower", 0.05f)
                    }
                }
            }
            .getOrNull()
    }

    private fun setSensorField(sensor: Sensor, fieldName: String, value: Any) {
        try {
            val field: Field = Sensor::class.java.getDeclaredField(fieldName)
            field.isAccessible = true
            field.set(sensor, value)
        } catch (_: Throwable) {}
    }

    private fun createSensorEvent(sensor: Sensor, values: FloatArray): SensorEvent? {
        try {
            val eventConstructor =
                SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType)
            eventConstructor.isAccessible = true
            val event = eventConstructor.newInstance(values.size) as SensorEvent
            System.arraycopy(values, 0, event.values, 0, values.size)

            val sensorField = SensorEvent::class.java.getDeclaredField("sensor")
            sensorField.isAccessible = true
            sensorField.set(event, sensor)

            val timestampField = SensorEvent::class.java.getDeclaredField("timestamp")
            timestampField.isAccessible = true
            timestampField.setLong(event, SystemClock.elapsedRealtimeNanos())

            val accuracyField = SensorEvent::class.java.getDeclaredField("accuracy")
            accuracyField.isAccessible = true
            accuracyField.setInt(event, 3)

            return event
        } catch (_: Throwable) {
            try {
                val constructors = SensorEvent::class.java.declaredConstructors
                for (ctor in constructors) {
                    ctor.isAccessible = true
                    val paramTypes = ctor.parameterTypes
                    val args = arrayOfNulls<Any>(paramTypes.size)
                    for (i in args.indices) {
                        if (paramTypes[i] == Int::class.javaPrimitiveType) args[i] = values.size
                    }
                    val event = ctor.newInstance(*args) as SensorEvent
                    System.arraycopy(values, 0, event.values, 0, values.size)
                    try {
                        val sf = SensorEvent::class.java.getDeclaredField("sensor")
                        sf.isAccessible = true
                        sf.set(event, sensor)
                        val tf = SensorEvent::class.java.getDeclaredField("timestamp")
                        tf.isAccessible = true
                        tf.setLong(event, SystemClock.elapsedRealtimeNanos())
                        val af = SensorEvent::class.java.getDeclaredField("accuracy")
                        af.isAccessible = true
                        af.setInt(event, 3)
                    } catch (_: Throwable) {}
                    return event
                }
            } catch (_: Throwable) {}

            try {
                val unsafeClass = Class.forName("sun.misc.Unsafe")
                val theUnsafeField = unsafeClass.getDeclaredField("theUnsafe")
                theUnsafeField.isAccessible = true
                val unsafe = theUnsafeField.get(null)
                val allocateMethod = unsafeClass.getMethod("allocateInstance", Class::class.java)
                val event = allocateMethod.invoke(unsafe, SensorEvent::class.java) as SensorEvent

                val valuesField = SensorEvent::class.java.getDeclaredField("values")
                valuesField.isAccessible = true
                val arr = FloatArray(values.size)
                System.arraycopy(values, 0, arr, 0, values.size)
                valuesField.set(event, arr)

                val sf = SensorEvent::class.java.getDeclaredField("sensor")
                sf.isAccessible = true
                sf.set(event, sensor)

                val tf = SensorEvent::class.java.getDeclaredField("timestamp")
                tf.isAccessible = true
                tf.setLong(event, SystemClock.elapsedRealtimeNanos())

                val af = SensorEvent::class.java.getDeclaredField("accuracy")
                af.isAccessible = true
                af.setInt(event, 3)
                return event
            } catch (_: Throwable) {}

            return null
        }
    }
}
