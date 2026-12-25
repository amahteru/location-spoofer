package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.telephony.CellInfo
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.util.*
import java.util.concurrent.Executor

internal fun LocationHooker.hookCellEnvironment(classLoader: ClassLoader) {
    XposedBridge.logOpenCellId("Installing cell hooks classLoader=$classLoader")

    fun handleCellMethod(chain: XposedInterface.Chain, method: Executable): Any? {
        val methodName = method.name
        val config = cellConfig() ?: return chain.proceed(chain.args.toTypedArray())
        val lat = config.lat
        val lng = config.lng
        val cellCountForLog = config.environment.cells.size
        XposedBridge.logOpenCellIdEvery(
            "$methodName:called:$cellCountForLog",
            "$methodName called cellJsonCount=$cellCountForLog lat=$lat lng=$lng",
        )

        when (methodName) {
            "getCellLocation" -> {
                try {
                    val gsmCellLocationClass =
                        XposedHelpers.findClass(
                            "android.telephony.gsm.GsmCellLocation",
                            classLoader,
                        )
                    val fakeLocation = XposedHelpers.newInstance(gsmCellLocationClass)
                    val (lac, cid) = registeredCellCodes(config) ?: return null
                    XposedHelpers.callMethod(fakeLocation, "setLacAndCid", lac, cid)
                    XposedBridge.logOpenCellId(
                        "getCellLocation returning GsmCellLocation lac=$lac cid=$cid"
                    )
                    return fakeLocation
                } catch (e: Throwable) {
                    XposedBridge.logOpenCellId("getCellLocation failed: $e")
                    return null
                }
            }

            "getAllCellInfo" -> {
                try {
                    val fakeCells = buildFakeCellInfoList(classLoader, config)
                    XposedBridge.logOpenCellIdEvery(
                        "getAllCellInfo:return:${fakeCells.size}",
                        "getAllCellInfo returning fakeCells=${fakeCells.size}",
                    )
                    return fakeCells
                } catch (e: Throwable) {
                    XposedBridge.logOpenCellId("getAllCellInfo build failed: $e")
                    return ArrayList<Any>()
                }
            }

            "getNeighboringCellInfo" -> {
                XposedBridge.logOpenCellId("getNeighboringCellInfo returning empty list")
                return ArrayList<Any>()
            }
        }
        return chain.proceed(chain.args.toTypedArray())
    }

    try {
        XposedHelpers.hookMethod(
            "android.telephony.TelephonyManager",
            classLoader,
            "getAllCellInfo",
        ) { chain, method ->
            return@hookMethod handleCellMethod(chain, method)
        }

        XposedHelpers.hookMethod(
            "android.telephony.TelephonyManager",
            classLoader,
            "getCellLocation",
        ) { chain, method ->
            return@hookMethod handleCellMethod(chain, method)
        }

        XposedHelpers.hookMethod(
            "android.telephony.TelephonyManager",
            classLoader,
            "getNeighboringCellInfo",
        ) { chain, method ->
            return@hookMethod handleCellMethod(chain, method)
        }
        XposedBridge.logOpenCellId(
            "Installed TelephonyManager getAllCellInfo/getCellLocation/getNeighboringCellInfo hooks"
        )
    } catch (e: Throwable) {
        XposedBridge.logOpenCellId("Install basic TelephonyManager cell hooks failed: $e")
    }

    fun handleTelephonyMeta(chain: XposedInterface.Chain, method: Executable): Any? {
        val methodName = method.name
        val config = cellConfig() ?: return chain.proceed(chain.args.toTypedArray())
        val cellArray = config.environment.cells
        XposedBridge.logOpenCellIdEvery(
            "$methodName:called:${cellArray.size}",
            "$methodName called cellJsonCount=${cellArray.size}",
        )
        when (methodName) {
            "getNetworkOperator" -> {
                val cell = registeredCell(cellArray)
                if (cell != null) {
                    val operator = cell.operatorNumeric()
                    XposedBridge.logOpenCellIdEvery(
                        "getNetworkOperator:return:$operator",
                        "getNetworkOperator returning $operator",
                    )
                    return operator
                }
            }

            "getNetworkOperatorName" -> {
                val cell = registeredCell(cellArray)
                if (cell != null) {
                    val result = cell.operatorName()
                    XposedBridge.logOpenCellIdEvery(
                        "getNetworkOperatorName:return:${result}",
                        "getNetworkOperatorName returning ${result}",
                    )
                    return result
                }
            }

            "getNetworkType",
            "getDataNetworkType" -> {
                val registered = registeredCell(cellArray)
                val type =
                    if (registered != null) {
                        normalizeCellType(registered.type)
                    } else "LTE"
                return when (type) {
                    "NR" -> 20
                    "GSM" -> 16
                    "WCDMA",
                    "UMTS" -> 3
                    else -> 13
                }
            }
            "getPhoneType" -> return 1
            "getServiceState",
            "getServiceStateForSlot" -> {
                buildFakeServiceState(classLoader, cellArray)?.let {
                    XposedBridge.logOpenCellIdEvery(
                        "$methodName:return-service-state",
                        "$methodName returning fake ServiceState",
                    )
                    return it
                }
            }

            "getSignalStrength" -> {
                buildFakeSignalStrength(classLoader, config)?.let {
                    XposedBridge.logOpenCellIdEvery(
                        "getSignalStrength:return-signal-strength",
                        "getSignalStrength returning fake SignalStrength",
                    )
                    return it
                }
            }
        }
        return chain.proceed(chain.args.toTypedArray())
    }

    val telephonyMetaMethods =
        listOf(
            "getNetworkOperator",
            "getNetworkOperatorName",
            "getNetworkType",
            "getDataNetworkType",
            "getPhoneType",
            "getServiceState",
            "getServiceStateForSlot",
            "getSignalStrength",
        )
    for (method in telephonyMetaMethods) {
        try {
            XposedHelpers.hookAllMethods(
                XposedHelpers.findClass("android.telephony.TelephonyManager", classLoader),
                method,
            ) { chain, method ->
                return@hookAllMethods handleTelephonyMeta(chain, method)
            }
            XposedBridge.logOpenCellId("Installed TelephonyManager.$method hook")
        } catch (e: Throwable) {
            XposedBridge.logOpenCellId("Install TelephonyManager.$method hook failed: $e")
        }
    }

    try {
        XposedHelpers.hookAllMethods(
            XposedHelpers.findClass("android.telephony.TelephonyManager", classLoader),
            "requestCellInfoUpdate",
        ) { chain, method ->
            val config =
                cellConfig() ?: return@hookAllMethods chain.proceed(chain.args.toTypedArray())

            val executor = chain.args[0] as? Executor ?: return@hookAllMethods null
            val callback = chain.args[1] ?: return@hookAllMethods null
            XposedBridge.logOpenCellIdEvery(
                "requestCellInfoUpdate:called:${callback.javaClass.name}",
                "requestCellInfoUpdate called callback=${callback.javaClass.name} args=${chain.args.size}",
            )

            val fakeCells = buildFakeCellInfoList(classLoader, config)

            executor.execute {
                try {
                    XposedHelpers.callMethod(callback, "onCellInfo", fakeCells)
                    XposedBridge.logOpenCellId(
                        "requestCellInfoUpdate dispatched onCellInfo fakeCells=${fakeCells.size}"
                    )
                } catch (e: Throwable) {
                    XposedBridge.logOpenCellId("requestCellInfoUpdate onCellInfo failed: $e")
                }
            }
            return@hookAllMethods null
        }
        XposedBridge.logOpenCellId("Installed TelephonyManager.requestCellInfoUpdate hook")
    } catch (e: Throwable) {
        XposedBridge.logOpenCellId("Install TelephonyManager.requestCellInfoUpdate hook failed: $e")
    }

    hookCellCallbacks(classLoader)
    XposedBridge.logOpenCellId("Cell environment hooks installed")
}

