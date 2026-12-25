package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.ParcelUuid
import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.BluetoothBeacon
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.util.*
import kotlin.random.Random

internal class BleScan(val callback: Any, val filters: List<ScanFilter>, val reportDelayMs: Long) {
    private var nextDeliveryAt = 0L

    fun save(): Array<Any> = arrayOf(callback, filters.toTypedArray(), reportDelayMs)

    fun takeIfDue(now: Long): BleScan? {
        if (now < nextDeliveryAt) return null
        nextDeliveryAt = now + maxOf(LocationHooker.BLE_DISPATCH_INTERVAL_MS, reportDelayMs)
        return this
    }

    fun deliver(results: List<ScanResult>) {
        val matched =
            results.filter { result -> filters.isEmpty() || filters.any { it.matches(result) } }
        when {
            matched.isEmpty() -> return
            callback is BluetoothAdapter.LeScanCallback ->
                matched.forEach { callback.onLeScan(it.device, it.rssi, it.scanRecord?.bytes) }
            reportDelayMs > 0 -> (callback as ScanCallback).onBatchScanResults(matched)
            else ->
                matched.forEach {
                    (callback as ScanCallback).onScanResult(
                        ScanSettings.CALLBACK_TYPE_ALL_MATCHES,
                        it,
                    )
                }
        }
    }

    companion object {
        fun restore(saved: Array<*>) =
            BleScan(
                saved[0]!!,
                (saved[1] as Array<*>).filterIsInstance<ScanFilter>(),
                saved[2] as Long,
            )
    }
}

