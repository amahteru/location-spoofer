package io.github.amahteru.locationspoofer.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.db.*
import io.github.amahteru.locationspoofer.data.model.*
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.model.SignalEnvironment
import io.github.amahteru.locationspoofer.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal suspend fun MainViewModel.saveEnvironmentData(
    lat: Double,
    lng: Double,
    environment: SignalEnvironment,
    mergeNearby: Boolean = false,
    collectionRouteId: Long? = null,
    placeName: String = "",
    remark: String = "",
): Long = environmentDao.runInTransaction {
    val existingLocation =
        if (mergeNearby) null else environmentDao.findLocationByCoordinates(lat, lng)
    val locId =
        if (mergeNearby) {
            environmentDao.findOrCreateCollectionLocation(lat, lng, collectionRouteId)
        } else if (existingLocation != null) {
            environmentDao.updateCollectionTimestamp(
                existingLocation.id,
                System.currentTimeMillis(),
            )
            existingLocation.id
        } else {
            environmentDao.insertLocation(
                LocationRecord(
                    lat = lat,
                    lng = lng,
                    placeName = placeName,
                    remark = remark,
                )
            )
        }

    val wifi = environment.wifi
    val conn = wifi.connected
    if (wifi.isConnected && conn != null) {
        environmentDao.insertConnectedWifi(
            LocationConnectedWifi(
                locationId = locId,
                bssid = conn.bssid,
                ssid = conn.ssid,
                vendor = conn.vendor,
                macAddress = conn.macAddress,
                frequency = conn.frequency,
                linkSpeed = conn.linkSpeed,
                level = conn.level,
                capabilities = conn.capabilities,
                networkId = conn.networkId,
                wifiStandard = conn.wifiStandard,
            )
        )
    }

    wifi.nearby.forEach { ap ->
        if (ap.bssid.isEmpty()) return@forEach
        environmentDao.insertWifiDevice(
            WifiDevice(
                bssid = ap.bssid,
                ssid = ap.ssid,
                frequency = ap.frequency,
                capabilities = ap.capabilities,
                vendor = ap.vendor,
            )
        )
        environmentDao.insertLocationWifi(
            LocationWifi(locationId = locId, bssid = ap.bssid, level = ap.level)
        )
    }

    environment.cells.forEachIndexed { i, cell ->
        val type = CellTower.normalizeType(cell.type)
        val area = firstPositive(cell.tac, cell.lac)
        val identity = firstPositive(cell.ci, cell.cid)
        val tac = if (type == "LTE" || type == "NR") area else firstPositive(cell.tac)
        val lac = if (type == "GSM" || type == "WCDMA") area else firstPositive(cell.lac)
        val ci = if (type == "LTE") identity else firstPositive(cell.ci)
        val cid = if (type == "GSM" || type == "WCDMA") identity else firstPositive(cell.cid)
        val nci = if (type == "NR") cell.nci.takeIf { it > 0L } ?: identity.toLong() else cell.nci
        val basestationId = firstPositive(cell.basestationId)
        if (area <= 0 && identity <= 0 && basestationId <= 0) return@forEachIndexed
        val pci =
            firstPositive(
                cell.pci,
                default = if (identity > 0) (identity % 504).coerceIn(0, 503) else 0,
            )
        val device =
            CellDevice(
                cellKey = "",
                type = type,
                mcc = firstPositive(cell.mcc),
                mnc = firstPositive(cell.mnc),
                tac = tac,
                ci = ci,
                pci = pci,
                lac = lac,
                cid = cid,
                psc = firstPositive(cell.psc),
                nci = nci,
                networkId = firstPositive(cell.networkId),
                systemId = firstPositive(cell.systemId),
                basestationId = basestationId,
            )
                .withIdentityKey()
        environmentDao.insertCellDevice(device)
        val dbm = cell.dbm.takeIf { it in -140..-40 } ?: (-70 - i * 3).coerceAtLeast(-110)
        environmentDao.insertLocationCell(
            LocationCell(locId, device.cellKey, dbm, cell.isRegistered)
        )
    }

    environment.bluetooth.forEach { beacon ->
        if (beacon.address.isEmpty()) return@forEach
        environmentDao.insertBluetoothDevice(
            BluetoothDevice(beacon.address, beacon.name, beacon.scanRecordHex)
        )
        environmentDao.insertLocationBluetooth(
            LocationBluetooth(locId, beacon.address, beacon.rssi)
        )
    }
    locId
}

private fun firstPositive(vararg values: Int, default: Int = 0): Int =
    values.firstOrNull { it > 0 } ?: default

