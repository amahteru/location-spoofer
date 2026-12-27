package io.github.amahteru.locationspoofer.utils

import android.util.Log
import io.github.amahteru.locationspoofer.data.model.RootSetupTestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RootManager {

    companion object {
        private const val TAG = "LocationSpoofer"
        private const val PACKAGE = "io.github.amahteru.locationspoofer"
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

    private fun applyRootBackgroundExemptions() {
        executeCommand(
            """
            dumpsys deviceidle whitelist +$PACKAGE 2>/dev/null || true
            cmd appops set $PACKAGE RUN_IN_BACKGROUND allow 2>/dev/null || true
            cmd appops set $PACKAGE RUN_ANY_IN_BACKGROUND allow 2>/dev/null || true
            cmd appops set $PACKAGE WAKE_LOCK allow 2>/dev/null || true
            cmd appops set $PACKAGE AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore 2>/dev/null || true
            am set-standby-bucket $PACKAGE active 2>/dev/null || true
            """
                .trimIndent()
        )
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

    suspend fun forceStopApps(packages: List<String>) {
        withContext(Dispatchers.IO) { packages.forEach { executeCommand("am force-stop $it") } }
    }

    suspend fun clearMockLocationApp() {
        withContext(Dispatchers.IO) {
            executeCommand("appops set $PACKAGE android:mock_location default")
        }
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
