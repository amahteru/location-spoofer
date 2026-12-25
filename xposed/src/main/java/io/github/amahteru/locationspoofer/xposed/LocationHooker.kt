package io.github.amahteru.locationspoofer.xposed

import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.FrameworkConfigChannel
import io.github.amahteru.locationspoofer.xposed.hooks.*
import io.github.amahteru.locationspoofer.xposed.hooks.network.*
import io.github.amahteru.locationspoofer.xposed.utils.*
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class LocationHooker : XposedModule() {
    init {
        XposedHelpers.module = this
    }

    internal val bleScans = ConcurrentHashMap<Any, BleScan>()
    internal val hookedCallbackClasses = ConcurrentHashMap<Class<*>, Boolean>()
    internal val hookedCallbacks: MutableSet<Method> = ConcurrentHashMap.newKeySet()

    @Volatile internal var environmentHooksInstalled = false

    internal val locationRequests =
        LocationRequests(::hookLocationListenerClass) { manager, listener ->
            (manager as LocationManager).removeUpdates(listener as LocationListener)
        }
    internal val amapRequests =
        LocationRequests(::hookAMapListenerClass) { client, _ ->
            XposedHelpers.callMethod(client, "stopLocation")
        }
    internal val baiduRequests =
        LocationRequests(::hookBaiduListenerClass) { client, _ ->
            if (isBaiduOnceClient(client)) XposedHelpers.callMethod(client, "stop")
        }
    internal val tencentRequests = LocationRequests(::hookTencentListenerClass)
    internal val fusedRequests =
        LocationRequests(::hookFusedCallbackClass) { client, callback ->
            XposedHelpers.callMethod(client, "removeLocationUpdates", callback)
        }
    private val allRequests =
        listOf(locationRequests, amapRequests, baiduRequests, tencentRequests, fusedRequests)

    @Volatile internal var currentPackageName: String = ""

    @Volatile internal var currentClassLoader: ClassLoader? = null

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        startFrameworkConfigReceiver()
    }

    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {}

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        val pkg = param.packageName
        val classLoader = param.classLoader
        handleLoadPackage(pkg, classLoader)
    }

    override fun onHotReloading(param: XposedModuleInterface.HotReloadingParam): Boolean {
        val loader = currentClassLoader ?: return false
        if (currentPackageName.isBlank()) return false
        param.setSavedInstanceState(
            hashMapOf<String, Any>(
                "host" to HotReloadHost(currentPackageName, loader).save(),
                "callbacks" to
                    allRequests.map { it.save() }.toTypedArray() +
                        bleScans.values.map { it.save() }.toTypedArray<Any?>(),
                "sensor" to SensorStepHooker.saveReloadState(),
            )
        )
        val worker =
            synchronized(pollingLock) {
                val previous = configWorker
                configWorker = null
                isConfigWorkerStarted = false
                previous?.interrupt()
                previous
            }
        worker?.join(2_000)
        if (worker?.isAlive == true) {
            startConfigWorker()
            return false
        }
        configReceiver?.close()
        configReceiver = null
        lastConfig = null
        bleScans.clear()
        SensorStepHooker.clearReloadState()
        allRequests.forEach { it.clear() }
        return true
    }

    override fun onHotReloaded(param: XposedModuleInterface.HotReloadedParam) {
        val state = param.savedInstanceState as? Map<*, *>
        reinstallAfterHotReload(
            state = state?.get("host"),
            removeOldHooks = { super.onHotReloaded(param) },
            install = { host ->
                currentPackageName = host.packageName
                currentClassLoader = host.classLoader
                startFrameworkConfigReceiver()
                handleLoadPackage(host.packageName, host.classLoader)
                val callbacks = state?.get("callbacks") as? Array<*>
                allRequests.forEachIndexed { index, requests ->
                    requests.restore(callbacks?.getOrNull(index))
                }
                SensorStepHooker.restoreReloadState(state?.get("sensor"))
                (callbacks?.getOrNull(5) as? Array<*>)?.filterIsInstance<Array<*>>()?.forEach {
                    val scan = BleScan.restore(it)
                    bleScans[scan.callback] = scan
                }
                XposedBridge.log("[HotReload] Reinstalled hooks in ${param.processName}")
            },
        )
    }

    companion object {
        internal const val VERBOSE_CELL_BUILD_LOGS = false
        private const val LOCATION_PUSH_INTERVAL_MS = 1_000L
        private const val STEP_DISPATCH_INTERVAL_MS = 40L
        internal const val BLE_DISPATCH_INTERVAL_MS = 200L

        internal fun primitiveDefault(type: Class<*>): Any? =
            when (type) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                java.lang.Float.TYPE -> 0f
                java.lang.Double.TYPE -> 0.0
                java.lang.Short.TYPE -> 0.toShort()
                java.lang.Byte.TYPE -> 0.toByte()
                java.lang.Character.TYPE -> '\u0000'
                else -> null
            }

        fun hasTypeByName(clazz: Class<*>?, typeName: String): Boolean {
            if (clazz == null) return false
            if (clazz.name == typeName) return true
            for (iface in clazz.interfaces) {
                if (hasTypeByName(iface, typeName)) return true
            }
            return hasTypeByName(clazz.superclass, typeName)
        }
    }

    fun handleLoadPackage(pkg: String, classLoader: ClassLoader) {
        val processName =
            try {
                File("/proc/self/cmdline").readText().trim('\u0000', ' ', '\n')
            } catch (e: Exception) {
                pkg
            }
        val actualHostPkg = processName.substringBefore(":")
        if (
            actualHostPkg.isNotBlank() &&
                !actualHostPkg.startsWith("android") &&
                actualHostPkg != "system_server" &&
                actualHostPkg != "system"
        ) {
            currentPackageName = actualHostPkg
        } else if (currentPackageName.isEmpty()) {
            currentPackageName = pkg
        }
        if (currentClassLoader == null || (pkg == currentPackageName)) {
            currentClassLoader = classLoader
        }

        startConfigWorker()
        if (isSystemProcess(pkg, processName)) return

        if (environmentHooksInstalled) {
            readConfig()
            return
        }
        environmentHooksInstalled = true

        XposedBridge.log("[LocationSpoofer] Hooking package: $pkg process=$processName")
        XposedBridge.logOpenCellId("handleLoadPackage pkg=$pkg classLoader=$classLoader")

        hookAntiDetection(classLoader)

        hookLocationAPIs(classLoader, pkg)
        hookGnssStatus(classLoader)

        try {
            XposedHelpers.hookMethod(
                "android.app.Application",
                classLoader,
                "attachBaseContext",
                Context::class.java,
            ) { chain, method ->
                val result = chain.proceed(chain.args.toTypedArray())
                val app = chain.thisObject as? Application
                val appCl = app?.classLoader
                XposedBridge.log(
                    "[LocationSpoofer] attachBaseContext fired, appClassLoader=$appCl sameAsInitial=${appCl === classLoader}"
                )
                if (appCl != null) {
                    hookAllMapSdks(appCl)
                }
                return@hookMethod result
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookMethod(
                "android.app.Application",
                classLoader,
                "onCreate",
            ) { chain, method ->
                val result = chain.proceed(chain.args.toTypedArray())
                val app = chain.thisObject as? Application
                val appCl = app?.classLoader
                XposedBridge.log(
                    "[LocationSpoofer] Application.onCreate fired, appClassLoader=$appCl sameAsInitial=${appCl === classLoader}"
                )
                if (appCl != null) {
                    hookAllMapSdks(appCl)
                }
                return@hookMethod result
            }
        } catch (_: Throwable) {}

        hookWifiEnvironment(classLoader)
        hookCellEnvironment(classLoader)
        hookConnectivityLayer(classLoader)
        hookBluetoothLE(classLoader)
        SensorStepHooker.hookSensorStepSimulation(classLoader)

        readConfig()
    }

    internal fun hookAllMapSdks(cl: ClassLoader) {
        runCatching { hookAMapSDK(cl) }
        runCatching { hookTencentSDK(cl) }
        runCatching { hookBaiduSDK(cl) }
        try {
            hookGoogleFusedLocation(cl)
        } catch (_: Throwable) {}
    }

    internal inline fun hookCallback(
        callbackClass: Class<*>,
        methodName: String,
        crossinline interceptor: (XposedInterface.Chain, Executable) -> Any?,
    ) {
        for (method in callbackClass.methods) {
            if (
                method.name == methodName &&
                    !Modifier.isAbstract(method.modifiers) &&
                    hookedCallbacks.add(method)
            ) {
                XposedHelpers.hookExecutable(method, interceptor)
            }
        }
    }

    private fun isSystemProcess(pkg: String, processName: String): Boolean =
        pkg == "android" ||
            pkg == "system" ||
            processName == "system_server" ||
            processName == "system" ||
            pkg == "com.android.systemui" ||
            processName == "com.android.systemui" ||
            pkg == "com.android.phone" ||
            processName == "com.android.phone" ||
            pkg == "com.android.bluetooth" ||
            processName.startsWith("com.android.bluetooth")

    internal val rng = Random()
    internal var hookDriftLat = 0.0
    internal var hookDriftLng = 0.0
    internal var hookAccuracyDrift = 0.0
    internal var hookLastCallTime = 0L

    @Volatile internal var lastConfig: SpoofConfig? = null

    @Volatile internal var lastOpenCellConfigLogKey: String? = null

    @Volatile private var configReceiver: FrameworkConfigReceiver? = null
    @Volatile private var configWorker: Thread? = null
    @Volatile private var isConfigWorkerStarted = false
    private val pollingLock = Any()
    private val configLock = ReentrantLock()
    private val configChanged = configLock.newCondition()
    private var configVersion = 0L
    internal val mainHandler by lazy { runCatching { Handler(Looper.getMainLooper()) }.getOrNull() }

    private fun startFrameworkConfigReceiver() {
        if (configReceiver != null) return
        configReceiver =
            FrameworkConfigReceiver(
                    getPreferences = { getRemotePreferences(FrameworkConfigChannel.GROUP) },
                    readFile = { name ->
                        ParcelFileDescriptor.AutoCloseInputStream(openRemoteFile(name))
                            .bufferedReader(Charsets.UTF_8)
                            .use { it.readText() }
                    },
                    onConfig = { snapshot ->
                        val config = snapshot.config
                        lastConfig = config
                        wakeConfigWorker()
                        logOpenCellConfigLoaded(snapshot.source, config)
                    },
                    onError = { error ->
                        XposedBridge.log(
                            "[Config] Framework receive failed: ${error.javaClass.simpleName}: ${error.message}"
                        )
                    },
                    readHead = {
                        runCatching {
                            ParcelFileDescriptor.AutoCloseInputStream(
                                    openRemoteFile(FrameworkConfigChannel.HEAD_FILE)
                                )
                                .bufferedReader(Charsets.UTF_8)
                                .use { it.readText() }
                        }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                    },
                )
                .also { it.start() }
    }

    internal fun logOpenCellConfigLoaded(source: String, config: SpoofConfig) {
        val cellCount = config.environment.cells.size
        val btCount = config.environment.bluetooth.size
        val active = config.active
        val mockBt = config.mockBluetooth
        val lat = config.lat
        val lng = config.lng
        val logKey = "$active|$mockBt|$lat|$lng|$cellCount|$btCount"
        if (logKey != lastOpenCellConfigLogKey) {
            lastOpenCellConfigLogKey = logKey
            val msg =
                "[LocationSpoofer] 配置已加载[$source]: active=$active, pkg=$currentPackageName, lat=$lat, lng=$lng, 蓝牙数=$btCount, 基站数=$cellCount"
            XposedBridge.log(msg)
        }
    }

    internal fun readConfig(): SpoofConfig? = lastConfig

    internal fun cellConfig(): SpoofConfig? = lastConfig?.takeIf { it.active && it.mockCell }

    internal fun bluetoothConfig(): SpoofConfig? =
        lastConfig?.takeIf { it.active && it.mockBluetooth }

    internal fun wifiConfig(): SpoofConfig? = lastConfig?.takeIf { it.active && it.mockWifi }

    private fun startConfigWorker() {
        if (!isConfigWorkerStarted) {
            synchronized(pollingLock) {
                if (!isConfigWorkerStarted) {
                    isConfigWorkerStarted = true

                    val worker = Thread {
                        val workerThread = Thread.currentThread()
                        var nextLocationPushAt = 0L
                        while (configWorker === workerThread && !workerThread.isInterrupted) {
                            try {
                                val seenVersion = configLock.withLock { configVersion }
                                val config = readConfig()
                                if (config == null || !config.active) {
                                    nextLocationPushAt = 0L
                                    awaitConfigChange(seenVersion, 0L)
                                    continue
                                }

                                val cl = currentClassLoader
                                val stepping = cl != null && SensorStepHooker.hasStepWork(config)
                                if (stepping) SensorStepHooker.dispatchStepEvents()
                                val scanning =
                                    cl != null && config.mockBluetooth && bleScans.isNotEmpty()
                                if (scanning) deliverBleScans(config, cl)

                                val now = SystemClock.elapsedRealtime()
                                if (now >= nextLocationPushAt) {
                                    pushSpoofedLocation(config, workerThread)
                                    nextLocationPushAt = now + LOCATION_PUSH_INTERVAL_MS
                                }

                                val untilPush = nextLocationPushAt - SystemClock.elapsedRealtime()
                                val delay =
                                    when {
                                        stepping -> minOf(STEP_DISPATCH_INTERVAL_MS, untilPush)
                                        scanning -> minOf(BLE_DISPATCH_INTERVAL_MS, untilPush)
                                        else -> untilPush
                                    }
                                awaitConfigChange(seenVersion, delay.coerceAtLeast(1L))
                            } catch (_: InterruptedException) {
                                break
                            } catch (t: Throwable) {
                                XposedBridge.log(
                                    "ConfigWorker error: " +
                                        t.javaClass.simpleName +
                                        ": " +
                                        t.message
                                )
                            }
                        }
                    }
                        .apply {
                            isDaemon = true
                            name = "LocationSpoofer_MotionWorker"
                        }
                    configWorker = worker
                    worker.start()
                }
            }
        }
    }

    internal fun wakeConfigWorker() {
        configLock.withLock {
            configVersion++
            configChanged.signalAll()
        }
    }

    private fun awaitConfigChange(seenVersion: Long, timeoutMs: Long) {
        configLock.withLock {
            if (configVersion != seenVersion) return
            if (timeoutMs == 0L) configChanged.await()
            else configChanged.await(timeoutMs, TimeUnit.MILLISECONDS)
        }
    }

    private fun pushSpoofedLocation(newConfig: SpoofConfig, workerThread: Thread) {
        val timeNow = System.currentTimeMillis()
        val elapsedNanos = SystemClock.elapsedRealtimeNanos()
        val motion = RouteEngine.calculateCurrentPosition(newConfig, timeNow)

        val basePkg = currentPackageName.substringBefore(":")
        if (basePkg == "io.github.amahteru.locationspoofer") return

        val isStationary = motion.speed <= 0.05
        val (targetLat, targetLng) = getAppTargetCoordinate(motion.lat, motion.lng, "WGS-84")
        fun jittered(lat: Double, lng: Double) =
            if (isStationary) lat to lng else getJitteredLocation(lat, lng)
        val (pushLat, pushLng) = jittered(targetLat, targetLng)
        val pushSpeed = motion.speed
        val pushBearing = motion.bearing
        val pushAccuracy = if (isStationary) 2.5f else getJitteredAccuracy()
        val pushAltitude = RouteEngine.realisticAltitude(newConfig)

        val dispatchBlock = Runnable {
            if (configWorker !== workerThread) return@Runnable
            fun buildFix() =
                Location(LocationManager.GPS_PROVIDER).also {
                    applySpoofedFix(
                        it,
                        pushLat,
                        pushLng,
                        pushSpeed,
                        pushBearing,
                        pushAccuracy,
                        newConfig,
                        timeNow,
                        elapsedNanos,
                    )
                }

            fun lazyFix(system: String) = lazy {
                val (lat, lng) = getAppTargetCoordinate(motion.lat, motion.lng, system)
                jittered(lat, lng)
            }

            locationRequests.push { _, listener ->
                (listener as LocationListener).onLocationChanged(buildFix())
            }

            fusedRequests.push { _, callback ->
                val resultClass =
                    XposedHelpers.findClass(
                        "com.google.android.gms.location.LocationResult",
                        callback.javaClass.classLoader,
                    )
                val result =
                    XposedHelpers.callStaticMethod(resultClass, "create", listOf(buildFix()))
                XposedHelpers.callMethod(callback, "onLocationResult", result)
            }

            val amapFix by lazyFix("GCJ-02")
            amapRequests.push { _, listener ->
                val (aMapPushLat, aMapPushLng) = amapFix
                val listenerCl = listener.javaClass.classLoader
                val amapLocationClass =
                    Class.forName("com.amap.api.location.AMapLocation", false, listenerCl)
                val mockAMapLoc =
                    amapLocationClass.getConstructor(String::class.java).newInstance("gps")
                XposedHelpers.callMethod(mockAMapLoc, "setLatitude", aMapPushLat)
                XposedHelpers.callMethod(mockAMapLoc, "setLongitude", aMapPushLng)
                XposedHelpers.callMethod(mockAMapLoc, "setAccuracy", pushAccuracy)
                XposedHelpers.callMethod(mockAMapLoc, "setSpeed", pushSpeed)
                XposedHelpers.callMethod(mockAMapLoc, "setBearing", pushBearing)
                XposedHelpers.callMethod(mockAMapLoc, "setAltitude", pushAltitude)
                XposedHelpers.callMethod(mockAMapLoc, "setTime", timeNow)
                try {
                    XposedHelpers.callMethod(mockAMapLoc, "setSatellites", newConfig.satelliteCount)
                    XposedHelpers.callMethod(mockAMapLoc, "setGpsAccuracyStatus", 1)
                    XposedHelpers.callMethod(mockAMapLoc, "setLocationType", 1)
                } catch (_: Throwable) {}
                try {
                    val extras = Bundle().also { putSatelliteExtras(it, newConfig.satelliteCount) }
                    XposedHelpers.callMethod(mockAMapLoc, "setExtras", extras)
                } catch (_: Throwable) {}
                try {
                    XposedHelpers.callMethod(mockAMapLoc, "setElapsedRealtimeNanos", elapsedNanos)
                } catch (_: Throwable) {}
                try {
                    XposedHelpers.callMethod(mockAMapLoc, "setIsFromMockProvider", false)
                } catch (_: Throwable) {}
                XposedHelpers.callMethod(listener, "onLocationChanged", mockAMapLoc)
            }

            val baiduFix by lazyFix("BD-09")
            baiduRequests.push { _, listener ->
                val (baiduPushLat, baiduPushLng) = baiduFix
                val listenerCl = listener.javaClass.classLoader
                val bdLocationClass =
                    Class.forName("com.baidu.location.BDLocation", false, listenerCl)
                val mockBDLoc = bdLocationClass.getConstructor().newInstance()
                XposedHelpers.callMethod(mockBDLoc, "setLatitude", baiduPushLat)
                XposedHelpers.callMethod(mockBDLoc, "setLongitude", baiduPushLng)
                runCatching { XposedHelpers.setDoubleField(mockBDLoc, "mLatitude", baiduPushLat) }
                runCatching { XposedHelpers.setDoubleField(mockBDLoc, "mLongitude", baiduPushLng) }
                runCatching { XposedHelpers.callMethod(mockBDLoc, "setCoorType", "bd09ll") }
                runCatching { XposedHelpers.setObjectField(mockBDLoc, "mCoorType", "bd09ll") }
                XposedHelpers.callMethod(mockBDLoc, "setRadius", pushAccuracy)
                XposedHelpers.callMethod(mockBDLoc, "setSpeed", pushSpeed * 3.6f)
                XposedHelpers.callMethod(mockBDLoc, "setDirection", pushBearing)
                XposedHelpers.callMethod(mockBDLoc, "setLocType", 61)
                XposedHelpers.callMethod(mockBDLoc, "setSatelliteNumber", newConfig.satelliteCount)
                XposedHelpers.callMethod(mockBDLoc, "setGpsCheckStatus", 1)
                runCatching { XposedHelpers.callMethod(mockBDLoc, "setMockGps", 0) }
                try {
                    XposedHelpers.callMethod(
                        mockBDLoc,
                        "setTime",
                        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()),
                    )
                } catch (_: Throwable) {}
                XposedHelpers.callMethod(listener, "onReceiveLocation", mockBDLoc)
            }

            tencentRequests.push { manager, listener ->
                val loader = listener.javaClass.classLoader
                val system = tencentCoordinateSystem(manager)
                val (tencentPushLat, tencentPushLng) = lazyFix(system).value
                val tencentLocInterface =
                    Class.forName("com.tencent.map.geolocation.TencentLocation", false, loader)
                val proxyLoc =
                    Proxy.newProxyInstance(
                        loader,
                        arrayOf(tencentLocInterface),
                    ) { proxy, method, args ->
                        when (method.name) {
                            "getLatitude" -> tencentPushLat
                            "getLongitude" -> tencentPushLng
                            "getAltitude" -> pushAltitude
                            "getProvider" -> "gps"
                            "getAccuracy" -> pushAccuracy
                            "getSpeed" -> pushSpeed
                            "getBearing" -> pushBearing
                            "getTime" -> timeNow
                            "getCoordinateType" ->
                                if (system == "WGS-84") TENCENT_COORDINATE_WGS84
                                else TENCENT_COORDINATE_GCJ02
                            "hashCode" -> System.identityHashCode(proxy)
                            "equals" -> proxy === args?.getOrNull(0)
                            "toString" -> "TencentLocation($tencentPushLat,$tencentPushLng)"
                            else -> primitiveDefault(method.returnType)
                        }
                    }
                XposedHelpers.callMethod(listener, "onLocationChanged", proxyLoc, 0, "ok")
            }
        }

        val handler = mainHandler
        if (handler != null) handler.post(dispatchBlock) else dispatchBlock.run()
    }
}
