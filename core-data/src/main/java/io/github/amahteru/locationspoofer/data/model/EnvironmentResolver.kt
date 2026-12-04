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
        val explicitWifi =
            if (explicitWifiBssid != null) {
                closestRecord.wifis.find {
                    it.device.bssid.equals(explicitWifiBssid, ignoreCase = true)
                }
            } else null

        val closestConnectedWifi = closestRecord.connectedWifi
        val connected =
            if (explicitWifi != null) {
                WifiAccessPoint(
                    ssid = explicitWifi.device.ssid,
                    bssid = explicitWifi.device.bssid,
                    vendor = explicitWifi.device.vendor,
                    macAddress = explicitWifi.device.bssid,
                    frequency = explicitWifi.device.frequency,
                    channel = MacVendorHelper.frequencyToChannel(explicitWifi.device.frequency),
                    linkSpeed = 65,
                    level = explicitWifi.locationWifi.level,
                    capabilities = explicitWifi.device.capabilities,
                    networkId = 1,
                    wifiStandard = 6,
                )
            } else if (
                closestConnectedWifi != null &&
                    (explicitWifiBssid == null ||
                        explicitWifiBssid.equals(closestConnectedWifi.bssid, ignoreCase = true))
            ) {
                val cw = closestConnectedWifi
                WifiAccessPoint(
                    ssid = cw.ssid,
                    bssid = cw.bssid,
                    vendor = cw.vendor,
                    macAddress = cw.macAddress,
                    frequency = cw.frequency,
                    channel = MacVendorHelper.frequencyToChannel(cw.frequency),
                    linkSpeed = cw.linkSpeed,
                    level = cw.level,
                    capabilities = cw.capabilities,
                    networkId = cw.networkId,
                    wifiStandard = cw.wifiStandard,
                )
            } else {
                null
            }

        val wifiMap = mutableMapOf<String, LocationWithWifi>()
        val wifiLevels = mutableMapOf<String, Double>()
        val wifiWeights = mutableMapOf<String, Double>()

        records.forEachIndexed { i, rec ->
            rec.wifis.forEach { rw ->
                val bssid = rw.device.bssid
                if (!wifiMap.containsKey(bssid)) wifiMap[bssid] = rw
                wifiLevels[bssid] = (wifiLevels[bssid] ?: 0.0) + rw.locationWifi.level * weights[i]
                wifiWeights[bssid] = (wifiWeights[bssid] ?: 0.0) + weights[i]
            }
        }

        val nearby = wifiMap.map { (bssid, rw) ->
            val w = wifiWeights[bssid]!!
            WifiAccessPoint(
                bssid = bssid,
                ssid = rw.device.ssid,
                vendor = rw.device.vendor,
                frequency = rw.device.frequency,
                channel = MacVendorHelper.frequencyToChannel(rw.device.frequency),
                capabilities = rw.device.capabilities,
                level = (wifiLevels[bssid]!! / w).toInt(),
            )
        }

        val wifi =
            WifiEnvironment(isConnected = connected != null, connected = connected, nearby = nearby)

        val cellMap = mutableMapOf<String, LocationWithCell>()
        val cellDbms = mutableMapOf<String, Double>()
        val cellWeights = mutableMapOf<String, Double>()

        records.forEachIndexed { i, rec ->
            rec.cells.forEach { rc ->
                val cellKey = rc.device.cellKey
                if (!cellMap.containsKey(cellKey)) cellMap[cellKey] = rc
                cellDbms[cellKey] = (cellDbms[cellKey] ?: 0.0) + rc.locationCell.dbm * weights[i]
                cellWeights[cellKey] = (cellWeights[cellKey] ?: 0.0) + weights[i]
            }
        }

        val explicitCellKey = closestRecord.location.selectedCellKey
        val cellList = mutableListOf<CellTower>()
        cellMap.forEach { (cellKey, rc) ->
            val w = cellWeights[cellKey]!!
            val isReg =
                if (explicitCellKey != null) cellKey.equals(explicitCellKey, ignoreCase = true)
                else rc.locationCell.isRegistered
            val cell =
                CellTower(
                    type = rc.device.type,
                    mcc = rc.device.mcc,
                    mnc = rc.device.mnc,
                    tac = rc.device.tac,
                    ci = rc.device.ci,
                    pci = rc.device.pci,
                    lac = rc.device.lac,
                    cid = rc.device.cid,
                    psc = rc.device.psc,
                    nci = rc.device.nci,
                    networkId = rc.device.networkId,
                    systemId = rc.device.systemId,
                    basestationId = rc.device.basestationId,
                    dbm = (cellDbms[cellKey]!! / w).toInt(),
                    isRegistered = isReg,
                )
            if (isReg) cellList.add(0, cell) else cellList.add(cell)
        }

        val btMap = mutableMapOf<String, LocationWithBluetooth>()
        val btRssis = mutableMapOf<String, Double>()
        val btWeights = mutableMapOf<String, Double>()

        records.forEachIndexed { i, rec ->
            rec.bluetooths.forEach { rb ->
                val address = rb.device.address
                if (!btMap.containsKey(address)) btMap[address] = rb
                btRssis[address] =
                    (btRssis[address] ?: 0.0) + rb.locationBluetooth.rssi * weights[i]
                btWeights[address] = (btWeights[address] ?: 0.0) + weights[i]
            }
        }

        val explicitBtAddress = closestRecord.location.selectedBluetoothAddress
        val btList = mutableListOf<BluetoothBeacon>()
        btMap.forEach { (address, rb) ->
            val w = btWeights[address]!!
            val isSelectedBt =
                explicitBtAddress != null && explicitBtAddress.equals(address, ignoreCase = true)
            val beacon =
                BluetoothBeacon(
                    address = address,
                    name = rb.device.name,
                    scanRecordHex = rb.device.scanRecordHex,
                    rssi = (btRssis[address]!! / w).toInt(),
                    isConnected = isSelectedBt,
                )
            if (isSelectedBt) btList.add(0, beacon) else btList.add(beacon)
        }

        return SignalEnvironment(wifi = wifi, cells = cellList, bluetooth = btList)
    }
}
