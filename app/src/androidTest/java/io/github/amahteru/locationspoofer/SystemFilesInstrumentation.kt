package io.github.amahteru.locationspoofer

import android.app.Instrumentation
import android.os.Bundle
import android.os.ParcelFileDescriptor
import io.github.amahteru.locationspoofer.model.ConfigEnvelope
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.FrameworkConfigChannel
import io.github.amahteru.locationspoofer.utils.XposedModuleStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class SystemFilesInstrumentation : Instrumentation() {
    private var environmentRefresh = false
    private var moduleRuntime = false

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        environmentRefresh = arguments?.getString("check") == "environment-refresh"
        moduleRuntime = arguments?.getString("check") == "module-runtime"
        start()
    }

    override fun onStart() {
        if (moduleRuntime) {
            val output = verifyModuleRuntime()
            finish(if (output.getString("result") == "PASS") -1 else 0, output)
            return
        }
        if (environmentRefresh) {
            val output = verifyEnvironmentRefresh()
            finish(if (output.getString("result")?.startsWith("PASS") == true) -1 else 0, output)
            return
        }
        val output = Bundle()
        try {
            val service = runBlocking {
                repeat(150) {
                    XposedModuleStatus.mService?.let {
                        return@runBlocking it
                    }
                    delay(100)
                }
                error("Framework did not connect; enable the module and restart the device")
            }
            val text =
                service
                    .getRemotePreferences(FrameworkConfigChannel.GROUP)
                    .getString(FrameworkConfigChannel.SNAPSHOT_KEY, null)
                    ?: error("No framework configuration; start a simulation first")
            val envelope = Json.decodeFromString<ConfigEnvelope>(text)
            check(envelope.version == FrameworkConfigChannel.VERSION)
            val file = envelope.file
            val payload =
                if (file == null) checkNotNull(envelope.payload)
                else {
                    check(FrameworkConfigChannel.isConfigFile(file))
                    ParcelFileDescriptor.AutoCloseInputStream(service.openRemoteFile(file))
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                }
            Json.decodeFromString<SpoofConfig>(payload)
            output.putString("transport", if (file == null) "remote-preferences" else "remote-file")
            output.putString("result", "PASS")
            finish(-1, output)
        } catch (error: Throwable) {
            output.putString("result", "FAIL: ${error.stackTraceToString()}")
            finish(0, output)
        }
    }
}
