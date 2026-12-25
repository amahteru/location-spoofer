package io.github.amahteru.locationspoofer.data.model

import io.github.amahteru.locationspoofer.data.db.*
import io.github.amahteru.locationspoofer.model.BluetoothBeacon
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.model.SignalEnvironment
import io.github.amahteru.locationspoofer.model.WifiAccessPoint
import io.github.amahteru.locationspoofer.model.WifiEnvironment
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import io.github.amahteru.locationspoofer.utils.GeoMath
import io.github.amahteru.locationspoofer.utils.MacVendorHelper

data class SignalCounts(val wifi: Int, val cell: Int, val bluetooth: Int)

object EnvironmentResolver {
    const val COVERAGE_RADIUS_M = 50.0

    fun recordsAt(
        locations: List<CompleteLocation>,
        routes: List<CompleteCollectionRoute>,
        lat: Double,
        lng: Double,
        preferredRouteId: Long? = null,
    ): List<CompleteLocation> {
        val position = LatLng(lat, lng)
        val route = CollectionRouteMatcher.routeAt(routes, position, preferredRouteId)
        if (route != null) return CollectionRouteMatcher.samplesAt(route, position)
        return locations
            .filter {
                it.location.collectionRouteId == null &&
                    GeoMath.distance(position, LatLng(it.location.lat, it.location.lng)) <=
                        COVERAGE_RADIUS_M
            }
            .sortedBy { GeoMath.distance(position, LatLng(it.location.lat, it.location.lng)) }
    }

    fun hasWifi(records: List<CompleteLocation>) = records.any {
        it.wifis.isNotEmpty() || it.connectedWifi != null
    }

    fun hasCell(records: List<CompleteLocation>) = records.any { it.cells.isNotEmpty() }

    fun hasBluetooth(records: List<CompleteLocation>) = records.any { it.bluetooths.isNotEmpty() }

    fun signalCounts(records: List<CompleteLocation>) =
        SignalCounts(
            wifi =
                records
                    .flatMap { r ->
                        r.wifis.map { it.device.bssid } + listOfNotNull(r.connectedWifi?.bssid)
                    }
                    .toSet()
                    .size,
            cell = records.flatMap { r -> r.cells.map { it.device.cellKey } }.toSet().size,
            bluetooth =
                records.flatMap { r -> r.bluetooths.map { it.device.address } }.toSet().size,
        )

    fun resolve(
        records: List<CompleteLocation>,
        targetLat: Double,
        targetLng: Double,
        pinnedId: Long? = null,
    ): SignalEnvironment {
        if (records.isEmpty()) return SignalEnvironment()

        val weights = records.mapIndexed { i, it ->
            if (i == 0 && (it.location.id == pinnedId || it.location.selectedWifiBssid != null)) {
                1000.0
            } else {
                val dist =
                    GeoMath.distance(
                        LatLng(targetLat, targetLng),
                        LatLng(it.location.lat, it.location.lng),
                    )
                val safeDist = kotlin.math.max(dist, 1.0)
                1.0 / (safeDist * safeDist)
            }
        }

        val closestRecord = records.first()
        val explicitWifiBssid = closestRecord.location.selectedWifiBssid
        val connected =
            closestRecord.connectedWifi
                ?.takeIf {
                    explicitWifiBssid == null ||
                        explicitWifiBssid.equals(it.bssid, ignoreCase = true)
                }
                ?.let {
                    WifiAccessPoint(
                        ssid = it.ssid,
                        bssid = it.bssid,
                        vendor = it.vendor,
                        macAddress = it.macAddress,
                        frequency = it.frequency,
                        channel = MacVendorHelper.frequencyToChannel(it.frequency),
                        linkSpeed = it.linkSpeed,
                        level = it.level,
                        capabilities = it.capabilities,
                        networkId = it.networkId,
                        wifiStandard = it.wifiStandard,
                    )
                }
                ?: closestRecord.wifis
                    .find { it.device.bssid.equals(explicitWifiBssid, ignoreCase = true) }
                    ?.let {
                        it.device
                            .toAccessPoint(it.locationWifi.level)
                            .copy(macAddress = it.device.bssid)
                    }

        val nearby =
            records
                .mergeSignals(weights, { it.wifis }, { it.device.bssid }, { it.locationWifi.level })
                .map { (seen, level) -> seen.device.toAccessPoint(level) }
        val wifi =
            WifiEnvironment(isConnected = connected != null, connected = connected, nearby = nearby)

        val servingKey =
            closestRecord.location.selectedCellKey?.takeIf { selected ->
                records.any { record ->
                    record.cells.any { it.device.cellKey.equals(selected, ignoreCase = true) }
                }
            }
                ?: records.firstNotNullOfOrNull { record ->
                    record.cells.find { it.locationCell.isRegistered }?.device?.cellKey
                }
        val cells =
            records
                .mergeSignals(weights, { it.cells }, { it.device.cellKey }, { it.locationCell.dbm })
                .map { (seen, dbm) ->
                    CellTower(
                        type = seen.device.type,
                        mcc = seen.device.mcc,
                        mnc = seen.device.mnc,
                        tac = seen.device.tac,
                        ci = seen.device.ci,
                        pci = seen.device.pci,
                        lac = seen.device.lac,
                        cid = seen.device.cid,
                        psc = seen.device.psc,
                        nci = seen.device.nci,
                        networkId = seen.device.networkId,
                        systemId = seen.device.systemId,
                        basestationId = seen.device.basestationId,
                        dbm = dbm,
                        isRegistered = seen.device.cellKey.equals(servingKey, ignoreCase = true),
                    )
                }
                .sortedByDescending { it.isRegistered }

        val selectedBluetooth = closestRecord.location.selectedBluetoothAddress
        val bluetooth =
            records
                .mergeSignals(
                    weights,
                    { it.bluetooths },
                    { it.device.address },
                    { it.locationBluetooth.rssi },
                )
                .map { (seen, rssi) ->
                    BluetoothBeacon(
                        address = seen.device.address,
                        name = seen.device.name,
                        scanRecordHex = seen.device.scanRecordHex,
                        rssi = rssi,
                        isConnected =
                            seen.device.address.equals(selectedBluetooth, ignoreCase = true),
                    )
                }
                .sortedByDescending { it.isConnected }

        return SignalEnvironment(wifi = wifi, cells = cells, bluetooth = bluetooth)
    }

    private fun WifiDevice.toAccessPoint(level: Int) =
        WifiAccessPoint(
            bssid = bssid,
            ssid = ssid,
            vendor = vendor,
            frequency = frequency,
            channel = MacVendorHelper.frequencyToChannel(frequency),
            capabilities = capabilities,
            level = level,
        )

    private fun <T> List<CompleteLocation>.mergeSignals(
        weights: List<Double>,
        signals: (CompleteLocation) -> List<T>,
        key: (T) -> String,
        level: (T) -> Int,
    ): List<Pair<T, Int>> =
        flatMapIndexed { i, record -> signals(record).map { it to weights[i] } }
            .groupBy { key(it.first) }
            .values
            .map { seen ->
                val total = seen.sumOf { (signal, weight) -> level(signal) * weight }
                seen.first().first to (total / seen.sumOf { it.second }).toInt()
            }
}