internal fun MainViewModel.collectExportCounts(onResult: (ImportExportCounts) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        val counts =
            try {
                ImportExportCounts(
                    locations =
                        environmentDao.getAllCompleteLocations().count {
                            it.location.collectionRouteId == null
                        } + environmentDao.getCollectionRoutes().size,
                    savedLocations = settingsRepository.getSavedLocations().size,
                    savedRoutes = locationRepository.getAllSavedRoutesList().size,
                    settings = 1,
                    apiKeys =
                        listOf(
                                settingsRepository.getAmapApiKey(),
                                settingsRepository.getBaiduApiKey(),
                                settingsRepository.getGoogleApiKey(),
                                settingsRepository.getWigleApiToken(),
                                settingsRepository.getOpencellidApiToken(),
                            )
                            .count { it.isNotBlank() },
                )
            } catch (e: Exception) {
                Log.w("LocationSpoofer", "Export count failed", e)
                ImportExportCounts()
            }
        launch(Dispatchers.Main) { onResult(counts) }
    }
}

internal fun MainViewModel.exportEnvironmentData(
    uri: Uri,
    selection: ImportExportSelection,
    onResult: (Boolean) -> Unit,
) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val locations =
                if (selection.locations)
                    environmentDao.getAllCompleteLocations().filter {
                        it.location.collectionRouteId == null
                    }
                else emptyList()
            val collectionRoutes =
                if (selection.locations) environmentDao.getCollectionRoutes() else emptyList()
            val savedLocations =
                if (selection.savedLocations) settingsRepository.getSavedLocations()
                else emptyList()
            val savedRoutes =
                if (selection.savedRoutes) locationRepository.getAllSavedRoutesList()
                else emptyList()
            val settings =
                if (selection.settings) {
                    ExportedSettings(
                        mockWifi = settingsRepository.mockWifi,
                        mockCell = settingsRepository.mockCell,
                        mockBluetooth = settingsRepository.mockBluetooth,
                        enableJitter = settingsRepository.enableJitter,
                        altitude = settingsRepository.altitude,
                        altitudeVariationM = settingsRepository.altitudeVariationM,
                        satelliteCount = settingsRepository.satelliteCount,
                        mapType = settingsRepository.getMapType(),
                        mapEngine = settingsRepository.getMapEngine(),
                    )
                } else null
            val apiKeys =
                if (selection.apiKeys) {
                    ExportedApiKeys(
                        amapApiKey = settingsRepository.getAmapApiKey(),
                        baiduApiKey = settingsRepository.getBaiduApiKey(),
                        googleApiKey = settingsRepository.getGoogleApiKey(),
                        wigleApiToken = settingsRepository.getWigleApiToken(),
                        opencellidApiToken = settingsRepository.getOpencellidApiToken(),
                    )
                } else null

            val dataPackage =
                LocationSpooferDataPackage(
                    exportTimestamp = System.currentTimeMillis(),
                    locations = locations,
                    collectionRoutes = collectionRoutes,
                    savedLocations = savedLocations,
                    savedRoutes = savedRoutes,
                    settings = settings,
                    apiKeys = apiKeys,
                )

            val jsonStr = DataPackageCodec.encode(dataPackage)

            val bytes = jsonStr.toByteArray(Charsets.UTF_8)
            val written =
                try {
                        context.contentResolver.openOutputStream(uri, "wt")
                    } catch (e: Exception) {
                        Log.w("LocationSpoofer", "Truncating export open failed", e)
                        context.contentResolver.openOutputStream(uri)
                    }
                    ?.use { outputStream ->
                        outputStream.write(bytes)
                        outputStream.flush()
                        true
                    } ?: false

            launch(Dispatchers.Main) { onResult(written) }
        } catch (e: Exception) {
            Log.w("LocationSpoofer", "Data export failed", e)
            launch(Dispatchers.Main) { onResult(false) }
        }
    }
}

internal fun MainViewModel.importEnvironmentData(uri: Uri, onComplete: (Int) -> Unit) {
    parseImportPackage(uri, onError = onComplete) { pkg ->
        applyImportPackage(pkg, ImportExportSelection(), onComplete)
    }
}

internal fun MainViewModel.parseImportPackage(
    uri: Uri,
    onError: (Int) -> Unit,
    onParsed: (LocationSpooferDataPackage) -> Unit,
) {
    viewModelScope.launch(Dispatchers.IO) {
        val result =
            try {
                parseImportPackageInternal(uri)?.let { Result.success(it) }
                    ?: Result.failure(IllegalStateException("Empty import"))
            } catch (e: Exception) {
                Log.w("LocationSpoofer", "Import parse failed", e)
                Result.failure(e)
            }
        launch(Dispatchers.Main) {
            result.fold(onParsed) { error ->
                onError(
                    if (error is UnsupportedDataPackageVersionException)
                        R.string.import_version_unsupported
                    else R.string.import_parse_failed
                )
            }
        }
    }
}

private fun MainViewModel.parseImportPackageInternal(uri: Uri): LocationSpooferDataPackage? {
    val jsonStr =
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            inputStream.bufferedReader().use { it.readText() }
        } ?: return null

    return DataPackageCodec.decode(jsonStr)
}

