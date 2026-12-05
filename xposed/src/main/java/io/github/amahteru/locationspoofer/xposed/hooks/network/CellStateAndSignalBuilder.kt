package io.github.amahteru.locationspoofer.xposed.hooks.network

import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.xposed.LocationHooker
import io.github.amahteru.locationspoofer.xposed.utils.XposedBridge
import io.github.amahteru.locationspoofer.xposed.utils.XposedHelpers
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

        runCatching { XposedHelpers.callMethod(state, "setState", 0) }
        runCatching { XposedHelpers.callMethod(state, "setVoiceRegState", 0) }
        runCatching { XposedHelpers.callMethod(state, "setDataRegState", 0) }
        try {
            XposedHelpers.callMethod(
                state,
                "setOperatorName",
                operatorName,
                operatorName,
                operator,
            )
        } catch (_: Throwable) {}
        runCatching { XposedHelpers.setIntField(state, "mVoiceRegState", 0) }
        runCatching { XposedHelpers.setIntField(state, "mDataRegState", 0) }
        runCatching { XposedHelpers.setObjectField(state, "mVoiceOperatorAlphaLong", operatorName) }
        runCatching {
            XposedHelpers.setObjectField(state, "mVoiceOperatorAlphaShort", operatorName)
        }
        runCatching { XposedHelpers.setObjectField(state, "mVoiceOperatorNumeric", operator) }
        runCatching { XposedHelpers.setObjectField(state, "mDataOperatorAlphaLong", operatorName) }
        runCatching { XposedHelpers.setObjectField(state, "mDataOperatorAlphaShort", operatorName) }
        runCatching { XposedHelpers.setObjectField(state, "mDataOperatorNumeric", operator) }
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
        runCatching { XposedHelpers.setIntField(lteSignal, "mRsrp", dbm) }
        runCatching { XposedHelpers.setIntField(lteSignal, "mRsrq", -10) }
        runCatching { XposedHelpers.setIntField(lteSignal, "mRssnr", 300) }
        runCatching { XposedHelpers.setIntField(lteSignal, "mSignalStrength", dbm + 113) }
        runCatching { XposedHelpers.setObjectField(signalStrength, "mLte", lteSignal) }
        try {
            XposedHelpers.setObjectField(
                signalStrength,
                "mCellSignalStrengths",
                listOf(lteSignal),
            )
        } catch (_: Throwable) {}
        runCatching { XposedHelpers.setBooleanField(signalStrength, "mLteAsPrimaryInNrNsa", true) }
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
    mcc: Int,
    mccStr: String,
    mnc: Int,
    mncStr: String,
    tacOrLac: Int,
    ciOrCid: Int,
    pci: Int,
): Any {
    val ctors = clazz.declaredConstructors.onEach { it.isAccessible = true }

    fun tryNewInstance(vararg args: Any?): Any? =
        ctors
            .firstOrNull { it.parameterCount == args.size }
            ?.runCatching { newInstance(*args) }
            ?.getOrNull()

    val identity: Any? =
        when (type) {
            "LTE" -> {
                tryNewInstance(mcc, mnc, ciOrCid, pci, tacOrLac)
                    ?: tryNewInstance(ciOrCid, pci, tacOrLac, 0, 0, mccStr, mncStr, "", "")
                    ?: tryNewInstance(
                        ciOrCid,
                        pci,
                        tacOrLac,
                        0,
                        IntArray(0),
                        0,
                        mccStr,
                        mncStr,
                        "",
                        "",
                        emptyList<Any>(),
                        null,
                    )
            }

            "GSM" -> {
                tryNewInstance(mcc, mnc, tacOrLac, ciOrCid)
                    ?: tryNewInstance(mcc, mnc, tacOrLac, ciOrCid, 0, 0)
                    ?: tryNewInstance(tacOrLac, ciOrCid, 0, 0, mccStr, mncStr, "", "")
                    ?: tryNewInstance(
                        tacOrLac,
                        ciOrCid,
                        0,
                        0,
                        mccStr,
                        mncStr,
                        "",
                        "",
                        emptyList<Any>(),
                        null,
                    )
            }

            "WCDMA",
            "UMTS" -> {
                tryNewInstance(mcc, mnc, tacOrLac, ciOrCid, pci, 0)
                    ?: tryNewInstance(tacOrLac, ciOrCid, pci, 0, mccStr, mncStr, "", "")
                    ?: tryNewInstance(
                        tacOrLac,
                        ciOrCid,
                        pci,
                        0,
                        mccStr,
                        mncStr,
                        "",
                        "",
                        emptyList<Any>(),
                        null,
                    )
            }

            "NR" -> {
                tryNewInstance(pci, tacOrLac, 0, mccStr, mncStr, ciOrCid.toLong(), "", "")
                    ?: tryNewInstance(
                        pci,
                        tacOrLac,
                        0,
                        IntArray(0),
                        mccStr,
                        mncStr,
                        ciOrCid.toLong(),
                        "",
                        "",
                        emptyList<Any>(),
                    )
            }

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
            try {
                XposedHelpers.setObjectField(target, "mAdditionalPlmns", emptyPlmnSet)
            } catch (_: Throwable) {}
        }
        try {
            if (XposedHelpers.getObjectField(target, "mAlphaLong") == null) {
                XposedHelpers.setObjectField(target, "mAlphaLong", "")
            }
        } catch (_: Throwable) {}
        try {
            if (XposedHelpers.getObjectField(target, "mAlphaShort") == null) {
                XposedHelpers.setObjectField(target, "mAlphaShort", "")
            }
        } catch (_: Throwable) {}
    }

    if (identity != null) {
        sanitizeCellIdentity(identity)
        return identity
    }

    try {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafeField = unsafeClass.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null)
        val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
        val obj = allocate.invoke(unsafe, clazz) as Any

        val typeInt =
            when (type) {
                "GSM" -> 1
                "LTE" -> 3
                "WCDMA",
                "UMTS" -> 4
                "NR" -> 6
                else -> 3
            }
        runCatching { XposedHelpers.setIntField(obj, "mType", typeInt) }
        runCatching { XposedHelpers.setIntField(obj, "mMcc", mcc) }
        runCatching { XposedHelpers.setIntField(obj, "mMnc", mnc) }
        runCatching { XposedHelpers.setObjectField(obj, "mMccStr", mccStr) }
        runCatching { XposedHelpers.setObjectField(obj, "mMncStr", mncStr) }
        runCatching { XposedHelpers.setObjectField(obj, "mAlphaLong", "") }
        runCatching { XposedHelpers.setObjectField(obj, "mAlphaShort", "") }

        when (type) {
            "LTE" -> {
                runCatching { XposedHelpers.setIntField(obj, "mCi", ciOrCid) }
                runCatching { XposedHelpers.setIntField(obj, "mTac", tacOrLac) }
                runCatching { XposedHelpers.setIntField(obj, "mPci", pci) }
                try {
                    XposedHelpers.setObjectField(obj, "mBands", IntArray(0))
                } catch (_: Throwable) {}
            }

            "GSM" -> {
                runCatching { XposedHelpers.setIntField(obj, "mLac", tacOrLac) }
                try {
                    XposedHelpers.setIntField(obj, "mCid", ciOrCid)
                } catch (_: Throwable) {}
            }

            "WCDMA",
            "UMTS" -> {
                runCatching { XposedHelpers.setIntField(obj, "mLac", tacOrLac) }
                runCatching { XposedHelpers.setIntField(obj, "mCid", ciOrCid) }
                try {
                    XposedHelpers.setIntField(obj, "mPsc", pci)
                } catch (_: Throwable) {}
            }

            "NR" -> {
                runCatching { XposedHelpers.setIntField(obj, "mTac", tacOrLac) }
                runCatching { XposedHelpers.setLongField(obj, "mNci", ciOrCid.toLong()) }
                runCatching { XposedHelpers.setIntField(obj, "mPci", pci) }
                try {
                    XposedHelpers.setObjectField(obj, "mBands", IntArray(0))
                } catch (_: Throwable) {}
            }
        }
        XposedBridge.log(
            "[LocationSpoofer][CellMock] Unsafe.allocateInstance succeeded for $type: CI=$ciOrCid, TAC=$tacOrLac"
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
    runCatching { XposedHelpers.setIntField(fallbackObj, "mMcc", mcc) }
    runCatching { XposedHelpers.setIntField(fallbackObj, "mMnc", mnc) }
    runCatching { XposedHelpers.setObjectField(fallbackObj, "mMccStr", mccStr) }
    runCatching { XposedHelpers.setObjectField(fallbackObj, "mMncStr", mncStr) }
    when (type) {
        "LTE" -> {
            runCatching { XposedHelpers.setIntField(fallbackObj, "mCi", ciOrCid) }
            runCatching { XposedHelpers.setIntField(fallbackObj, "mTac", tacOrLac) }
            try {
                XposedHelpers.setIntField(fallbackObj, "mPci", pci)
            } catch (_: Throwable) {}
        }

        "GSM" -> {
            runCatching { XposedHelpers.setIntField(fallbackObj, "mLac", tacOrLac) }
            try {
                XposedHelpers.setIntField(fallbackObj, "mCid", ciOrCid)
            } catch (_: Throwable) {}
        }

        "WCDMA",
        "UMTS" -> {
            runCatching { XposedHelpers.setIntField(fallbackObj, "mLac", tacOrLac) }
            runCatching { XposedHelpers.setIntField(fallbackObj, "mCid", ciOrCid) }
            try {
                XposedHelpers.setIntField(fallbackObj, "mPsc", pci)
            } catch (_: Throwable) {}
        }

        "NR" -> {
            runCatching { XposedHelpers.setIntField(fallbackObj, "mTac", tacOrLac) }
            runCatching { XposedHelpers.setLongField(fallbackObj, "mNci", ciOrCid.toLong()) }
            try {
                XposedHelpers.setIntField(fallbackObj, "mPci", pci)
            } catch (_: Throwable) {}
        }
    }
    XposedBridge.log("[LocationSpoofer][CellMock] MinCtor fallback used for $type identity")
    sanitizeCellIdentity(fallbackObj)
    return fallbackObj
}