internal fun LocationHooker.hookBluetoothLE(classLoader: ClassLoader) {
    val leScannerClass =
        XposedHelpers.findClassIfExists("android.bluetooth.le.BluetoothLeScanner", classLoader)
    val bluetoothAdapterClass =
        XposedHelpers.findClassIfExists("android.bluetooth.BluetoothAdapter", classLoader)
    if (leScannerClass != null) hookBleScans(leScannerClass)
    if (bluetoothAdapterClass != null) hookLegacyBleScans(bluetoothAdapterClass)

    if (bluetoothAdapterClass != null) {
        try {
            XposedHelpers.hookAllMethods(bluetoothAdapterClass, "getRemoteDevice") { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray())
                if (result != null) return@hookAllMethods result
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val mac = chain.args.firstOrNull { it is String } as? String
                    if (mac != null) {
                        val dev = createBluetoothDevice(classLoader, mac)
                        if (dev != null) return@hookAllMethods dev
                    }
                }
                return@hookAllMethods null
            }
        } catch (_: Throwable) {}

        val booleanTrueMethods =
            arrayOf(
                "isEnabled",
                "isLeEnabled",
                "getLeAccess",
                "isOffloadedFilteringSupported",
                "isOffloadedScanBatchingSupported",
                "isMultipleAdvertisementSupported",
                "isLe2MPhySupported",
                "isLeCodedPhySupported",
                "isLeExtendedAdvertisingSupported",
                "isLePeriodicAdvertisingSupported",
            )
        for (mName in booleanTrueMethods) {
            try {
                XposedHelpers.hookAllMethods(bluetoothAdapterClass, mName) { chain, _ ->
                    val config = readConfig()
                    if (config != null && config.active && config.mockBluetooth) {
                        return@hookAllMethods true
                    }
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
            } catch (_: Throwable) {}
        }

        val stateMethods = arrayOf("getState", "getLeState")
        for (mName in stateMethods) {
            try {
                XposedHelpers.hookAllMethods(bluetoothAdapterClass, mName) { chain, _ ->
                    val config = readConfig()
                    if (config != null && config.active && config.mockBluetooth) {
                        return@hookAllMethods 12
                    }
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
            } catch (_: Throwable) {}
        }

        try {
            XposedHelpers.hookAllMethods(bluetoothAdapterClass, "getBluetoothLeScanner") { chain, _
                ->
                val result = chain.proceed(chain.args.toTypedArray())
                val config = readConfig()
                if (result == null && config != null && config.active && config.mockBluetooth) {
                    val adapter = chain.thisObject
                    try {
                        var scanner = XposedHelpers.getObjectField(adapter, "mBluetoothLeScanner")
                        if (scanner == null && leScannerClass != null) {
                            for (c in leScannerClass.declaredConstructors) {
                                try {
                                    c.isAccessible = true
                                    val dummyArgs = arrayOfNulls<Any>(c.parameterCount)
                                    scanner = c.newInstance(*dummyArgs)
                                    if (scanner != null) break
                                } catch (_: Throwable) {}
                            }
                            if (scanner != null) {
                                try {
                                    XposedHelpers.setObjectField(
                                        adapter,
                                        "mBluetoothLeScanner",
                                        scanner,
                                    )
                                } catch (_: Throwable) {}
                            }
                        }
                        if (scanner != null) return@hookAllMethods scanner
                    } catch (_: Throwable) {}
                }
                return@hookAllMethods result
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothAdapterClass, "getBondedDevices") { chain, _ ->
                val config =
                    readConfig() ?: return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                if (!config.active || !config.mockBluetooth) {
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
                val bluetoothArray = config.environment.bluetooth
                if (bluetoothArray.isEmpty()) {
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
                val bondedSet = HashSet<Any>()
                try {
                    for (i in 0 until bluetoothArray.size) {
                        val obj = bluetoothArray.getOrNull(i) ?: continue
                        if (obj.isConnected) {
                            val address = obj.address
                            if (address.isEmpty()) continue
                            val dev = createBluetoothDevice(classLoader, address)
                            if (dev != null) bondedSet.add(dev)
                        }
                    }
                } catch (_: Throwable) {}
                return@hookAllMethods bondedSet
            }
        } catch (_: Throwable) {}

        XposedHelpers.hookAllMethods(bluetoothAdapterClass, "startDiscovery") { chain, _ ->
            return@hookAllMethods if (bluetoothConfig() != null) false
            else chain.proceed(chain.args.toTypedArray())
        }
    }

    val bluetoothDeviceClass =
        XposedHelpers.findClassIfExists("android.bluetooth.BluetoothDevice", classLoader)
    if (bluetoothDeviceClass != null) {
        try {
            XposedHelpers.hookAllMethods(bluetoothDeviceClass, "getAddress") { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray()) as? String
                if (!result.isNullOrEmpty() && result != "00:00:00:00:00:00")
                    return@hookAllMethods result
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val addr = bluetoothArray[0].address
                        if (addr.isNotEmpty()) return@hookAllMethods normalizeMacAddress(addr)
                    }
                }
                return@hookAllMethods result
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothDeviceClass, "getName") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val thisDevice = chain.thisObject
                    val address =
                        (XposedHelpers.callMethod(thisDevice, "getAddress") as? String)?.uppercase()
                    val bluetoothArray = config.environment.bluetooth
                    if (address != null) {
                        for (i in 0 until bluetoothArray.size) {
                            val obj = bluetoothArray[i]
                            if (obj.address.uppercase() == address) {
                                val mockName = obj.name
                                if (mockName.isNotEmpty()) return@hookAllMethods mockName
                            }
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothDeviceClass, "getAlias") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val thisDevice = chain.thisObject
                    val address =
                        (XposedHelpers.callMethod(thisDevice, "getAddress") as? String)?.uppercase()
                    val bluetoothArray = config.environment.bluetooth
                    if (address != null) {
                        for (i in 0 until bluetoothArray.size) {
                            val obj = bluetoothArray[i]
                            if (obj.address.uppercase() == address) {
                                val mockName = obj.name
                                if (mockName.isNotEmpty()) return@hookAllMethods mockName
                            }
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothDeviceClass, "getType") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val address =
                            (XposedHelpers.callMethod(chain.thisObject, "getAddress") as? String)
                                ?.uppercase()
                        if (address != null) {
                            for (i in 0 until bluetoothArray.size) {
                                val obj = bluetoothArray.getOrNull(i) ?: continue
                                if (obj.address.uppercase() == address) {
                                    return@hookAllMethods 2
                                }
                            }
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothDeviceClass, "getBondState") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val thisDevice = chain.thisObject
                        val address =
                            (XposedHelpers.callMethod(thisDevice, "getAddress") as? String)
                                ?.uppercase()
                        if (address != null) {
                            for (i in 0 until bluetoothArray.size) {
                                val obj = bluetoothArray.getOrNull(i) ?: continue
                                if (obj.address.uppercase() == address) {
                                    return@hookAllMethods if (obj.isConnected) 12 else 10
                                }
                            }
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothDeviceClass, "getUuids") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val thisDevice = chain.thisObject
                        val address =
                            (XposedHelpers.callMethod(thisDevice, "getAddress") as? String)
                                ?.uppercase()
                        var isMockDevice = false
                        if (address != null) {
                            for (i in 0 until bluetoothArray.size) {
                                val obj = bluetoothArray.getOrNull(i) ?: continue
                                if (obj.address.uppercase() == address) {
                                    isMockDevice = true
                                    break
                                }
                            }
                        }
                        if (isMockDevice) {
                            val parcelUuidClass =
                                XposedHelpers.findClassIfExists(
                                    "android.os.ParcelUuid",
                                    classLoader,
                                )
                            if (parcelUuidClass != null) {
                                try {
                                    val uuidObj =
                                        XposedHelpers.callStaticMethod(
                                            parcelUuidClass,
                                            "fromString",
                                            "0000fe3c-0000-1000-8000-00805f9b34fb",
                                        )
                                    if (uuidObj != null) {
                                        val array =
                                            java.lang.reflect.Array.newInstance(parcelUuidClass, 1)
                                        java.lang.reflect.Array.set(array, 0, uuidObj)
                                        return@hookAllMethods array
                                    }
                                } catch (_: Throwable) {}
                            }
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }

    val bluetoothManagerClass =
        XposedHelpers.findClassIfExists("android.bluetooth.BluetoothManager", classLoader)
    if (bluetoothManagerClass != null) {
        try {
            XposedHelpers.hookAllMethods(bluetoothManagerClass, "getAdapter") { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray())
                if (result != null) return@hookAllMethods result
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val adapterClass =
                        XposedHelpers.findClassIfExists(
                            "android.bluetooth.BluetoothAdapter",
                            classLoader,
                        )
                    if (adapterClass != null) {
                        return@hookAllMethods XposedHelpers.callStaticMethod(
                            adapterClass,
                            "getDefaultAdapter",
                        )
                    }
                }
                return@hookAllMethods null
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothManagerClass, "getConnectedDevices") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val list = ArrayList<Any>()
                        for (i in 0 until bluetoothArray.size) {
                            val obj = bluetoothArray[i]
                            if (obj.isConnected) {
                                val address = obj.address
                                if (address.isEmpty()) continue
                                val dev = createBluetoothDevice(classLoader, address)
                                if (dev != null) list.add(dev)
                            }
                        }
                        if (list.isNotEmpty()) return@hookAllMethods list
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(
                bluetoothManagerClass,
                "getDevicesMatchingConnectionStates",
            ) { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val list = ArrayList<Any>()
                        for (i in 0 until bluetoothArray.size) {
                            val obj = bluetoothArray[i]
                            if (obj.isConnected) {
                                val address = obj.address
                                if (address.isEmpty()) continue
                                val dev = createBluetoothDevice(classLoader, address)
                                if (dev != null) list.add(dev)
                            }
                        }
                        if (list.isNotEmpty()) return@hookAllMethods list
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }

    XposedBridge.log("[LocationSpoofer] Bluetooth LE hooks installed")
}

private fun LocationHooker.proceedWithRealScan(
    chain: XposedInterface.Chain,
    method: Executable,
): Any? =
    try {
        chain.proceed(chain.args.toTypedArray())
    } catch (e: Throwable) {
        if (bluetoothConfig() == null) throw e
        LocationHooker.primitiveDefault((method as Method).returnType)
    }

private fun LocationHooker.trackBleScan(scan: BleScan): Boolean {
    val isNew = bleScans.putIfAbsent(scan.callback, scan) == null
    if (isNew) wakeConfigWorker()
    return isNew
}

private fun LocationHooker.hookBleScans(scannerClass: Class<*>) {
    XposedHelpers.hookAllMethods(scannerClass, "startScan") { chain, method ->
        val callback = chain.args.firstNotNullOfOrNull { it as? ScanCallback }
        if (callback == null) {
            return@hookAllMethods if (bluetoothConfig() != null)
                ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED
            else chain.proceed(chain.args.toTypedArray())
        }
        val filters = chain.args.firstNotNullOfOrNull { it as? List<*> }.orEmpty()
        val settings = chain.args.firstNotNullOfOrNull { it as? ScanSettings }
        val scan =
            BleScan(
                callback,
                filters.filterIsInstance<ScanFilter>(),
                settings?.reportDelayMillis ?: 0L,
            )
        val isNew = trackBleScan(scan)
        return@hookAllMethods try {
            proceedWithRealScan(chain, method)
        } catch (e: Throwable) {
            if (isNew) bleScans.remove(callback)
            throw e
        }
    }
    XposedHelpers.hookAllMethods(scannerClass, "stopScan") { chain, method ->
        chain.args.firstOrNull()?.let { bleScans.remove(it) }
        return@hookAllMethods proceedWithRealScan(chain, method)
    }
    XposedHelpers.hookAllMethods(scannerClass, "postCallbackError") { chain, _ ->
        if (bluetoothConfig() != null) return@hookAllMethods null
        if (chain.args[1] != ScanCallback.SCAN_FAILED_ALREADY_STARTED) {
            chain.args[0]?.let { bleScans.remove(it) }
        }
        return@hookAllMethods chain.proceed(chain.args.toTypedArray())
    }
    val systemCallback =
        XposedHelpers.findClassIfExists(
            "${scannerClass.name}\$BleScanCallbackWrapper",
            scannerClass.classLoader,
        ) ?: return
    for (name in listOf("onScanResult", "onBatchScanResults", "onFoundOrLost")) {
        XposedHelpers.hookAllMethods(systemCallback, name) { chain, _ ->
            return@hookAllMethods if (bluetoothConfig() != null) null
            else chain.proceed(chain.args.toTypedArray())
        }
    }
}

private fun LocationHooker.hookLegacyBleScans(adapterClass: Class<*>) {
    XposedHelpers.hookAllMethods(adapterClass, "startLeScan") { chain, method ->
        val started = proceedWithRealScan(chain, method)
        val callback = chain.args.last()
        if (started == true || callback == null || bluetoothConfig() == null) {
            return@hookAllMethods started
        }
        val running =
            XposedHelpers.getObjectField(chain.thisObject!!, "mLeScanClients") as Map<*, *>
        if (callback in running) return@hookAllMethods false
        val filters =
            chain.args
                .firstNotNullOfOrNull { it as? Array<*> }
                .orEmpty()
                .filterIsInstance<UUID>()
                .map { ScanFilter.Builder().setServiceUuid(ParcelUuid(it)).build() }
        trackBleScan(BleScan(callback, filters, 0L))
        return@hookAllMethods true
    }
    XposedHelpers.hookAllMethods(adapterClass, "stopLeScan") { chain, method ->
        chain.args.firstOrNull()?.let { bleScans.remove(it) }
        return@hookAllMethods proceedWithRealScan(chain, method)
    }
}

internal fun LocationHooker.deliverBleScans(config: SpoofConfig, classLoader: ClassLoader) {
    val now = SystemClock.elapsedRealtime()
    val due = bleScans.values.mapNotNull { it.takeIfDue(now) }
    if (due.isEmpty()) return
    val results =
        config.environment.bluetooth.mapNotNull { buildScanResult(it, config, classLoader) }
    mainHandler?.post {
        for (scan in due) {
            if (bleScans[scan.callback] !== scan || bluetoothConfig() == null) continue
            runCatching { scan.deliver(results) }.onFailure { XposedBridge.log(it) }
        }
    }
}

private fun LocationHooker.buildScanResult(
    beacon: BluetoothBeacon,
    config: SpoofConfig,
    classLoader: ClassLoader,
): ScanResult? =
    runCatching {
            if (beacon.address.isEmpty()) return null
            val device = createBluetoothDevice(classLoader, beacon.address) ?: return null
            val record =
                XposedHelpers.callStaticMethod(
                    ScanRecord::class.java,
                    "parseFromBytes",
                    buildScanRecordBytes(beacon.name, beacon.scanRecordHex),
                )
            val rssi = beacon.rssi + if (config.enableJitter) Random.nextInt(-2, 3) else 0
            createScanResult(classLoader, device, record, rssi, SystemClock.elapsedRealtimeNanos())
                as? ScanResult
        }
        .onFailure { XposedBridge.log("[LocationSpoofer] 构造虚拟BLE失败: $it") }
        .getOrNull()
