package io.github.amahteru.locationspoofer.utils

import android.util.Log
import io.github.amahteru.locationspoofer.data.model.RootSetupTestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RootManager {

    companion object {
        private const val TAG = "LocationSpoofer"
        private const val ROOT_IMPLEMENTATION_PROBE =
            "if [ -d /data/adb/ap ]; then echo APatch; elif [ -d /data/adb/ksu ]; then echo KernelSU; " +
                "elif [ -d /data/adb/magisk ]; then echo Magisk; else echo unknown; fi"
    }

    suspend fun checkRootAccess(): Boolean =
        withContext(Dispatchers.IO) {
            val hasRoot = executeCommand("id").contains("uid=0(root)")
            if (hasRoot) applyRootBackgroundExemptions()
            hasRoot
        }

    suspend fun applyRootBackgroundExemptions(
        packageName: String = "io.github.amahteru.locationspoofer"
    ): Boolean =
        withContext(Dispatchers.IO) {
            val cmds =
                """
                dumpsys deviceidle whitelist +$packageName 2>/dev/null || true
                cmd appops set $packageName RUN_IN_BACKGROUND allow 2>/dev/null || true
                cmd appops set $packageName RUN_ANY_IN_BACKGROUND allow 2>/dev/null || true
                cmd appops set $packageName WAKE_LOCK allow 2>/dev/null || true
                cmd appops set $packageName AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore 2>/dev/null || true
                am set-standby-bucket $packageName active 2>/dev/null || true
            """
                    .trimIndent()
            executeCommand(cmds) != "ERROR"
        }

    suspend fun testRootSetup(): RootSetupTestResult =
        withContext(Dispatchers.IO) {
            val idOutput = executeCommand("id")
            val service = XposedModuleStatus.mService
            var accessible = false
            var published = false
            var detail = "Framework disconnected"
            if (service != null) {
                try {
                    val snapshot =
                        service
                            .getRemotePreferences(FrameworkConfigChannel.GROUP)
                            .getString(FrameworkConfigChannel.SNAPSHOT_KEY, null)
                    accessible = true
                    published = snapshot != null
                    detail =
                        if (published)
                            "Configuration published; check Hook status for receiver confirmation"
                        else "Framework ready; no configuration published yet"
                } catch (error: Exception) {
                    detail = "${error.javaClass.simpleName}: ${error.message}"
                }
            }
            RootSetupTestResult(
                hasRoot = idOutput.contains("uid=0(root)"),
                idOutput = idOutput,
                rootImplementation = executeCommand(ROOT_IMPLEMENTATION_PROBE).trim(),
                frameworkConnected = service != null,
                remoteConfigAccessible = accessible,
                configPublished = published,
                frameworkDetail = detail,
            )
        }

    suspend fun forceStopApps(packages: List<String>): List<Pair<String, Boolean>> =
        withContext(Dispatchers.IO) {
            packages.map { pkg -> pkg to (executeCommand("am force-stop $pkg") != "ERROR") }
        }

    suspend fun clearMockLocationApp(): Boolean =
        withContext(Dispatchers.IO) {
            val result =
                executeCommand(
                    "appops set io.github.amahteru.locationspoofer android:mock_location default"
                )
            result != "ERROR"
        }

    fun executeCommand(command: String): String {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            try {
                process.outputStream.close()
                val output =
                    process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val exitCode = process.waitFor()
                if (exitCode == 0) output.ifEmpty { "SUCCESS" }
                else {
                    Log.e(TAG, "Root command failed ($exitCode): ${output.take(2000)}")
                    "ERROR"
                }
            } finally {
                process.destroy()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Root command failed", e)
            "ERROR"
        }
    }
}
