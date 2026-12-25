package io.github.amahteru.locationspoofer.viewmodel

import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.net.toUri
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.db.CollectionRouteRecord
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.model.*
import io.github.amahteru.locationspoofer.model.SignalEnvironment
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.utils.CoordinateUtils
import io.github.amahteru.locationspoofer.utils.PolylineCoverage
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

internal fun MainViewModel.startSpoofing() {
    val state = mutableUiState.value

    if (state.isContinuousScanning || state.isStoppingCollection) {
        AppSnackbar.show(context.getString(R.string.disable_continuous_scan_first))
        return
    }

    val lng = state.longitudeInput.toDoubleOrNull()
    val lat = state.latitudeInput.toDoubleOrNull()
    if (lng == null || lat == null || lng !in -180.0..180.0 || lat !in -90.0..90.0) {
        mutableUiState.update { it.copy(showCoordinateError = true) }
        return
    }

    viewModelScope.launch {
        mutableUiState.update { it.copy(isSavingConfig = true) }
        try {
            val started =
                locationRepository.runSessionCommand {
                    val fetched = fetchMissingEnvironment(lat, lng, state.mockWifi, state.mockCell)
                    evaluateMockCapabilitiesSuspend(lat, lng, fetched)
                    startStaticSession(lat, lng)
                }
            if (!started) {
                showStartRefused()
                return@launch
            }
            delay(200)
            if (state.restartAppsOnSpoof) restartHookedAppsSilently()
        } finally {
            mutableUiState.update { it.copy(isSavingConfig = false) }
        }
    }
}

private suspend fun MainViewModel.startStaticSession(lat: Double, lng: Double): Boolean {
    val state = mutableUiState.value
    motionController.onStaticStarted(lat, lng)
    val started =
        locationRepository.startSpoofing(
            context,
            SpoofConfig(
                lat = lat,
                lng = lng,
                startTimestamp = System.currentTimeMillis(),
                environment = state.collectedEnvironment,
                mockWifi = state.simulatedWifi,
                mockCell = state.simulatedCell,
                mockBluetooth = state.simulatedBluetooth,
                enableJitter = state.enableJitter,
            ),
        )
    if (started) mutableUiState.update { it.copy(isSpoofingActive = true) }
    else motionController.onStopped()
    return started
}

internal fun MainViewModel.showStartRefused() {
    Toast.makeText(context, R.string.start_refused_background, Toast.LENGTH_LONG).show()
}

private suspend fun MainViewModel.restartHookedAppsSilently() {
    val toKill = lsposedManager.getHookedApps(context).map { it.packageName }
    if (toKill.isNotEmpty()) {
        locationRepository.checkRootAccess()
        locationRepository.forceStopApps(toKill)
    }
}

internal fun MainViewModel.stopSpoofing(alreadyStopped: Boolean = false) {
    motionController.onStopped()
    mutableUiState.update { it.copy(isSpoofingActive = false) }
    if (!alreadyStopped) viewModelScope.launch { locationRepository.stopSpoofing(context) }
}