internal fun MainViewModel.applyImportPackage(
    pkg: LocationSpooferDataPackage,
    selection: ImportExportSelection,
    onComplete: (Int) -> Unit,
) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            if (selection.locations) {
                val coordinates =
                    environmentDao
                        .getAllLocations()
                        .filter { it.collectionRouteId == null }
                        .mapTo(HashSet()) { it.lat to it.lng }
                pkg.locations.forEach {
                    if (coordinates.add(it.location.lat to it.location.lng))
                        environmentDao.insertCompleteLocationData(it)
                }
                val routes =
                    environmentDao.getCollectionRoutes().mapTo(HashSet()) { it.route.pointsJson }
                pkg.collectionRoutes.forEach {
                    if (routes.add(it.route.pointsJson))
                        environmentDao.insertCompleteCollectionRoute(it)
                }
            }

            if (selection.savedLocations && pkg.savedLocations.isNotEmpty()) {
                val currentSaved = settingsRepository.getSavedLocations().toMutableList()
                pkg.savedLocations.forEach { loc ->
                    if (currentSaved.none { it.isAt(loc.lat, loc.lng) }) {
                        currentSaved.add(loc)
                    }
                }
                settingsRepository.setSavedLocations(currentSaved)
            }

            if (selection.savedRoutes && pkg.savedRoutes.isNotEmpty()) {
                val routes =
                    locationRepository.getAllSavedRoutesList().mapTo(HashSet()) {
                        it.name to it.pointsJson
                    }
                pkg.savedRoutes.forEach { route ->
                    if (routes.add(route.name to route.pointsJson)) {
                        locationRepository.insertSavedRouteEntity(route.copy(id = 0))
                    }
                }
            }

            if (selection.settings) {
                pkg.settings?.let { s ->
                    settingsRepository.mockWifi = s.mockWifi
                    settingsRepository.mockCell = s.mockCell
                    settingsRepository.mockBluetooth = s.mockBluetooth
                    settingsRepository.enableJitter = s.enableJitter
                    if (s.altitude.isNotBlank()) settingsRepository.altitude = s.altitude
                    s.altitudeVariationM?.let { settingsRepository.altitudeVariationM = it }
                    if (s.satelliteCount.isNotBlank())
                        settingsRepository.satelliteCount = s.satelliteCount
                    if (s.mapType.isNotBlank()) settingsRepository.setMapType(s.mapType)
                    if (s.mapEngine.isNotBlank()) settingsRepository.setMapEngine(s.mapEngine)
                }
            }
            if (selection.apiKeys) {
                pkg.apiKeys?.let { k ->
                    if (k.amapApiKey.isNotBlank()) settingsRepository.setAmapApiKey(k.amapApiKey)
                    if (k.baiduApiKey.isNotBlank()) settingsRepository.setBaiduApiKey(k.baiduApiKey)
                    if (k.googleApiKey.isNotBlank())
                        settingsRepository.setGoogleApiKey(k.googleApiKey)
                    if (k.wigleApiToken.isNotBlank())
                        settingsRepository.setWigleApiToken(k.wigleApiToken)
                    if (k.opencellidApiToken.isNotBlank()) {
                        settingsRepository.setOpencellidApiToken(k.opencellidApiToken)
                    }
                }
            }

            val updatedSaved = settingsRepository.getSavedLocations()

            mutableUiState.update {
                it.copy(
                    savedLocations = updatedSaved,
                    mockWifi = settingsRepository.mockWifi,
                    mockCell = settingsRepository.mockCell,
                    mockBluetooth = settingsRepository.mockBluetooth,
                    enableJitter = settingsRepository.enableJitter,
                    altitudeInput = settingsRepository.altitude.ifBlank { it.altitudeInput },
                    altitudeVariationM = settingsRepository.altitudeVariationM,
                    satelliteCountInput =
                        settingsRepository.satelliteCount.ifBlank { it.satelliteCountInput },
                    amapApiKey = settingsRepository.getAmapApiKey(),
                    baiduApiKey = settingsRepository.getBaiduApiKey(),
                    googleApiKey = settingsRepository.getGoogleApiKey(),
                    wigleToken = settingsRepository.getWigleApiToken(),
                    opencellidToken = settingsRepository.getOpencellidApiToken(),
                    mapType =
                        try {
                            AppMapType.valueOf(settingsRepository.getMapType())
                        } catch (e: Exception) {
                            it.mapType
                        },
                    mapEngine =
                        try {
                            MapEngine.valueOf(settingsRepository.getMapEngine())
                        } catch (e: Exception) {
                            it.mapEngine
                        },
                )
            }

            launch(Dispatchers.Main) {
                onComplete(R.string.import_merge_success)
            }
        } catch (e: Exception) {
            Log.w("LocationSpoofer", "Import merge failed", e)
            launch(Dispatchers.Main) { onComplete(R.string.import_failed) }
        }
    }
}
