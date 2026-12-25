package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.CarrierNames
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import java.util.*

internal fun LocationHooker.buildFakeCellInfoList(
    classLoader: ClassLoader,
    config: SpoofConfig?,
): ArrayList<Any> {
    val result = ArrayList<Any>()

    val cellArray = config?.environment?.cells
    XposedBridge.logOpenCellIdEvery(
        "buildFakeCellInfoList:called:${cellArray?.size ?: 0}",
        "buildFakeCellInfoList called cellJsonCount=${cellArray?.size ?: 0}",
    )
    if (!cellArray.isNullOrEmpty()) {
        var gsmCount = 0
        var wcdmaCount = 0
        var lteCount = 0
        var nrCount = 0
        var firstSummary: String? = null
        for (i in 0 until cellArray.size) {
            try {
                val obj = cellArray[i]
                val type = normalizeCellType(obj.type)
                val isRegistered = obj.isRegistered
                when (type) {
                    "GSM" -> gsmCount++
                    "WCDMA",
                    "UMTS" -> wcdmaCount++
                    "NR" -> nrCount++
                    else -> lteCount++
                }

                val mcc = firstPositive(obj.mcc, default = 460)
                val mnc = firstPositive(obj.mnc, default = 0)
                val tacOrLac = cellAreaCode(obj, 10000)
                val cellId = cellIdentityCode(obj)
                val pci = firstPositive(obj.pci, obj.psc, default = (cellId % 504).toInt())
                val dbm = signalDbm(obj, i)
                if (firstSummary == null) {
                    firstSummary =
                        "$type/$mcc-$mnc area=$tacOrLac identity=$cellId dbm=$dbm registered=$isRegistered"
                }
                if (LocationHooker.VERBOSE_CELL_BUILD_LOGS) {
                    XposedBridge.logOpenCellId(
                        "buildFakeCellInfoList source[$i] type=$type registered=$isRegistered mcc=$mcc mnc=$mnc area=$tacOrLac identity=$cellId pci=$pci dbm=$dbm"
                    )
                }

                val cellInfoClass =
                    when (type) {
                        "GSM" ->
                            XposedHelpers.findClass(
                                "android.telephony.CellInfoGsm",
                                classLoader,
                            )

                        "WCDMA",
                        "UMTS" ->
                            XposedHelpers.findClass(
                                "android.telephony.CellInfoWcdma",
                                classLoader,
                            )

                        "NR" ->
                            try {
                                XposedHelpers.findClass("android.telephony.CellInfoNr", classLoader)
                            } catch (e: Throwable) {
                                XposedHelpers.findClass(
                                    "android.telephony.CellInfoLte",
                                    classLoader,
                                )
                            }

                        else ->
                            XposedHelpers.findClass(
                                "android.telephony.CellInfoLte",
                                classLoader,
                            )
                    }
                val cellInfo = XposedHelpers.newInstance(cellInfoClass)

                val connectionStatus = if (isRegistered) 1 else 0
                runCatching { XposedHelpers.setBooleanField(cellInfo, "mRegistered", isRegistered) }
                try {
                    XposedHelpers.setIntField(
                        cellInfo,
                        "mCellConnectionStatus",
                        connectionStatus,
                    )
                } catch (_: Throwable) {}
                runCatching {
                    if (isRegistered) XposedHelpers.callMethod(cellInfo, "setRegistered", true)
                }

                try {
                    XposedHelpers.setLongField(
                        cellInfo,
                        "mTimeStamp",
                        SystemClock.elapsedRealtimeNanos(),
                    )
                } catch (_: Throwable) {}

                val cellIdentityClass =
                    when (type) {
                        "GSM" ->
                            XposedHelpers.findClass(
                                "android.telephony.CellIdentityGsm",
                                classLoader,
                            )

                        "WCDMA",
                        "UMTS" ->
                            XposedHelpers.findClass(
                                "android.telephony.CellIdentityWcdma",
                                classLoader,
                            )

                        "NR" ->
                            try {
                                XposedHelpers.findClass(
                                    "android.telephony.CellIdentityNr",
                                    classLoader,
                                )
                            } catch (e: Throwable) {
                                XposedHelpers.findClass(
                                    "android.telephony.CellIdentityLte",
                                    classLoader,
                                )
                            }

                        else ->
                            XposedHelpers.findClass(
                                "android.telephony.CellIdentityLte",
                                classLoader,
                            )
                    }
                val mccStr = mcc.toString()
                val mncStr = if (mnc < 10) "0$mnc" else mnc.toString()
                val cellIdentity =
                    constructCellIdentityByType(
                        type,
                        cellIdentityClass,
                        mcc,
                        mccStr,
                        mnc,
                        mncStr,
                        tacOrLac,
                        cellId,
                        pci,
                    )
                if (LocationHooker.VERBOSE_CELL_BUILD_LOGS) {
                    XposedBridge.logOpenCellId(
                        "Built $type identity: MCC=$mcc MNC=$mnc TAC/LAC=$tacOrLac CI/CID=$cellId PCI=$pci -> ${cellIdentity.javaClass.simpleName}"
                    )
                }

                try {
                    val verifyMethod =
                        when (type) {
                            "LTE" -> "getCi"
                            "GSM" -> "getLac"
                            "WCDMA",
                            "UMTS" -> "getLac"
                            "NR" -> "getPci"
                            else -> "getCi"
                        }
                    val readBack = XposedHelpers.callMethod(cellIdentity, verifyMethod) as? Int
                    if (readBack == Int.MAX_VALUE || readBack == -1) {
                        XposedBridge.logOpenCellId(
                            "WARNING: $type.$verifyMethod()=$readBack, identity injection may have failed"
                        )
                    } else if (LocationHooker.VERBOSE_CELL_BUILD_LOGS) {
                        XposedBridge.logOpenCellId("VERIFY OK: $type.$verifyMethod()=$readBack")
                    }
                } catch (_: Throwable) {}

                val identityField =
                    when (type) {
                        "GSM" -> "mCellIdentityGsm"
                        "WCDMA",
                        "UMTS" -> "mCellIdentityWcdma"
                        "NR" -> "mCellIdentityNr"
                        else -> "mCellIdentityLte"
                    }
                runCatching { XposedHelpers.setObjectField(cellInfo, identityField, cellIdentity) }
                runCatching {
                    XposedHelpers.setObjectField(cellInfo, "mCellIdentity", cellIdentity)
                }

                val cssClass =
                    when (type) {
                        "GSM" ->
                            XposedHelpers.findClass(
                                "android.telephony.CellSignalStrengthGsm",
                                classLoader,
                            )

                        "WCDMA",
                        "UMTS" ->
                            XposedHelpers.findClass(
                                "android.telephony.CellSignalStrengthWcdma",
                                classLoader,
                            )

                        "NR" ->
                            try {
                                XposedHelpers.findClass(
                                    "android.telephony.CellSignalStrengthNr",
                                    classLoader,
                                )
                            } catch (e: Throwable) {
                                XposedHelpers.findClass(
                                    "android.telephony.CellSignalStrengthLte",
                                    classLoader,
                                )
                            }

                        else ->
                            XposedHelpers.findClass(
                                "android.telephony.CellSignalStrengthLte",
                                classLoader,
                            )
                    }
                val css = XposedHelpers.newInstance(cssClass)

                when (type) {
                    "GSM" -> {
                        val asu = ((dbm + 113) / 2).coerceIn(0, 31)
                        runCatching { XposedHelpers.setIntField(css, "mRssi", dbm) }
                        runCatching { XposedHelpers.setIntField(css, "mGsmSignalStrength", asu) }
                        try {
                            XposedHelpers.setIntField(css, "mSignalStrength", dbm)
                        } catch (_: Throwable) {}
                    }

                    "WCDMA",
                    "UMTS" -> {
                        val asu = (dbm + 116).coerceIn(0, 95)
                        runCatching { XposedHelpers.setIntField(css, "mRscp", dbm) }
                        try {
                            XposedHelpers.setIntField(css, "mSignalStrength", dbm)
                        } catch (_: Throwable) {}
                    }

                    "NR" -> {
                        runCatching { XposedHelpers.setIntField(css, "mCsiRsrp", dbm) }
                        runCatching { XposedHelpers.setIntField(css, "mCsiRsrq", -10) }
                        runCatching { XposedHelpers.setIntField(css, "mCsiSinr", 15) }
                        runCatching { XposedHelpers.setIntField(css, "mSsRsrp", dbm) }
                        runCatching { XposedHelpers.setIntField(css, "mSsRsrq", -10) }
                        try {
                            XposedHelpers.setIntField(css, "mSsSinr", 15)
                        } catch (_: Throwable) {}
                    }

                    else -> {
                        runCatching { XposedHelpers.setIntField(css, "mRsrp", dbm) }
                        runCatching { XposedHelpers.setIntField(css, "mRsrq", -10) }
                        runCatching { XposedHelpers.setIntField(css, "mRssnr", 300) }
                        try {
                            XposedHelpers.setIntField(css, "mSignalStrength", dbm + 113)
                        } catch (_: Throwable) {}
                    }
                }

                val cssField =
                    when (type) {
                        "GSM" -> "mCellSignalStrengthGsm"
                        "WCDMA",
                        "UMTS" -> "mCellSignalStrengthWcdma"
                        "NR" -> "mCellSignalStrengthNr"
                        else -> "mCellSignalStrengthLte"
                    }
                runCatching { XposedHelpers.setObjectField(cellInfo, cssField, css) }
                runCatching { XposedHelpers.setObjectField(cellInfo, "mCellSignalStrength", css) }

                result.add(cellInfo)
            } catch (e: Throwable) {
                XposedBridge.logOpenCellId(
                    "buildFakeCellInfoList failed to parse/build cell_json[$i]",
                    e,
                )
            }
        }
        XposedBridge.logOpenCellIdEvery(
            "buildFakeCellInfoList:return:$lteCount:$nrCount:$wcdmaCount:$gsmCount:${result.size}:$firstSummary",
            "buildFakeCellInfoList returning ${result.size} cells from cell_json types=LTE:$lteCount NR:$nrCount WCDMA:$wcdmaCount GSM:$gsmCount first=$firstSummary",
        )
        return result
    }

    return result
}

