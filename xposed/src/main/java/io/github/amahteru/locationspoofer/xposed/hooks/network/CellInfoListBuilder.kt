package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.os.SystemClock
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.CarrierNames
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.amahteru.locationspoofer.xposed.utils.attempt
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

                val operator = obj.operatorNumeric()
                val tacOrLac = cellAreaCode(obj, 10000)
                val cellId = cellIdentityCode(obj)
                val (code, otherCode) =
                    if (type == "WCDMA") obj.psc to obj.pci else obj.pci to obj.psc
                val pci = firstPositive(code, otherCode, default = (cellId % 504).toInt())
                val dbm = signalDbm(obj, i)
                if (firstSummary == null) {
                    firstSummary =
                        "$type/$operator area=$tacOrLac identity=$cellId dbm=$dbm registered=$isRegistered"
                }
                if (LocationHooker.VERBOSE_CELL_BUILD_LOGS) {
                    XposedBridge.logOpenCellId(
                        "buildFakeCellInfoList source[$i] type=$type registered=$isRegistered operator=$operator area=$tacOrLac identity=$cellId pci=$pci dbm=$dbm"
                    )
                }

                val kind =
                    when (type) {
                        "GSM" -> "Gsm"
                        "WCDMA",
                        "UMTS" -> "Wcdma"
                        "NR" -> "Nr"
                        else -> "Lte"
                    }
                val cellInfoClass = cellClass("CellInfo", kind, classLoader)
                val cellInfo = XposedHelpers.newInstance(cellInfoClass)

                val connectionStatus = if (isRegistered) 1 else 0
                attempt { XposedHelpers.setBooleanField(cellInfo, "mRegistered", isRegistered) }
                attempt {
                    XposedHelpers.setIntField(
                        cellInfo,
                        "mCellConnectionStatus",
                        connectionStatus,
                    )
                }
                attempt {
                    if (isRegistered) XposedHelpers.callMethod(cellInfo, "setRegistered", true)
                }

                attempt {
                    XposedHelpers.setLongField(
                        cellInfo,
                        "mTimeStamp",
                        SystemClock.elapsedRealtimeNanos(),
                    )
                }

                val cellIdentityClass = cellClass("CellIdentity", kind, classLoader)
                val cellIdentity =
                    constructCellIdentityByType(
                        type,
                        cellIdentityClass,
                        obj.mccString(),
                        obj.mncString(),
                        tacOrLac,
                        cellId,
                        pci,
                    )
                if (LocationHooker.VERBOSE_CELL_BUILD_LOGS) {
                    XposedBridge.logOpenCellId(
                        "Built $type identity: operator=$operator TAC/LAC=$tacOrLac CI/CID=$cellId PCI=$pci -> ${cellIdentity.javaClass.simpleName}"
                    )
                }

                attempt {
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
                }

                attempt {
                    XposedHelpers.setObjectField(cellInfo, "mCellIdentity$kind", cellIdentity)
                }
                attempt { XposedHelpers.setObjectField(cellInfo, "mCellIdentity", cellIdentity) }

                val cssClass = cellClass("CellSignalStrength", kind, classLoader)
                val css = XposedHelpers.newInstance(cssClass)

                when (type) {
                    "GSM" -> {
                        attempt { XposedHelpers.setIntField(css, "mRssi", dbm) }
                        attempt { XposedHelpers.setIntField(css, "mSignalStrength", dbm) }
                    }

                    "WCDMA",
                    "UMTS" -> {
                        attempt { XposedHelpers.setIntField(css, "mRscp", dbm) }
                        attempt { XposedHelpers.setIntField(css, "mSignalStrength", dbm) }
                    }

                    "NR" -> {
                        attempt { XposedHelpers.setIntField(css, "mCsiRsrp", dbm) }
                        attempt { XposedHelpers.setIntField(css, "mCsiRsrq", -10) }
                        attempt { XposedHelpers.setIntField(css, "mCsiSinr", 15) }
                        attempt { XposedHelpers.setIntField(css, "mSsRsrp", dbm) }
                        attempt { XposedHelpers.setIntField(css, "mSsRsrq", -10) }
                        attempt { XposedHelpers.setIntField(css, "mSsSinr", 15) }
                    }

                    else -> {
                        attempt { XposedHelpers.setIntField(css, "mRsrp", dbm) }
                        attempt { XposedHelpers.setIntField(css, "mRsrq", -10) }
                        attempt { XposedHelpers.setIntField(css, "mRssnr", 300) }
                        attempt { XposedHelpers.setIntField(css, "mSignalStrength", dbm + 113) }
                    }
                }

                attempt { XposedHelpers.setObjectField(cellInfo, "mCellSignalStrength$kind", css) }
                attempt { XposedHelpers.setObjectField(cellInfo, "mCellSignalStrength", css) }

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

private fun cellClass(prefix: String, kind: String, classLoader: ClassLoader): Class<*> =
    XposedHelpers.findClassIfExists("android.telephony.$prefix$kind", classLoader)
        ?: XposedHelpers.findClass("android.telephony.${prefix}Lte", classLoader)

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

private fun CellTower.mccString(): String? =
    if (mcc > 0) String.format(Locale.US, "%03d", mcc) else null

private fun CellTower.mncString(): String? =
    if (mcc > 0) String.format(Locale.US, "%02d", mnc.coerceAtLeast(0)) else null

internal fun CellTower.operatorNumeric(): String = mccString().orEmpty() + mncString().orEmpty()

internal fun CellTower.operatorName(): String = CarrierNames.of(mcc, mnc.coerceAtLeast(0))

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
