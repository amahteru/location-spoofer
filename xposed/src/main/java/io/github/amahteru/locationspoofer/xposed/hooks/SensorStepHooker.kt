package io.github.amahteru.locationspoofer.xposed.hooks

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.RouteEngine
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

object SensorStepHooker {
    data class CapturedSensorListener(
        val listener: Any,
        val sensor: Sensor?,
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

    private var mockStepCounterSensor: Sensor? = null
    private var mockStepDetectorSensor: Sensor? = null
    private var mockAccelerometerSensor: Sensor? = null
    private var mockGyroscopeSensor: Sensor? = null
    private var mockRotationVectorSensor: Sensor? = null

    private val handleToTypeMap = ConcurrentHashMap<Int, Int>()

    private val simulatedTypes =
        setOf(
            Sensor.TYPE_STEP_COUNTER,
            Sensor.TYPE_STEP_DETECTOR,
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_GYROSCOPE,
            Sensor.TYPE_ROTATION_VECTOR,
        )

    private fun currentConfig(): SpoofConfig? =
        (XposedHelpers.module as? LocationHooker)?.readConfig()?.takeIf {
            it.active && it.enableStepSimulation
        }

    private fun stepSimulationActive(): Boolean = currentConfig() != null

    fun hookSensorStepSimulation(classLoader: ClassLoader) {
        val targetClasses =
            listOf(
                "android.hardware.SensorManager",
                "android.hardware.SystemSensorManager",
            )

        for (className in targetClasses) {
            val managerClass = XposedHelpers.findClassIfExists(className, classLoader) ?: continue

            try {
                XposedHelpers.hookAllMethods(managerClass, "getDefaultSensor") { chain, _ ->
                    val result = chain.proceed(chain.args.toTypedArray())
                    val type = (chain.args.firstOrNull() as? Int) ?: return@hookAllMethods result
                    if (result == null && type in simulatedTypes && stepSimulationActive()) {
                        return@hookAllMethods getOrCreateMockSensor(type, classLoader)
                    }
                    return@hookAllMethods result
                }
            } catch (_: Throwable) {}

            try {
                XposedHelpers.hookAllMethods(managerClass, "getSensorList") { chain, _ ->
                    val result = chain.proceed(chain.args.toTypedArray())
                    val type = (chain.args.firstOrNull() as? Int) ?: return@hookAllMethods result
                    if (
                        result is List<*> &&
                            result.isEmpty() &&
                            type in simulatedTypes &&
                            stepSimulationActive()
                    ) {
                        val mock = getOrCreateMockSensor(type, classLoader)
                        if (mock != null) return@hookAllMethods listOf(mock)
                    }
                    return@hookAllMethods result
                }
            } catch (_: Throwable) {}

            val regMethods = listOf("registerListener", "registerListenerImpl")
            for (methodName in regMethods) {
                try {
                    XposedHelpers.hookAllMethods(managerClass, methodName) { chain, _ ->
                        val args = chain.args
                        var listener: Any? = null
                        var sensor: Sensor? = null
                        var handler: Handler? = null

                        for (arg in args) {
                            if (arg != null) {
                                if (
                                    arg is SensorEventListener ||
                                        LocationHooker.hasTypeByName(
                                            arg.javaClass,
                                            "android.hardware.SensorEventListener",
                                        )
                                ) {
                                    listener = arg
                                } else if (arg is Sensor) {
                                    sensor = arg
                                } else if (arg is Handler) {
                                    handler = arg
                                }
                            }
                        }

                        if (listener != null) {
                            val targetSensor =
                                sensor
                                    ?: getOrCreateMockSensor(Sensor.TYPE_STEP_COUNTER, classLoader)
                            if (targetSensor != null && targetSensor.type in simulatedTypes) {
                                val entry = CapturedSensorListener(listener, targetSensor, handler)
                                if (
                                    !capturedListeners.any {
                                        it.listener === listener &&
                                            it.sensor?.type == targetSensor.type
                                    }
                                ) {
                                    capturedListeners.add(entry)
                                }

                                val handle = getSensorHandle(targetSensor)
                                if (handle != null) {
                                    handleToTypeMap[handle] = targetSensor.type
                                }
                            }
                        }

                        return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                    }
                } catch (_: Throwable) {}
            }

            val unregMethods = listOf("unregisterListener", "unregisterListenerImpl")
            for (methodName in unregMethods) {
                try {
                    XposedHelpers.hookAllMethods(managerClass, methodName) { chain, _ ->
                        val args = chain.args
                        val listener = args.firstOrNull {
                            it != null &&
                                (it is SensorEventListener ||
                                    LocationHooker.hasTypeByName(
                                        it.javaClass,
                                        "android.hardware.SensorEventListener",
                                    ))
                        }
                        if (listener != null) {
                            capturedListeners.removeAll { it.listener === listener }
                        }
                        return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                    }
                } catch (_: Throwable) {}
            }
        }

        hookSensorEventQueue(classLoader)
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
            mockStepCounterSensor,
            mockStepDetectorSensor,
            mockAccelerometerSensor,
            handleToTypeMap.map { arrayOf(it.key, it.value) }.toTypedArray(),
            mockGyroscopeSensor,
            mockRotationVectorSensor,
            realCounter,
        )

    internal fun clearReloadState() {
        capturedListeners.clear()
    }

    internal fun restoreReloadState(value: Any?) {
        val state = value as? Array<*> ?: return
        (state.getOrNull(0) as? Array<*>)?.filterIsInstance<Array<*>>()?.forEach {
            capturedListeners.add(
                CapturedSensorListener(it[0]!!, it[1] as? Sensor, it[2] as? Handler)
            )
        }
        finishedSteps = state[1] as Double
        segmentSteps = state[2] as Double
        segmentStart = state[3] as Long
        mockStepCounterSensor = state[4] as? Sensor
        mockStepDetectorSensor = state[5] as? Sensor
        mockAccelerometerSensor = state[6] as? Sensor
        (state[7] as? Array<*>)?.filterIsInstance<Array<*>>()?.forEach {
            handleToTypeMap[it[0] as Int] = it[1] as Int
        }
        mockGyroscopeSensor = state.getOrNull(8) as? Sensor
        mockRotationVectorSensor = state.getOrNull(9) as? Sensor
        realCounter = state.getOrNull(10) as? Float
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
        val sensor = entry.sensor ?: return
        val event = createSensorEvent(sensor, values) ?: return
        val targetHandler = entry.handler ?: Handler(Looper.getMainLooper())
        targetHandler.post {
            try {
                if (entry.listener is SensorEventListener) {
                    entry.listener.onSensorChanged(event)
                } else {
                    XposedHelpers.callMethod(entry.listener, "onSensorChanged", event)
                }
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
            val sensor = entry.sensor ?: continue
            val previousSteps = entry.deliveredSteps
            entry.deliveredSteps = totalSteps
            when (sensor.type) {
                Sensor.TYPE_STEP_COUNTER -> {
                    val real =
                        if (sensor === mockStepCounterSensor) MOCK_SENSOR_START_STEPS
                        else realCounter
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

    private fun getOrCreateMockSensor(type: Int, classLoader: ClassLoader): Sensor? {
        if (type == Sensor.TYPE_STEP_COUNTER && mockStepCounterSensor != null)
            return mockStepCounterSensor
        if (type == Sensor.TYPE_STEP_DETECTOR && mockStepDetectorSensor != null)
            return mockStepDetectorSensor
        if (type == Sensor.TYPE_ACCELEROMETER && mockAccelerometerSensor != null)
            return mockAccelerometerSensor
        if (type == Sensor.TYPE_GYROSCOPE && mockGyroscopeSensor != null) return mockGyroscopeSensor
        if (type == Sensor.TYPE_ROTATION_VECTOR && mockRotationVectorSensor != null)
            return mockRotationVectorSensor

        try {
            val sensorClass = Class.forName("android.hardware.Sensor", false, classLoader)
            val constructor: Constructor<*> = sensorClass.getDeclaredConstructor()
            constructor.isAccessible = true
            val sensor = constructor.newInstance() as Sensor

            setSensorField(sensor, "mType", type)
            setSensorField(
                sensor,
                "mName",
                when (type) {
                    Sensor.TYPE_STEP_COUNTER -> "Step Counter Sensor"
                    Sensor.TYPE_STEP_DETECTOR -> "Step Detector Sensor"
                    Sensor.TYPE_GYROSCOPE -> "Gyroscope Sensor"
                    Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector Sensor"
                    else -> "Accelerometer Sensor"
                },
            )
            setSensorField(sensor, "mVendor", "Android")
            setSensorField(sensor, "mVersion", 1)
            setSensorField(sensor, "mResolution", 1.0f)
            setSensorField(sensor, "mPower", 0.05f)

            when (type) {
                Sensor.TYPE_STEP_COUNTER -> mockStepCounterSensor = sensor
                Sensor.TYPE_STEP_DETECTOR -> mockStepDetectorSensor = sensor
                Sensor.TYPE_ACCELEROMETER -> mockAccelerometerSensor = sensor
                Sensor.TYPE_GYROSCOPE -> mockGyroscopeSensor = sensor
                Sensor.TYPE_ROTATION_VECTOR -> mockRotationVectorSensor = sensor
            }
            return sensor
        } catch (_: Throwable) {
            return null
        }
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