internal fun MainViewModel.ensureOverlayPermission(): Boolean {
    if (Settings.canDrawOverlays(context)) return true
    Toast.makeText(
            context,
            context.getString(R.string.overlay_permission_required),
            Toast.LENGTH_LONG,
        )
        .show()
    context.startActivity(
        Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                "package:${context.packageName}".toUri(),
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    return false
}

internal fun MainViewModel.toggleMockWifi() {
    val newVal = !mutableUiState.value.mockWifi
    settingsRepository.mockWifi = newVal
    mutableUiState.update { it.copy(mockWifi = newVal) }
    syncMockSettings()
}

internal fun MainViewModel.toggleMockCell() {
    val newVal = !mutableUiState.value.mockCell
    settingsRepository.mockCell = newVal
    mutableUiState.update { it.copy(mockCell = newVal) }
    syncMockSettings()
}

internal fun MainViewModel.toggleMockBluetooth() {
    val newVal = !mutableUiState.value.mockBluetooth
    settingsRepository.mockBluetooth = newVal
    mutableUiState.update { it.copy(mockBluetooth = newVal) }
    syncMockSettings()
}

internal fun MainViewModel.toggleEnableJitter() {
    val newVal = !mutableUiState.value.enableJitter
    settingsRepository.enableJitter = newVal
    mutableUiState.update { it.copy(enableJitter = newVal) }
    syncMockSettings()
}

internal fun MainViewModel.toggleRestartAppsOnSpoof() {
    val newVal = !mutableUiState.value.restartAppsOnSpoof
    settingsRepository.restartAppsOnSpoof = newVal
    mutableUiState.update { it.copy(restartAppsOnSpoof = newVal) }
}

private fun MainViewModel.syncMockSettings() {
    if (!mutableUiState.value.isSpoofingActive) return
    val state = mutableUiState.value
    viewModelScope.launch {
        locationRepository.patchConfig {
            it.copy(
                mockWifi = state.simulatedWifi,
                mockCell = state.simulatedCell,
                mockBluetooth = state.simulatedBluetooth,
                enableJitter = state.enableJitter,
            )
        }
    }
}

private const val COLLECTION_PAUSE_MS = 90_000L

internal fun MainViewModel.toggleContinuousScanning() {
    val state = mutableUiState.value
    if (
        state.isStoppingCollection ||
            state.pendingCollectionLocations.isNotEmpty() ||
            state.pendingCollectionRoute != null
    )
        return
    if (state.isSpoofingActive) {
        AppSnackbar.show(context.getString(R.string.stop_spoofing_before_scan))
        return
    }

    if (state.isContinuousScanning) {
        mutableUiState.update { it.copy(isContinuousScanning = false, isStoppingCollection = true) }
        continuousScanJob?.cancel()
        return
    }

    if (
        state.isRouteCollection &&
            (state.isDrawingCollectionRoute || state.collectionRoutePoints.size < 2)
    )
        return

    if (!hasLocationPermission()) {
        AppSnackbar.show(context.getString(R.string.location_permission_denied), long = true)
        return
    }

    mutableUiState.update {
        it.copy(
            isContinuousScanning = true,
            collectionIssue = null,
            scannedPointCount = 0,
            scannedWifiCount = 0,
            scannedCellCount = 0,
            scannedBluetoothCount = 0,
        )
    }
    locationRepository.startCollectionService(context)
    continuousScanJob =
        viewModelScope.launch(Dispatchers.IO) {
            val saved = linkedMapOf<Long, CompleteLocation>()
            var routeId: Long? = null
            var cycleStart = SystemClock.elapsedRealtime()
            try {
                while (isActive) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - cycleStart > COLLECTION_PAUSE_MS) {
                        AppSnackbar.show(
                            context.getString(R.string.collection_paused_by_system),
                            long = true,
                        )
                    }
                    cycleStart = now
                    val realLoc = fetchRealLocation(context)
                    val insideRoute =
                        !state.isRouteCollection ||
                            (realLoc != null &&
                                PolylineCoverage.distanceMeters(
                                    CoordinateUtils.LatLng(realLoc.first, realLoc.second),
                                    state.collectionRoutePoints.map {
                                        CoordinateUtils.LatLng(it.lat, it.lng)
                                    },
                                ) <= EnvironmentResolver.COVERAGE_RADIUS_M)
                    mutableUiState.update {
                        it.copy(
                            collectionIssue =
                                when {
                                    realLoc == null -> CollectionIssue.NO_LOCATION
                                    !insideRoute -> CollectionIssue.OFF_ROUTE
                                    else -> null
                                }
                        )
                    }
                    if (realLoc != null && insideRoute) {
                        val lat = realLoc.first
                        val lng = realLoc.second
                        withContext(NonCancellable) {
                            if (state.isRouteCollection && routeId == null) {
                                routeId =
                                    environmentDao.insertCollectionRoute(
                                        CollectionRouteRecord(
                                            name =
                                                context.getString(
                                                    R.string.collection_route_default_name,
                                                    SimpleDateFormat(
                                                            "MM-dd HH:mm",
                                                            Locale.getDefault(),
                                                        )
                                                        .format(Date()),
                                                ),
                                            pointsJson =
                                                Json.encodeToString(state.collectionRoutePoints),
                                            halfWidthM = EnvironmentResolver.COVERAGE_RADIUS_M,
                                        )
                                    )
                            }
                            val environment =
                                SignalEnvironment(
                                    wifi = environmentScanner.scanWifi(),
                                    cells = environmentScanner.scanCell(),
                                    bluetooth = environmentScanner.scanBluetooth(),
                                )
                            val id =
                                saveEnvironmentData(
                                    lat,
                                    lng,
                                    environment,
                                    mergeNearby = true,
                                    collectionRouteId = routeId,
                                )
                            environmentDao.getCompleteLocationById(id)?.let { saved[id] = it }
                            val counts = EnvironmentResolver.signalCounts(saved.values.toList())
                            mutableUiState.update {
                                it.copy(
                                    scannedPointCount = saved.size,
                                    scannedWifiCount = counts.wifi,
                                    scannedCellCount = counts.cell,
                                    scannedBluetoothCount = counts.bluetooth,
                                )
                            }
                        }
                    }
                    delay(10_000)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("LocationSpoofer", "Continuous scanning failed", error)
                withContext(Dispatchers.Main) {
                    AppSnackbar.show(
                        context.getString(R.string.collection_save_failed),
                        long = true,
                    )
                }
            } finally {
                withContext(NonCancellable) {
                    locationRepository.stopCollectionService(context)
                    val savedRoute = routeId?.let { id ->
                        if (saved.isEmpty()) {
                            environmentDao.deleteCollectionRoute(id)
                            null
                        } else
                            runCatching { environmentDao.getCollectionRoute(id)?.route }.getOrNull()
                    }
                    withContext(Dispatchers.Main) {
                        val requestedStop = mutableUiState.value.isStoppingCollection
                        continuousScanJob = null
                        mutableUiState.update {
                            it.copy(
                                isContinuousScanning = false,
                                isStoppingCollection = false,
                                collectionIssue = null,
                                pendingCollectionLocations =
                                    if (routeId == null)
                                        saved.values.map { record -> record.location }
                                    else emptyList(),
                                pendingCollectionRoute = savedRoute,
                                collectionRoutePoints =
                                    if (savedRoute != null) emptyList()
                                    else it.collectionRoutePoints,
                                isDrawingCollectionRoute =
                                    it.isDrawingCollectionRoute || savedRoute != null,
                            )
                        }
                        if (requestedStop && saved.isEmpty()) {
                            AppSnackbar.show(
                                context.getString(R.string.collection_no_saved_points),
                                long = true,
                            )
                        }
                    }
                }
            }
        }
}

