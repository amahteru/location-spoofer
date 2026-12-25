package io.github.amahteru.locationspoofer.xposed.utils

import io.github.amahteru.locationspoofer.model.ConfigEnvelope
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.FrameworkConfigChannel

internal data class FrameworkConfigSnapshot(
    val config: SpoofConfig,
    val source: String,
    val publishedAt: Long,
    val id: String,
) {
    companion object {
        fun decode(text: String, readFile: (String) -> String): FrameworkConfigSnapshot {
            val envelope = FrameworkConfigChannel.json.decodeFromString<ConfigEnvelope>(text)
            require(envelope.version == FrameworkConfigChannel.VERSION) {
                "Unsupported config version"
            }
            require(envelope.id.isNotBlank()) { "Missing snapshot identity" }
            val file = envelope.file
            val payload =
                if (file == null) requireNotNull(envelope.payload) { "Missing config payload" }
                else {
                    require(FrameworkConfigChannel.isConfigFile(file)) {
                        "Invalid remote config filename"
                    }
                    readFile(file)
                }
            return FrameworkConfigSnapshot(
                FrameworkConfigChannel.json.decodeFromString<SpoofConfig>(payload),
                if (file == null) "libxposed:remote-preferences" else "libxposed:remote-file",
                envelope.publishedAt,
                envelope.id,
            )
        }
    }
}
