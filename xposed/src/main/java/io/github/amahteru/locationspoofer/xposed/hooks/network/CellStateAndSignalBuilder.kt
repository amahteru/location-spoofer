package io.github.amahteru.locationspoofer.xposed.hooks.network

import android.telephony.CellInfo
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
import io.github.amahteru.locationspoofer.xposed.utils.attempt
import java.util.*

internal fun LocationHooker.buildFakeServiceState(
    classLoader: ClassLoader,
    cellArray: List<CellTower>?,
): Any? {
    XposedBridge.logOpenCellIdEvery(
        "buildFakeServiceState:called:${cellArray?.size ?: 0}",
        "buildFakeServiceState called cellJsonCount=${cellArray?.size ?: 0}",
    )
    val cell = registeredCell(cellArray) ?: return null
    return try {
        val clazz = XposedHelpers.findClass("android.telephony.ServiceState", classLoader)
        val state = XposedHelpers.newInstance(clazz)
        val operator = cell.operatorNumeric()
        val operatorName = cell.operatorName()

        attempt { XposedHelpers.callMethod(state, "setState", 0) }
        attempt { XposedHelpers.callMethod(state, "setVoiceRegState", 0) }
        attempt { XposedHelpers.callMethod(state, "setDataRegState", 0) }
        attempt {
            XposedHelpers.callMethod(
                state,
                "setOperatorName",
                operatorName,
                operatorName,
                operator,
            )
        }
        attempt { XposedHelpers.setIntField(state, "mVoiceRegState", 0) }
        attempt { XposedHelpers.setIntField(state, "mDataRegState", 0) }
        XposedBridge.logOpenCellIdEvery(
            "buildFakeServiceState:success:$operator:$operatorName",
            "buildFakeServiceState success operator=$operator operatorName=$operatorName",
        )
        state
    } catch (e: Throwable) {
        XposedBridge.logOpenCellId("buildFakeServiceState failed", e)
        null
    }
}

internal fun LocationHooker.buildFakeSignalStrength(
    classLoader: ClassLoader,
    config: SpoofConfig?,
): Any? {
    val cellCount = config?.environment?.cells?.size ?: 0
    XposedBridge.logOpenCellIdEvery(
        "buildFakeSignalStrength:called:$cellCount",
        "buildFakeSignalStrength called cellJsonCount=$cellCount",
    )
    return try {
        val clazz = XposedHelpers.findClass("android.telephony.SignalStrength", classLoader)
        val signalStrength = XposedHelpers.newInstance(clazz)
        val dbm = registeredCell(config)?.let { signalDbm(it, 0) } ?: -70
        val lteSignalClass =
            XposedHelpers.findClass("android.telephony.CellSignalStrengthLte", classLoader)
        val lteSignal = XposedHelpers.newInstance(lteSignalClass)
        attempt { XposedHelpers.setIntField(lteSignal, "mRsrp", dbm) }
        attempt { XposedHelpers.setIntField(lteSignal, "mRsrq", -10) }
        attempt { XposedHelpers.setIntField(lteSignal, "mRssnr", 300) }
        attempt { XposedHelpers.setIntField(lteSignal, "mSignalStrength", dbm + 113) }
        attempt { XposedHelpers.setObjectField(signalStrength, "mLte", lteSignal) }
        attempt {
            XposedHelpers.setObjectField(
                signalStrength,
                "mCellSignalStrengths",
                listOf(lteSignal),
            )
        }
        attempt { XposedHelpers.setBooleanField(signalStrength, "mLteAsPrimaryInNrNsa", true) }
        XposedBridge.logOpenCellIdEvery(
            "buildFakeSignalStrength:success:$dbm",
            "buildFakeSignalStrength success dbm=$dbm",
        )
        signalStrength
    } catch (e: Throwable) {
        XposedBridge.logOpenCellId("buildFakeSignalStrength failed", e)
        null
    }
}