internal fun MainViewModel.skipCollectionInfo() {
    if (mutableUiState.value.isSavingCollectionInfo) return
    mutableUiState.update {
        it.copy(pendingCollectionLocations = it.pendingCollectionLocations.drop(1))
    }
}

internal fun MainViewModel.saveCollectionInfo(locationId: Long, placeName: String, remark: String) {
    val state = mutableUiState.value
    if (
        state.isSavingCollectionInfo ||
            state.pendingCollectionLocations.firstOrNull()?.id != locationId
    )
        return
    mutableUiState.update { it.copy(isSavingCollectionInfo = true) }
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                environmentDao.updateBasicInfo(locationId, placeName.trim(), remark.trim())
            }
            mutableUiState.update {
                it.copy(
                    isSavingCollectionInfo = false,
                    pendingCollectionLocations = it.pendingCollectionLocations.drop(1),
                    pinnedLocationName =
                        if (it.pinnedCollectedLocationId == locationId) {
                            placeName
                                .trim()
                                .ifBlank { remark.trim() }
                                .ifBlank { it.pinnedLocationName }
                        } else it.pinnedLocationName,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            mutableUiState.update { it.copy(isSavingCollectionInfo = false) }
            AppSnackbar.show(context.getString(R.string.collection_info_save_failed), long = true)
        }
    }
}
