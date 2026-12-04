package io.github.amahteru.locationspoofer.data.db

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

class UnsupportedDataPackageVersionException(val version: Int) :
    Exception("Unsupported data package version $version")

object DataPackageCodec {
    const val FORMAT_VERSION = 1

    private val exportJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(pkg: LocationSpooferDataPackage): String = exportJson.encodeToString(pkg)

    fun decode(text: String): LocationSpooferDataPackage {
        val element = Json.parseToJsonElement(text)
        val version =
            (element.jsonObject["formatVersion"] as? JsonPrimitive)?.intOrNull ?: FORMAT_VERSION
        if (version != FORMAT_VERSION) throw UnsupportedDataPackageVersionException(version)
        return Json.decodeFromJsonElement<LocationSpooferDataPackage>(element)
    }
}
