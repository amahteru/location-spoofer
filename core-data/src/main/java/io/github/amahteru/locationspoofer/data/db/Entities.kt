package io.github.amahteru.locationspoofer.data.db

import androidx.room.*
import io.github.amahteru.locationspoofer.data.model.EnvironmentResolver
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.utils.AltitudeModel
import io.github.amahteru.locationspoofer.utils.CoordinateUtils
import io.github.amahteru.locationspoofer.utils.MotionRealism
import io.github.amahteru.locationspoofer.utils.SettingsManager
import java.util.*
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "location_records",
    foreignKeys =
        [
            ForeignKey(
                entity = CollectionRouteRecord::class,
                parentColumns = ["id"],
                childColumns = ["collectionRouteId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
    indices =
        [
            Index(value = ["collectionRouteId"]),
            Index(value = ["lat", "lng"]),
            Index(value = ["timestamp"]),
        ],
)
data class LocationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lat: Double,
    val lng: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val placeName: String = "",
    val remark: String = "",
    val selectedWifiBssid: String? = null,
    val selectedBluetoothAddress: String? = null,
    val selectedCellKey: String? = null,
    val collectionRouteId: Long? = null,
)

val LocationRecord.coordinateText: String
    get() = CoordinateUtils.displayText(lat, lng)

fun LocationRecord.displayName(fallback: String = "($coordinateText)"): String =
    placeName.ifBlank { remark }.ifBlank { fallback }

@Serializable
@Entity(tableName = "collection_routes")
data class CollectionRouteRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val remark: String = "",
    val pointsJson: String = "[]",
    val halfWidthM: Double = EnvironmentResolver.COVERAGE_RADIUS_M,
    val timestamp: Long = System.currentTimeMillis(),
)

@Serializable
data class CompleteCollectionRoute(
    @Embedded val route: CollectionRouteRecord,
    @Relation(
        entity = LocationRecord::class,
        parentColumn = "id",
        entityColumn = "collectionRouteId",
    )
    val samples: List<CompleteLocation> = emptyList(),
)

@Serializable
@Entity(tableName = "wifi_devices")
data class WifiDevice(
    @PrimaryKey val bssid: String,
    val ssid: String = "",
    val frequency: Int = 2412,
    val capabilities: String = "",
    val vendor: String = "",
)