internal fun LocationHooker.normalizeCellType(rawType: String): String =
    CellTower.normalizeType(rawType).takeUnless { it == "CDMA" } ?: "LTE"

internal fun LocationHooker.cellAreaCode(cell: CellTower, default: Int): Int =
    firstPositive(cell.tac, cell.lac, default = default)

internal fun LocationHooker.cellIdentityCode(cell: CellTower): Long {
    val type = normalizeCellType(cell.type)
    if (type == "NR" && cell.nci > 0) return cell.nci
    val default = if (type == "GSM") 10000 else 100000
    return firstPositive(cell.ci, cell.cid, cell.basestationId, default = default).toLong()
}

internal fun registeredCell(cells: List<CellTower>?): CellTower? =
    cells?.firstOrNull { it.isRegistered } ?: cells?.firstOrNull()

private fun CellTower.operatorMcc(): Int = firstPositive(mcc, default = 460)

private fun CellTower.operatorMnc(): Int = mnc.coerceAtLeast(0)

internal fun CellTower.operatorNumeric(): String =
    String.format(Locale.US, "%d%02d", operatorMcc(), operatorMnc())

internal fun CellTower.operatorName(): String = CarrierNames.of(operatorMcc(), operatorMnc())

internal fun LocationHooker.registeredCellCodes(config: SpoofConfig): Pair<Int, Int>? {
    val cell = registeredCell(config.environment.cells) ?: return null
    val cid = if (normalizeCellType(cell.type) == "NR") -1 else cellIdentityCode(cell).toInt()
    return cellAreaCode(cell, 10000) to cid
}

internal fun firstPositive(vararg values: Int, default: Int): Int =
    values.firstOrNull { it > 0 } ?: default

internal fun LocationHooker.signalDbm(cell: CellTower, index: Int): Int =
    cell.dbm.takeIf { it in -140..-40 } ?: (-70 - index * 3).coerceAtLeast(-110)

internal fun LocationHooker.registeredCell(config: SpoofConfig?): CellTower? =
    registeredCell(config?.environment?.cells)

internal fun LocationHooker.isTelephonyCallbackListener(
    classLoader: ClassLoader,
    callback: Any,
    listenerName: String,
): Boolean {
    return LocationHooker.hasTypeByName(
        callback.javaClass,
        "android.telephony.TelephonyCallback\$$listenerName",
    )
}
