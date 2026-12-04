package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.os.SystemClock
import android.util.SparseArray
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.lang.reflect.Method
import java.util.*
import kotlin.random.Random

internal fun LocationHooker.hookBluetoothLE(
    classLoader: ClassLoader,
    isCoreSystemProcess: Boolean = false,
) {
    if (isCoreSystemProcess) {
        XposedBridge.log("[LocationSpoofer] Skipping Bluetooth LE hooks in core system process")
        return
    }

    val mainHandler = Handler(Looper.getMainLooper())
    val scanRecordClass =
        XposedHelpers.findClassIfExists("android.bluetooth.le.ScanRecord", classLoader)

    val leScannerClass =
        XposedHelpers.findClassIfExists("android.bluetooth.le.BluetoothLeScanner", classLoader)
    if (leScannerClass != null) {
        val scanMethodNames = arrayOf("startScan", "startScanFromSource")
        for (scanName in scanMethodNames) {
            try {
                XposedHelpers.hookAllMethods(leScannerClass, scanName) { chain, method ->
                    XposedBridge.log(
                        "[LocationSpoofer] 捕获到 BluetoothLeScanner.$scanName: args=${chain.args.map { it?.javaClass?.simpleName }}"
                    )
                    val config = readConfig()
                    if (config == null || !config.active || !config.mockBluetooth) {
                        XposedBridge.log(
                            "[LocationSpoofer] BluetoothLeScanner.$scanName 放行原生系统 (active/mock_bt 为 false)"
                        )
                        return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                    }
                    val callback =
                        chain.args.firstOrNull { isScanCallback(it) }
                            ?: chain.args.lastOrNull {
                                it != null &&
                                    it !is Collection<*> &&
                                    !it.javaClass.name.contains("ScanFilter") &&
                                    !it.javaClass.name.contains("ScanSettings") &&
                                    !it.javaClass.name.contains("PendingIntent") &&
                                    !it.javaClass.name.contains("WorkSource")
                            }
                    if (callback != null) {
                        XposedBridge.log(
                            "[LocationSpoofer] 成功拦截 $scanName, 目标回调=${callback.javaClass.name}, 启动心跳分发"
                        )
                        startBleTimer(callback, classLoader)
                    } else {
                        XposedBridge.log(
                            "[LocationSpoofer] $scanName 未找到匹配的 ScanCallback, args=${chain.args.map { it?.javaClass?.name }}"
                        )
                    }
                    if (method is Method && method.returnType == Int::class.javaPrimitiveType) {
                        return@hookAllMethods 0
                    }
                    return@hookAllMethods null
                }
            } catch (e: Throwable) {
                XposedBridge.log("[LocationSpoofer] Hook BluetoothLeScanner.$scanName 异常: $e")
            }
        }

        try {
            XposedHelpers.hookAllMethods(leScannerClass, "stopScan") { chain, _ ->
                val callback =
                    chain.args.firstOrNull { isScanCallback(it) }
                        ?: chain.args.lastOrNull {
                            it != null &&
                                it !is List<*> &&
                                !it.javaClass.name.contains("PendingIntent")
                        }
                if (callback != null) {
                    stopBleTimer(callback)
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }

    val bluetoothAdapterClass =
        XposedHelpers.findClassIfExists("android.bluetooth.BluetoothAdapter", classLoader)
    if (bluetoothAdapterClass != null) {
        try {
            XposedHelpers.hookAllMethods(bluetoothAdapterClass, "startLeScan") { chain, _ ->
                XposedBridge.log(
                    "[LocationSpoofer] 捕获到 BluetoothAdapter.startLeScan: args=${chain.args.map { it?.javaClass?.simpleName }}"
                )
                val config = readConfig()
                if (config == null || !config.active || !config.mockBluetooth) {
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
                val callback =
                    chain.args.firstOrNull { isLeScanCallback(it) }
                        ?: chain.args.lastOrNull { it != null && it !is Array<*> }
                if (callback != null) {
                    XposedBridge.log(
                        "[LocationSpoofer] 成功拦截 startLeScan, 目标回调=${callback.javaClass.name}"
                    )
                    startOldLeScanTimer(callback, classLoader)
                }
                return@hookAllMethods true
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(bluetoothAdapterClass, "stopLeScan") { chain, _ ->
                val callback =
                    chain.args.firstOrNull { isLeScanCallback(it) }
                        ?: chain.args.lastOrNull { it != null && it !is Array<*> }
                if (callback != null) {
                    stopBleTimer(callback)
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}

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

        try {
            XposedHelpers.hookAllMethods(bluetoothAdapterClass, "startDiscovery") { chain, _ ->
                val config =
                    readConfig() ?: return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                if (!config.active || !config.mockBluetooth) {
                    return@hookAllMethods chain.proceed(chain.args.toTypedArray())
                }
                val bluetoothArray = config.environment.bluetooth
                if (bluetoothArray.isNotEmpty()) {
                    try {
                        val activityThreadClass =
                            XposedHelpers.findClassIfExists(
                                "android.app.ActivityThread",
                                classLoader,
                            )
                        val app =
                            if (activityThreadClass != null) {
                                XposedHelpers.callStaticMethod(
                                    activityThreadClass,
                                    "currentApplication",
                                ) as? Context
                            } else null

                        if (app != null) {
                            mainHandler.postDelayed(
                                {
                                    try {
                                        app.sendBroadcast(
                                            Intent(
                                                "android.bluetooth.adapter.action.DISCOVERY_STARTED"
                                            )
                                        )
                                    } catch (_: Throwable) {}
                                },
                                50,
                            )
                            for (i in 0 until bluetoothArray.size) {
                                val obj = bluetoothArray[i]
                                val address = obj.address
                                if (address.isEmpty()) continue
                                val name = obj.name
                                val rssi = obj.rssi
                                val dev = createBluetoothDevice(classLoader, address) ?: continue
                                mainHandler.postDelayed(
                                    {
                                        try {
                                            val foundIntent =
                                                Intent("android.bluetooth.device.action.FOUND")
                                                    .apply {
                                                        putExtra(
                                                            "android.bluetooth.device.extra.DEVICE",
                                                            dev as Parcelable,
                                                        )
                                                        putExtra(
                                                            "android.bluetooth.device.extra.NAME",
                                                            name,
                                                        )
                                                        putExtra(
                                                            "android.bluetooth.device.extra.RSSI",
                                                            rssi.toShort(),
                                                        )
                                                    }
                                            app.sendBroadcast(foundIntent)
                                        } catch (_: Throwable) {}
                                    },
                                    (100 + i * 150).toLong(),
                                )
                            }
                        }
                    } catch (_: Throwable) {}
                }
                return@hookAllMethods true
            }
        } catch (_: Throwable) {}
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

        try {
            XposedHelpers.hookAllMethods(bluetoothDeviceClass, "connectGatt") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val gattCallback =
                        chain.args.firstOrNull {
                            it != null && it.javaClass.name.contains("GattCallback")
                        }
                    val result = chain.proceed(chain.args.toTypedArray())
                    if (gattCallback != null && result != null) {
                        mainHandler.postDelayed(
                            {
                                try {
                                    XposedHelpers.callMethod(
                                        gattCallback,
                                        "onConnectionStateChange",
                                        result,
                                        0,
                                        2,
                                    )
                                } catch (_: Throwable) {}
                            },
                            200,
                        )
                    }
                    return@hookAllMethods result
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }

    if (scanRecordClass != null) {
        try {
            XposedHelpers.hookAllMethods(scanRecordClass, "getDeviceName") { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray())
                if (result != null && (result as? String)?.isNotEmpty() == true) {
                    return@hookAllMethods result
                }
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val name = bluetoothArray[0].name
                        if (name.isNotEmpty()) return@hookAllMethods name
                    }
                }
                return@hookAllMethods result
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(scanRecordClass, "getServiceUuids") { chain, _ ->
                val result = chain.proceed(chain.args.toTypedArray()) as? List<*>
                if (!result.isNullOrEmpty()) return@hookAllMethods result
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val parcelUuidClass =
                        XposedHelpers.findClassIfExists("android.os.ParcelUuid", classLoader)
                    if (parcelUuidClass != null) {
                        try {
                            val uuidObj =
                                XposedHelpers.callStaticMethod(
                                    parcelUuidClass,
                                    "fromString",
                                    "0000fe3c-0000-1000-8000-00805f9b34fb",
                                )
                            if (uuidObj != null) return@hookAllMethods listOf(uuidObj)
                        } catch (_: Throwable) {}
                    }
                }
                return@hookAllMethods result
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(scanRecordClass, "getManufacturerSpecificData") { chain, _
                ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val hex = bluetoothArray[0].scanRecordHex
                        val rawBytes =
                            if (hex.isNotEmpty()) hexStringToByteArray(hex) else ByteArray(0)
                        if (rawBytes.isNotEmpty()) {
                            if (chain.args.isEmpty()) {
                                val sparseArray = SparseArray<ByteArray>()
                                sparseArray.put(0x0100, rawBytes)
                                sparseArray.put(0x0001, rawBytes)
                                sparseArray.put(256, rawBytes)
                                sparseArray.put(1, rawBytes)
                                sparseArray.put(0, rawBytes)
                                return@hookAllMethods sparseArray
                            } else {
                                return@hookAllMethods rawBytes
                            }
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}

        try {
            XposedHelpers.hookAllMethods(scanRecordClass, "getBytes") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    val bluetoothArray = config.environment.bluetooth
                    if (bluetoothArray.isNotEmpty()) {
                        val obj = bluetoothArray[0]
                        val hex = obj.scanRecordHex
                        val name = obj.name
                        val address = obj.address
                        val rawBytes = buildScanRecordBytes(name, hex, address)
                        if (rawBytes.isNotEmpty()) {
                            return@hookAllMethods rawBytes
                        }
                    }
                }
                return@hookAllMethods chain.proceed(chain.args.toTypedArray())
            }
        } catch (_: Throwable) {}
    }

    val scanFilterClass =
        XposedHelpers.findClassIfExists("android.bluetooth.le.ScanFilter", classLoader)
    if (scanFilterClass != null) {
        try {
            XposedHelpers.hookAllMethods(scanFilterClass, "matches") { chain, _ ->
                val config = readConfig()
                if (config != null && config.active && config.mockBluetooth) {
                    return@hookAllMethods true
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

internal fun LocationHooker.dispatchScanResultToCallback(callback: Any, scanResultObj: Any) {
    var dispatched = false
    var c: Class<*>? = callback.javaClass
    while (c != null && c != Any::class.java) {
        for (m in c.declaredMethods) {
            if (m.name == "onScanResult") {
                if (m.parameterCount == 2) {
                    try {
                        m.isAccessible = true
                        m.invoke(callback, 1, scanResultObj)
                        dispatched = true
                        break
                    } catch (e: Throwable) {
                        XposedBridge.log(
                            "[LocationSpoofer] dispatch onScanResult (2-args) direct error: ${e.cause ?: e}"
                        )
                    }
                } else if (m.parameterCount == 1) {
                    try {
                        m.isAccessible = true
                        m.invoke(callback, scanResultObj)
                        dispatched = true
                        break
                    } catch (e: Throwable) {
                        XposedBridge.log(
                            "[LocationSpoofer] dispatch onScanResult (1-arg) direct error: ${e.cause ?: e}"
                        )
                    }
                }
            }
        }
        if (dispatched) break
        c = c.superclass
    }
    if (!dispatched) {
        try {
            XposedHelpers.callMethod(callback, "onScanResult", 1, scanResultObj)
            dispatched = true
        } catch (_: Throwable) {
            try {
                XposedHelpers.callMethod(callback, "onScanResult", scanResultObj)
                dispatched = true
            } catch (_: Throwable) {}
        }
    }
    if (!dispatched) {
        try {
            val inner =
                XposedHelpers.getObjectField(callback, "mScanCallback")
                    ?: XposedHelpers.getObjectField(callback, "mCallback")
            if (inner != null) {
                dispatchScanResultToCallback(inner, scanResultObj)
            }
        } catch (_: Throwable) {}
    }
}

internal fun LocationHooker.dispatchBatchResultsToCallback(callback: Any, results: List<Any>) {
    var dispatched = false
    var c: Class<*>? = callback.javaClass
    while (c != null && c != Any::class.java) {
        for (m in c.declaredMethods) {
            if (m.name == "onBatchScanResults" && m.parameterCount == 1) {
                try {
                    m.isAccessible = true
                    m.invoke(callback, results)
                    dispatched = true
                    break
                } catch (_: Throwable) {}
            }
        }
        if (dispatched) break
        c = c.superclass
    }
    if (!dispatched) {
        try {
            XposedHelpers.callMethod(callback, "onBatchScanResults", results)
        } catch (_: Throwable) {}
    }
}

internal fun LocationHooker.deliverBleScanResults(
    config: SpoofConfig,
    callback: Any,
    cl: ClassLoader,
) {
    val mainHandler = Handler(Looper.getMainLooper())
    val scanRecordClass = XposedHelpers.findClassIfExists("android.bluetooth.le.ScanRecord", cl)
    if (!config.mockBluetooth) return
    val bluetoothArray = config.environment.bluetooth
    if (bluetoothArray.size == 0) return

    val results = ArrayList<Any>()
    val targetScanRecordClass =
        XposedHelpers.findClassIfExists("android.bluetooth.le.ScanRecord", cl) ?: scanRecordClass
    val timestampNanos = SystemClock.elapsedRealtimeNanos()

    for (i in 0 until bluetoothArray.size) {
        try {
            val obj = bluetoothArray[i]
            val address = obj.address
            if (address.isEmpty()) continue
            val name = obj.name
            val baseRssi = obj.rssi
            val rssi = baseRssi + (if (config.enableJitter) Random.nextInt(-2, 3) else 0)
            val hexRecord = obj.scanRecordHex
            val rawBytes = buildScanRecordBytes(name, hexRecord, address)

            val device = createBluetoothDevice(cl, address)
            if (device == null) {
                XposedBridge.log("[LocationSpoofer] 创建虚拟蓝牙设备失败 address=$address")
                continue
            }

            var scanRecord: Any? = null
            if (targetScanRecordClass != null && rawBytes.isNotEmpty()) {
                try {
                    scanRecord =
                        XposedHelpers.callStaticMethod(
                            targetScanRecordClass,
                            "parseFromBytes",
                            rawBytes,
                        )
                } catch (e: Throwable) {
                    XposedBridge.log("[LocationSpoofer] ScanRecord.parseFromBytes 异常: $e")
                }
            }

            val scanResultObj = createScanResult(cl, device, scanRecord, rssi, timestampNanos)
            if (scanResultObj != null) {
                results.add(scanResultObj)
                mainHandler.post {
                    try {
                        dispatchScanResultToCallback(callback, scanResultObj)
                        XposedBridge.log(
                            "[LocationSpoofer] 成功派发 onScanResult 给 ${callback.javaClass.name} | MAC=$address RSSI=$rssi 广播包长=${rawBytes.size}"
                        )
                    } catch (e: Throwable) {
                        XposedBridge.log("[LocationSpoofer] 派发 onScanResult 异常: $e")
                    }
                }
            } else {
                XposedBridge.log("[LocationSpoofer] 创建 ScanResult 失败 address=$address")
            }
        } catch (e: Throwable) {
            XposedBridge.log("[LocationSpoofer] 构造虚拟BLE失败: $e")
        }
    }
    if (results.isNotEmpty()) {
        mainHandler.post {
            try {
                dispatchBatchResultsToCallback(callback, results)
            } catch (_: Throwable) {}
        }
    }
}

internal fun LocationHooker.startBleTimer(callback: Any, cl: ClassLoader) {
    bleScanTimers.remove(callback)?.cancel()
    val timer = Timer("LocationSpoofer-BleTimer", true)
    bleScanTimers[callback] = timer

    val config = readConfig()
    if (config != null && config.active && config.mockBluetooth) {
        deliverBleScanResults(config, callback, cl)
    }

    timer.schedule(
        object : TimerTask() {
            override fun run() {
                val cfg = readConfig()
                if (cfg == null || !cfg.active || !cfg.mockBluetooth) {
                    cancel()
                    bleScanTimers.remove(callback)
                    return
                }
                deliverBleScanResults(cfg, callback, cl)
            }
        },
        200L,
        200L,
    )
}

internal fun LocationHooker.stopBleTimer(callback: Any) {
    bleScanTimers.remove(callback)?.cancel()
}

internal fun LocationHooker.deliverOldLeScanResults(
    config: SpoofConfig,
    callback: Any,
    cl: ClassLoader,
) {
    val mainHandler = Handler(Looper.getMainLooper())
    if (!config.mockBluetooth) return
    val bluetoothArray = config.environment.bluetooth
    if (bluetoothArray.size == 0) return

    for (i in 0 until bluetoothArray.size) {
        try {
            val obj = bluetoothArray[i]
            val address = obj.address
            if (address.isEmpty()) continue
            val name = obj.name
            val baseRssi = obj.rssi
            val rssi = baseRssi + (if (config.enableJitter) Random.nextInt(-2, 3) else 0)
            val hexRecord = obj.scanRecordHex
            val rawBytes = buildScanRecordBytes(name, hexRecord, address)

            val device = createBluetoothDevice(cl, address) ?: continue
            mainHandler.post {
                try {
                    XposedHelpers.callMethod(callback, "onLeScan", device, rssi, rawBytes)
                } catch (_: Throwable) {}
            }
        } catch (e: Throwable) {
            XposedBridge.log("[LocationSpoofer] 构造旧版LeScan失败: $e")
        }
    }
}

internal fun LocationHooker.startOldLeScanTimer(callback: Any, cl: ClassLoader) {
    bleScanTimers.remove(callback)?.cancel()
    val timer = Timer("LocationSpoofer-OldBleTimer", true)
    bleScanTimers[callback] = timer

    val config = readConfig()
    if (config != null && config.active && config.mockBluetooth) {
        deliverOldLeScanResults(config, callback, cl)
    }

    timer.schedule(
        object : TimerTask() {
            override fun run() {
                val cfg = readConfig()
                if (cfg == null || !cfg.active || !cfg.mockBluetooth) {
                    cancel()
                    bleScanTimers.remove(callback)
                    return
                }
                deliverOldLeScanResults(cfg, callback, cl)
            }
        },
        200L,
        200L,
    )
}
