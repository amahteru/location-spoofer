package io.github.amahteru.locationspoofer.utils

import android.os.ParcelFileDescriptor
import android.util.Log
import io.github.amahteru.locationspoofer.model.ConfigEnvelope
import io.github.libxposed.service.XposedService
import java.util.*
import kotlinx.serialization.json.Json

internal class FrameworkConfigPublisher {
    private var cleanupNeeded = true

    fun publish(payload: String, service: XposedService) {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val file =
            if (bytes.size > FrameworkConfigChannel.INLINE_LIMIT_BYTES) {
                "${FrameworkConfigChannel.FILE_PREFIX}${UUID.randomUUID()}.json"
            } else null
        var commitAttempted = false
        val snapshot: String
        try {
            if (file != null) service.write(file, bytes)
            snapshot =
                Json.encodeToString(
                    ConfigEnvelope(
                        version = FrameworkConfigChannel.VERSION,
                        id = UUID.randomUUID().toString(),
                        publishedAt = System.currentTimeMillis(),
                        payload = if (file == null) payload else null,
                        file = file,
                    )
                )
            commitAttempted = true
            check(
                service
                    .getRemotePreferences(FrameworkConfigChannel.GROUP)
                    .edit()
                    .putString(FrameworkConfigChannel.SNAPSHOT_KEY, snapshot)
                    .commit()
            ) {
                "Framework rejected config publication"
            }
        } catch (error: Exception) {
            if (file != null && !commitAttempted)
                runCatching { service.deleteRemoteFile(file) }.onFailure(::logCleanup)
            cleanupNeeded = true
            throw error
        }
        runCatching { service.write(FrameworkConfigChannel.HEAD_FILE, snapshot.toByteArray()) }
            .onFailure(::logCleanup)
        if (cleanupNeeded || file != null)
            runCatching {
                    service
                        .listRemoteFiles()
                        .filter { FrameworkConfigChannel.isConfigFile(it) && it != file }
                        .forEach { service.deleteRemoteFile(it) }
                    cleanupNeeded = file != null
                }
                .onFailure(::logCleanup)
    }

    fun onReconnect() {
        cleanupNeeded = true
    }

    private fun XposedService.write(name: String, payload: ByteArray) {
        ParcelFileDescriptor.AutoCloseOutputStream(openRemoteFile(name)).use {
            it.channel.truncate(0)
            it.write(payload)
        }
    }

    private fun logCleanup(error: Throwable) {
        Log.w("LocationSpoofer", "Config publication step failed", error)
    }
}
