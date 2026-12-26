package io.github.amahteru.locationspoofer.xposed.utils

import android.util.Log
import io.github.amahteru.locationspoofer.xposed.BuildConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.*
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

inline fun attempt(block: () -> Unit) {
    try {
        block()
    } catch (error: Throwable) {
        XposedBridge.logOpenCellIdEvery("${error.cause ?: error}", "skipped")
    }
}

object XposedHelpers {
    lateinit var module: XposedModule

    fun isModuleInitialized(): Boolean = ::module.isInitialized

    private data class MethodKey(
        val clazz: Class<*>,
        val name: String,
        val isStatic: Boolean,
        val argTypes: List<Class<*>?>,
    )

    private val fieldCache = ConcurrentHashMap<Pair<Class<*>, String>, Optional<Field>>()
    private val methodCache = ConcurrentHashMap<MethodKey, Optional<Method>>()

    private fun hierarchy(clazz: Class<*>): Sequence<Class<*>> =
        generateSequence(clazz) { it.superclass }

    fun findClass(className: String, classLoader: ClassLoader?): Class<*> {
        return Class.forName(className, false, classLoader ?: ClassLoader.getSystemClassLoader())
    }

    fun findClassIfExists(className: String, classLoader: ClassLoader?): Class<*>? {
        return try {
            findClass(className, classLoader)
        } catch (e: Throwable) {
            null
        }
    }

    private fun findField(clazz: Class<*>, fieldName: String): Field =
        fieldCache
            .getOrPut(clazz to fieldName) {
                val field =
                    hierarchy(clazz).firstNotNullOfOrNull {
                        runCatching { it.getDeclaredField(fieldName) }.getOrNull()
                    }
                Optional.ofNullable(field?.apply { isAccessible = true })
            }
            .orElseThrow { NoSuchFieldException(fieldName) }

    fun getObjectField(obj: Any, fieldName: String): Any? {
        return findField(obj.javaClass, fieldName).get(obj)
    }

    fun setObjectField(obj: Any, fieldName: String, value: Any?) {
        findField(obj.javaClass, fieldName).set(obj, value)
    }

    fun setIntField(obj: Any, fieldName: String, value: Int) {
        findField(obj.javaClass, fieldName).setInt(obj, value)
    }

    fun setDoubleField(obj: Any, fieldName: String, value: Double) {
        findField(obj.javaClass, fieldName).setDouble(obj, value)
    }

    fun setBooleanField(obj: Any, fieldName: String, value: Boolean) {
        findField(obj.javaClass, fieldName).setBoolean(obj, value)
    }

    fun setLongField(obj: Any, fieldName: String, value: Long) {
        findField(obj.javaClass, fieldName).setLong(obj, value)
    }

    private fun accepts(type: Class<*>, arg: Any?): Boolean =
        if (arg == null) !type.isPrimitive else type.kotlin.javaObjectType.isInstance(arg)

    private fun invokeMethod(
        clazz: Class<*>,
        target: Any?,
        methodName: String,
        args: Array<out Any?>,
    ): Any? =
        methodCache
            .getOrPut(MethodKey(clazz, methodName, target == null, args.map { it?.javaClass })) {
                val candidates =
                    hierarchy(clazz)
                        .flatMap { it.declaredMethods.asSequence() }
                        .filter {
                            it.name == methodName &&
                                it.parameterCount == args.size &&
                                (target != null || Modifier.isStatic(it.modifiers))
                        }
                        .toList()
                val method =
                    candidates.firstOrNull { method ->
                        method.parameterTypes.indices.all {
                            accepts(method.parameterTypes[it], args[it])
                        }
                    } ?: candidates.firstOrNull()
                Optional.ofNullable(method?.apply { isAccessible = true })
            }
            .orElseThrow { NoSuchMethodException(methodName) }
            .invoke(target, *args)

    fun callMethod(obj: Any, methodName: String, vararg args: Any?): Any? =
        invokeMethod(obj.javaClass, obj, methodName, args)

    fun callStaticMethod(clazz: Class<*>, methodName: String, vararg args: Any?): Any? =
        invokeMethod(clazz, null, methodName, args)

    fun findMethodExact(
        clazz: Class<*>,
        methodName: String,
        vararg parameterTypes: Class<*>,
    ): Method {
        var c: Class<*>? = clazz
        while (c != null) {
            try {
                val m = c.getDeclaredMethod(methodName, *parameterTypes)
                m.isAccessible = true
                return m
            } catch (e: NoSuchMethodException) {
                c = c.superclass
            }
        }
        throw NoSuchMethodException(methodName)
    }