@Serializable
@Entity(
    tableName = "location_connected_wifi",
    foreignKeys =
        [
            ForeignKey(
                entity = LocationRecord::class,
                parentColumns = ["id"],
                childColumns = ["locationId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class LocationConnectedWifi(
    @PrimaryKey val locationId: Long = 0,
    val bssid: String,
    val ssid: String = "",
    val vendor: String = "",
    val macAddress: String = "",
    val frequency: Int = 2412,
    val linkSpeed: Int = 0,
    val level: Int = -50,
    val capabilities: String = "",
    val networkId: Int = 0,
    val wifiStandard: Int = 0,
)

@Entity(
    tableName = "location_wifi",
    primaryKeys = ["locationId", "bssid"],
    foreignKeys =
        [
            ForeignKey(
                entity = LocationRecord::class,
                parentColumns = ["id"],
                childColumns = ["locationId"],
                onDelete = ForeignKey.CASCADE,
            ),
            ForeignKey(
                entity = WifiDevice::class,
                parentColumns = ["bssid"],
                childColumns = ["bssid"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
    indices = [Index("bssid")],
)
@Serializable
data class LocationWifi(val locationId: Long = 0, val bssid: String, val level: Int = -60)

@Serializable
@Entity(tableName = "bluetooth_devices")
data class BluetoothDevice(
    @PrimaryKey val address: String,
    val name: String = "",
    val scanRecordHex: String = "",
)

@Entity(
    tableName = "location_bluetooth",
    primaryKeys = ["locationId", "address"],
    foreignKeys =
        [
            ForeignKey(
                entity = LocationRecord::class,
                parentColumns = ["id"],
                childColumns = ["locationId"],
                onDelete = ForeignKey.CASCADE,
            ),
            ForeignKey(
                entity = BluetoothDevice::class,
                parentColumns = ["address"],
                childColumns = ["address"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
    indices = [Index("address")],
)
@Serializable
data class LocationBluetooth(val locationId: Long = 0, val address: String, val rssi: Int = -70)

@Serializable
@Entity(tableName = "cell_devices")
data class CellDevice(
    @PrimaryKey val cellKey: String,
    val type: String = "LTE",
    val mcc: Int = 460,
    val mnc: Int = 0,
    val tac: Int = 0,
    val ci: Int = 0,
    val pci: Int = 0,
    val lac: Int = 0,
    val cid: Int = 0,
    val psc: Int = 0,
    val nci: Long = 0,
    val networkId: Int = 0,
    val systemId: Int = 0,
    val basestationId: Int = 0,
) {
    fun withIdentityKey() =
        copy(cellKey = "${type}_${mcc}_${mnc}_${tac}_${ci}_${cid}_${basestationId}_${nci}_${pci}")
}

@Entity(
    tableName = "location_cells",
    primaryKeys = ["locationId", "cellKey"],
    foreignKeys =
        [
            ForeignKey(
                entity = LocationRecord::class,
                parentColumns = ["id"],
                childColumns = ["locationId"],
                onDelete = ForeignKey.CASCADE,
            ),
            ForeignKey(
                entity = CellDevice::class,
                parentColumns = ["cellKey"],
                childColumns = ["cellKey"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
    indices = [Index("cellKey")],
)
@Serializable
data class LocationCell(
    val locationId: Long = 0,
    val cellKey: String,
    val dbm: Int = -80,
    val isRegistered: Boolean = true,
)

@Serializable
data class LocationWithWifi(
    @Embedded val locationWifi: LocationWifi,
    @Relation(parentColumn = "bssid", entityColumn = "bssid") val device: WifiDevice,
)

@Serializable
data class LocationWithBluetooth(
    @Embedded val locationBluetooth: LocationBluetooth,
    @Relation(parentColumn = "address", entityColumn = "address") val device: BluetoothDevice,
)

@Serializable
data class LocationWithCell(
    @Embedded val locationCell: LocationCell,
    @Relation(parentColumn = "cellKey", entityColumn = "cellKey") val device: CellDevice,
)

@Serializable
data class CompleteLocation(
    @Embedded val location: LocationRecord,
    @Relation(parentColumn = "id", entityColumn = "locationId")
    val connectedWifi: LocationConnectedWifi? = null,
    @Relation(entity = LocationWifi::class, parentColumn = "id", entityColumn = "locationId")
    val wifis: List<LocationWithWifi> = emptyList(),
    @Relation(entity = LocationBluetooth::class, parentColumn = "id", entityColumn = "locationId")
    val bluetooths: List<LocationWithBluetooth> = emptyList(),
    @Relation(entity = LocationCell::class, parentColumn = "id", entityColumn = "locationId")
    val cells: List<LocationWithCell> = emptyList(),
)

@Serializable
@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val pointsJson: String = "[]",
    val timestamp: Long = System.currentTimeMillis(),
)

@Serializable
data class ExportedSettings(
    val mockWifi: Boolean = true,
    val mockCell: Boolean = true,
    val mockBluetooth: Boolean = true,
    val enableJitter: Boolean = true,
    val altitude: String = "0.0",
    val altitudeVariationM: Int = AltitudeModel.DEFAULT_VARIATION_M,
    val satelliteCount: String = SettingsManager.DEFAULT_SATELLITE_COUNT,
    val mapType: String = "NORMAL",
    val mapEngine: String = "AUTO",
    val restartAppsOnSpoof: Boolean = false,
    val realismLevel: Int = MotionRealism.DEFAULT_LEVEL_ID,
    val speedFluctuationPct: Int = MotionRealism.DEFAULT_SPEED_FLUCTUATION_PCT,
    val stepSimulationEnabled: Boolean = true,
    val keepLastMapPosition: Boolean = true,
)

@Serializable
data class ExportedApiKeys(
    val amapApiKey: String = "",
    val baiduApiKey: String = "",
    val googleApiKey: String = "",
    val wigleApiToken: String = "",
    val opencellidApiToken: String = "",
) {
    val count: Int
        get() =
            listOf(amapApiKey, baiduApiKey, googleApiKey, wigleApiToken, opencellidApiToken).count {
                it.isNotBlank()
            }
}

@Serializable
data class LocationSpooferDataPackage(
    val locations: List<CompleteLocation> = emptyList(),
    val collectionRoutes: List<CompleteCollectionRoute> = emptyList(),
    val savedLocations: List<SavedLocation> = emptyList(),
    val savedRoutes: List<SavedRouteEntity> = emptyList(),
    val settings: ExportedSettings? = null,
    val apiKeys: ExportedApiKeys? = null,
)
