package io.github.amahteru.locationspoofer.data.db

import kotlinx.serialization.json.Json

object DataPackageCodec {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(pkg: LocationSpooferDataPackage): String = json.encodeToString(pkg)

    fun decode(text: String): LocationSpooferDataPackage = json.decodeFromString(text)
}