    fun newInstance(clazz: Class<*>, vararg args: Any?): Any {
        for (c in clazz.declaredConstructors) {
            if (c.parameterCount == args.size) {
                c.isAccessible = true
                return c.newInstance(*args)
            }
        }
        throw NoSuchMethodException("Constructor for " + clazz.name + " not found")
    }

    fun allocateInstance(clazz: Class<*>): Any {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafeField = unsafeClass.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null)
        return unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, clazz)!!
    }

    inline fun hookMethod(
        className: String,
        classLoader: ClassLoader?,
        methodName: String,
        vararg paramTypes: Any,
        crossinline interceptor: (XposedInterface.Chain, Executable) -> Any?,
    ) {
        try {
            val clazz = findClass(className, classLoader)
            val paramTypesClass =
                paramTypes
                    .map {
                        when (it) {
                            is Class<*> -> it
                            is String -> findClass(it, clazz.classLoader)
                            else -> throw IllegalArgumentException("Invalid argument type")
                        }
                    }
                    .toTypedArray()

            val method = findMethodExact(clazz, methodName, *paramTypesClass)
            hookExecutable(method, interceptor)
        } catch (_: Throwable) {}
    }

    inline fun hookExecutable(
        executable: Executable,
        crossinline interceptor: (XposedInterface.Chain, Executable) -> Any?,
    ) {
        module
            .hook(executable)
            .intercept(
                object : XposedInterface.Hooker {
                    override fun intercept(chain: XposedInterface.Chain): Any? {
                        return interceptor(chain, executable)
                    }
                }
            )
    }

    inline fun hookAllMethods(
        clazz: Class<*>,
        methodName: String,
        crossinline interceptor: (XposedInterface.Chain, Executable) -> Any?,
    ) {
        for (method in clazz.declaredMethods) {
            if (method.name == methodName && !Modifier.isAbstract(method.modifiers)) {
                try {
                    hookExecutable(method, interceptor)
                } catch (e: Throwable) {
                    XposedBridge.log("[LocationSpoofer] hook ${clazz.name}#$methodName failed: $e")
                }
            }
        }
    }

    inline fun hookAllConstructors(
        clazz: Class<*>,
        crossinline interceptor: (XposedInterface.Chain, Executable) -> Any?,
    ) {
        for (constructor in clazz.declaredConstructors) {
            try {
                hookExecutable(constructor, interceptor)
            } catch (_: Throwable) {}
        }
    }
}

object XposedBridge {
    private val openCellLogLastTimes = ConcurrentHashMap<String, Long>()

    private val loggingEnabled = BuildConfig.DEBUG

    private fun logcat(priority: Int, msg: String, t: Throwable? = null) {
        try {
            if (t != null)
                Log.println(priority, "LocationSpoofer", msg + "\n" + Log.getStackTraceString(t))
            else Log.println(priority, "LocationSpoofer", msg)
        } catch (_: Throwable) {}
    }

    fun log(msg: String) {
        if (!loggingEnabled) return
        logcat(Log.INFO, msg)
        try {
            if (XposedHelpers.isModuleInitialized()) {
                XposedHelpers.module.log(Log.INFO, "LocationSpoofer", msg)
            }
        } catch (_: Throwable) {}
    }

    fun logOpenCellId(msg: String) {
        log(msg)
    }

    fun logOpenCellId(msg: String, t: Throwable) {
        if (!loggingEnabled) return
        logcat(Log.ERROR, msg, t)
    }

    fun logOpenCellIdEvery(key: String, msg: String, intervalMs: Long = 5_000L) {
        if (!loggingEnabled) return
        val now = System.currentTimeMillis()
        val last = openCellLogLastTimes[key] ?: 0L
        if (now - last > intervalMs) {
            openCellLogLastTimes[key] = now
            logcat(Log.INFO, "[$key] $msg")
        }
    }

    fun log(t: Throwable) {
        if (!loggingEnabled) return
        logcat(Log.ERROR, "Exception", t)
        try {
            if (XposedHelpers.isModuleInitialized()) {
                XposedHelpers.module.log(Log.ERROR, "LocationSpoofer", t.message ?: "Exception", t)
            }
        } catch (_: Throwable) {}
    }
}