internal fun LocationHooker.constructCellIdentityByType(
    type: String,
    clazz: Class<*>,
    mccStr: String?,
    mncStr: String?,
    tacOrLac: Int,
    cellId: Long,
    pci: Int,
): Any {
    val ciOrCid = cellId.toInt()
    val ctors = clazz.declaredConstructors.onEach { it.isAccessible = true }

    fun tryNewInstance(vararg args: Any?): Any? =
        ctors
            .firstOrNull { it.parameterCount == args.size }
            ?.runCatching { newInstance(*args) }
            ?.getOrNull()

    val unknown = CellInfo.UNAVAILABLE
    val noPlmns = emptyList<String>()
    val identity: Any? =
        when (type) {
            "LTE" ->
                tryNewInstance(
                    ciOrCid,
                    pci,
                    tacOrLac,
                    unknown,
                    IntArray(0),
                    unknown,
                    mccStr,
                    mncStr,
                    "",
                    "",
                    noPlmns,
                    null,
                )

            "GSM" ->
                tryNewInstance(tacOrLac, ciOrCid, unknown, unknown, mccStr, mncStr, "", "", noPlmns)

            "WCDMA",
            "UMTS" ->
                tryNewInstance(
                    tacOrLac,
                    ciOrCid,
                    pci,
                    unknown,
                    mccStr,
                    mncStr,
                    "",
                    "",
                    noPlmns,
                    null,
                )

            "NR" ->
                tryNewInstance(
                    pci,
                    tacOrLac,
                    unknown,
                    IntArray(0),
                    mccStr,
                    mncStr,
                    cellId,
                    "",
                    "",
                    noPlmns,
                )

            else -> null
        }

    val arraySetClass = XposedHelpers.findClassIfExists("android.util.ArraySet", clazz.classLoader)
    val emptyPlmnSet: Any =
        if (arraySetClass != null) {
            try {
                XposedHelpers.newInstance(arraySetClass)
            } catch (_: Throwable) {
                Collections.emptySet<String>()
            }
        } else {
            Collections.emptySet<String>()
        }

    fun sanitizeCellIdentity(target: Any) {
        try {
            val plmns = XposedHelpers.getObjectField(target, "mAdditionalPlmns")
            if (plmns == null) {
                XposedHelpers.setObjectField(target, "mAdditionalPlmns", emptyPlmnSet)
            }
        } catch (_: Throwable) {
            attempt { XposedHelpers.setObjectField(target, "mAdditionalPlmns", emptyPlmnSet) }
        }
        attempt {
            if (XposedHelpers.getObjectField(target, "mAlphaLong") == null) {
                XposedHelpers.setObjectField(target, "mAlphaLong", "")
            }
        }
        attempt {
            if (XposedHelpers.getObjectField(target, "mAlphaShort") == null) {
                XposedHelpers.setObjectField(target, "mAlphaShort", "")
            }
        }
    }

    if (identity != null) {
        sanitizeCellIdentity(identity)
        return identity
    }

    try {
        val obj = XposedHelpers.allocateInstance(clazz)

        val typeInt =
            when (type) {
                "GSM" -> 1
                "LTE" -> 3
                "WCDMA",
                "UMTS" -> 4
                "NR" -> 6
                else -> 3
            }
        attempt { XposedHelpers.setIntField(obj, "mType", typeInt) }
        attempt { XposedHelpers.setObjectField(obj, "mMccStr", mccStr) }
        attempt { XposedHelpers.setObjectField(obj, "mMncStr", mncStr) }
        attempt { XposedHelpers.setObjectField(obj, "mAlphaLong", "") }
        attempt { XposedHelpers.setObjectField(obj, "mAlphaShort", "") }

        when (type) {
            "LTE" -> {
                attempt { XposedHelpers.setIntField(obj, "mCi", ciOrCid) }
                attempt { XposedHelpers.setIntField(obj, "mTac", tacOrLac) }
                attempt { XposedHelpers.setIntField(obj, "mPci", pci) }
                attempt { XposedHelpers.setObjectField(obj, "mBands", IntArray(0)) }
            }

            "GSM" -> {
                attempt { XposedHelpers.setIntField(obj, "mLac", tacOrLac) }
                attempt { XposedHelpers.setIntField(obj, "mCid", ciOrCid) }
            }

            "WCDMA",
            "UMTS" -> {
                attempt { XposedHelpers.setIntField(obj, "mLac", tacOrLac) }
                attempt { XposedHelpers.setIntField(obj, "mCid", ciOrCid) }
                attempt { XposedHelpers.setIntField(obj, "mPsc", pci) }
            }

            "NR" -> {
                attempt { XposedHelpers.setIntField(obj, "mTac", tacOrLac) }
                attempt { XposedHelpers.setLongField(obj, "mNci", cellId) }
                attempt { XposedHelpers.setIntField(obj, "mPci", pci) }
                attempt { XposedHelpers.setObjectField(obj, "mBands", IntArray(0)) }
            }
        }
        XposedBridge.log(
            "[LocationSpoofer][CellMock] Unsafe.allocateInstance succeeded for $type: CI=$cellId, TAC=$tacOrLac"
        )
        sanitizeCellIdentity(obj)
        return obj
    } catch (e: Throwable) {
        XposedBridge.log("[LocationSpoofer][CellMock] Unsafe failed for $type: $e")
    }

    val minCtor =
        ctors.minByOrNull { it.parameterCount }
            ?: throw IllegalStateException("No constructors for ${clazz.name}")
    val safeArgs =
        minCtor.parameterTypes
            .map { t ->
                when {
                    t == Int::class.javaPrimitiveType -> 0
                    t == Long::class.javaPrimitiveType -> 0L
                    t == Boolean::class.javaPrimitiveType -> false
                    t == Float::class.javaPrimitiveType -> 0f
                    t == Double::class.javaPrimitiveType -> 0.0
                    t == IntArray::class.java -> IntArray(0)
                    t == Collection::class.java || t.isAssignableFrom(ArrayList::class.java) ->
                        emptyList<Any>()
                    else -> null
                }
            }
            .toTypedArray()
    val fallbackObj =
        try {
            minCtor.newInstance(*safeArgs)
        } catch (e: Throwable) {
            throw IllegalStateException("Cannot construct ${clazz.name}: $e")
        }
    attempt { XposedHelpers.setObjectField(fallbackObj, "mMccStr", mccStr) }
    attempt { XposedHelpers.setObjectField(fallbackObj, "mMncStr", mncStr) }
    when (type) {
        "LTE" -> {
            attempt { XposedHelpers.setIntField(fallbackObj, "mCi", ciOrCid) }
            attempt { XposedHelpers.setIntField(fallbackObj, "mTac", tacOrLac) }
            attempt { XposedHelpers.setIntField(fallbackObj, "mPci", pci) }
        }

        "GSM" -> {
            attempt { XposedHelpers.setIntField(fallbackObj, "mLac", tacOrLac) }
            attempt { XposedHelpers.setIntField(fallbackObj, "mCid", ciOrCid) }
        }

        "WCDMA",
        "UMTS" -> {
            attempt { XposedHelpers.setIntField(fallbackObj, "mLac", tacOrLac) }
            attempt { XposedHelpers.setIntField(fallbackObj, "mCid", ciOrCid) }
            attempt { XposedHelpers.setIntField(fallbackObj, "mPsc", pci) }
        }

        "NR" -> {
            attempt { XposedHelpers.setIntField(fallbackObj, "mTac", tacOrLac) }
            attempt { XposedHelpers.setLongField(fallbackObj, "mNci", cellId) }
            attempt { XposedHelpers.setIntField(fallbackObj, "mPci", pci) }
        }
    }
    XposedBridge.log("[LocationSpoofer][CellMock] MinCtor fallback used for $type identity")
    sanitizeCellIdentity(fallbackObj)
    return fallbackObj
}