private fun LocationHooker.hookCellCallbacks(classLoader: ClassLoader) {
    val fakes: Map<String, (SpoofConfig, Any?) -> Any?> =
        mapOf(
            "onCellInfoChanged" to { config, _ -> buildFakeCellInfoList(classLoader, config) },
            "onCellLocationChanged" to
                { config, _ ->
                    val cells =
                        buildFakeCellInfoList(classLoader, config).filterIsInstance<CellInfo>()
                    (cells.firstOrNull { it.isRegistered } ?: cells.firstOrNull())?.cellIdentity
                },
            "onServiceStateChanged" to
                { config, real ->
                    buildFakeServiceState(classLoader, config.environment.cells) ?: real
                },
            "onSignalStrengthsChanged" to
                { config, real ->
                    buildFakeSignalStrength(classLoader, config) ?: real
                },
        )
    for (owner in listOf("TelephonyCallback", "PhoneStateListener")) {
        val stub =
            XposedHelpers.findClassIfExists(
                "android.telephony.$owner\$IPhoneStateListenerStub",
                classLoader,
            ) ?: continue
        for ((callback, fake) in fakes) {
            XposedHelpers.hookAllMethods(stub, callback) { chain, _ ->
                val args = chain.args.toTypedArray()
                cellConfig()?.let { args[0] = fake(it, args[0]) }
                return@hookAllMethods chain.proceed(args)
            }
        }
    }
}
