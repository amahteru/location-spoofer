package io.github.amahteru.locationspoofer.viewmodel

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.CancellationSignal
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.displayName
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.EnvironmentResolver
import io.github.amahteru.locationspoofer.model.SignalEnvironment
import io.github.amahteru.locationspoofer.model.WifiAccessPoint
import io.github.amahteru.locationspoofer.model.WifiEnvironment
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.utils.CoordinateUtils
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import io.github.amahteru.locationspoofer.utils.GeoMath
import io.github.amahteru.locationspoofer.utils.MacVendorHelper
import kotlin.coroutines.resume
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.update

private fun oneShotLocationOption() =
    AMapLocationClientOption().apply {
        locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
        isOnceLocation = true
        isNeedAddress = false
        isLocationCacheEnable = false
    }

internal fun MainViewModel.hasLocationPermission(): Boolean =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

internal fun MainViewModel.fetchCurrentLocation(
    ctx: Context,
    onLocated: ((Double, Double) -> Unit)? = null,
) {
    viewModelScope.launch {
        val (lat, lng) =
            fetchRealLocation(ctx)
                ?: run {
                    if (onLocated != null) {
                        val reason =
                            if (hasLocationPermission()) R.string.location_unavailable
                            else R.string.location_permission_denied
                        AppSnackbar.show(ctx.getString(reason), long = true)
                    }
                    return@launch
                }
        mutableUiState.update {
            if (it.longitudeInput.isNotEmpty() && it.latitudeInput.isNotEmpty()) it
            else
                it.copy(
                    latitudeInput = CoordinateUtils.format(lat),
                    longitudeInput = CoordinateUtils.format(lng),
                    showCoordinateError = false,
                )
        }
        onLocated?.invoke(lat, lng)
    }
}

internal suspend fun MainViewModel.fetchRealLocation(ctx: Context): Pair<Double, Double>? {
    val amapResult =
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Pair<Double, Double>?> { cont ->
                val client =
                    try {
                        AMapLocationClient(ctx.applicationContext)
                    } catch (error: Exception) {
                        cont.resume(null)
                        return@suspendCancellableCoroutine
                    }
                fun closeClient() {
                    runCatching {
                        client.stopLocation()
                        client.onDestroy()
                    }
                }
                cont.invokeOnCancellation { closeClient() }
                client.setLocationOption(oneShotLocationOption())
                client.setLocationListener { location ->
                    closeClient()
                    if (cont.isActive) {
                        cont.resume(
                            if (location != null && location.errorCode == 0) {
                                location.latitude to location.longitude
                            } else null
                        )
                    }
                }
                if (cont.isActive) client.startLocation() else closeClient()
            }
        }
    return amapResult ?: fetchNativeLocation(ctx)
}

@SuppressLint("MissingPermission")
private suspend fun fetchNativeLocation(ctx: Context): Pair<Double, Double>? =
    suspendCancellableCoroutine { cont ->
        val locationManager = ctx.getSystemService(LocationManager::class.java)
        val cancellation = CancellationSignal()
        cont.invokeOnCancellation { cancellation.cancel() }
        val provider =
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                LocationManager.NETWORK_PROVIDER
            else LocationManager.GPS_PROVIDER
        try {
            locationManager.getCurrentLocation(provider, cancellation, ctx.mainExecutor) { location
                ->
                if (cont.isActive)
                    cont.resume(
                        location?.let {
                            val (lat, lng) = CoordinateUtils.wgs84ToGcj02(it.latitude, it.longitude)
                            lat to lng
                        }
                    )
            }
        } catch (e: Exception) {
            Log.w("LocationSpoofer", "Native location request failed", e)
            if (cont.isActive) cont.resume(null)
        }
    }

internal fun MainViewModel.evaluateMockCapabilities() {
    mockCapabilitiesJob?.cancel()
    val state = mutableUiState.value
    val lat = state.latitudeInput.toDoubleOrNull()
    val lng = state.longitudeInput.toDoubleOrNull()

    if (lat == null || lng == null) {
        mutableUiState.update {
            it.copy(
                canMockWifi = false,
                canMockCell = false,
                canMockBluetooth = false,
                collectedEnvironment = SignalEnvironment(),
            )
        }
        return
    }

    mockCapabilitiesJob = viewModelScope.launch {
        evaluateMockCapabilitiesSuspend(lat, lng)
    }
}

internal fun MainViewModel.selectCollectedLocation(locationId: Long, announce: Boolean = false) {
    viewModelScope.launch {
        val record =
            withContext(Dispatchers.IO) {
                environmentDao.getCompleteLocationById(locationId)
            }
        if (record != null) {
            pinnedLocationRecordId = locationId
            val name = record.location.displayName()
            mutableUiState.update {
                it.copy(
                    selectedCollectionRouteId = null,
                    pinnedCollectedLocationId = locationId,
                    pinnedLocationName = name,
                )
            }
            selectPoint(record.location.lat, record.location.lng)
            if (announce)
                AppSnackbar.show(context.getString(R.string.pinned_collected_location_toast, name))
        }
    }
}

internal fun MainViewModel.clearPinnedCollectedLocation() {
    pinnedLocationRecordId = null
    mutableUiState.update {
        it.copy(
            pinnedCollectedLocationId = null,
            pinnedLocationName = null,
        )
    }
    evaluateMockCapabilities()
}

internal suspend fun MainViewModel.evaluateMockCapabilitiesSuspend(
    lat: Double,
    lng: Double,
    fromDatabase: Boolean = false,
) {
    val currentPinnedId = pinnedLocationRecordId
    var pinnedRecord: CompleteLocation? = null

    if (currentPinnedId != null) {
        val pinned =
            withContext(Dispatchers.IO) {
                environmentDao.getCompleteLocationById(currentPinnedId)
            }
        if (pinned != null) {
            val distToPinned =
                GeoMath.distance(LatLng(lat, lng), LatLng(pinned.location.lat, pinned.location.lng))
            if (distToPinned <= EnvironmentResolver.COVERAGE_RADIUS_M) {
                pinnedRecord = pinned
            } else {
                pinnedLocationRecordId = null
                withContext(Dispatchers.Main) {
                    mutableUiState.update {
                        it.copy(
                            pinnedCollectedLocationId = null,
                            pinnedLocationName = null,
                        )
                    }
                }
            }
        } else {
            pinnedLocationRecordId = null
            withContext(Dispatchers.Main) {
                mutableUiState.update {
                    it.copy(
                        pinnedCollectedLocationId = null,
                        pinnedLocationName = null,
                    )
                }
            }
        }
    }

    val records =
        if (fromDatabase) {
            withContext(Dispatchers.IO) {
                EnvironmentResolver.recordsAt(
                    environmentDao.getAllCompleteLocations(),
                    environmentDao.getCollectionRoutes(),
                    lat,
                    lng,
                    mutableUiState.value.selectedCollectionRouteId,
                )
            }
        } else {
            environmentRecordsAt(lat, lng)
        }
    val validRecords = records.toMutableList()

    if (pinnedRecord != null) {
        validRecords.removeAll { it.location.id == pinnedRecord.location.id }
        validRecords.add(0, pinnedRecord)
    }

    withContext(Dispatchers.Main) {
        val current = mutableUiState.value
        if (
            current.latitudeInput.toDoubleOrNull() != lat ||
                current.longitudeInput.toDoubleOrNull() != lng
        ) {
            return@withContext
        }
        applyEnvironment(validRecords, lat, lng)
    }
}

internal fun MainViewModel.applyEnvironment(
    records: List<CompleteLocation>,
    lat: Double,
    lng: Double,
) {
    val environment = EnvironmentResolver.resolve(records, lat, lng, pinnedLocationRecordId)
    mutableUiState.update {
        it.withMockCapabilities(records).copy(collectedEnvironment = environment)
    }
}

internal fun AppState.withMockCapabilities(records: List<CompleteLocation>): AppState =
    copy(
        canMockWifi = EnvironmentResolver.hasWifi(records),
        canMockCell = EnvironmentResolver.hasCell(records),
        canMockBluetooth = EnvironmentResolver.hasBluetooth(records),
    )

internal suspend fun MainViewModel.fetchMissingEnvironment(
    lat: Double,
    lng: Double,
    mockWifi: Boolean,
    mockCell: Boolean,
): Boolean {
    val records = environmentRecordsAt(lat, lng)
    val wifiSaved =
        mockWifi && !EnvironmentResolver.hasWifi(records) && fetchWifiFromWigleSync(lat, lng)
    val cellSaved =
        mockCell && !EnvironmentResolver.hasCell(records) && fetchCellFromOpenCellIdSync(lat, lng)
    return wifiSaved || cellSaved
}

private fun MainViewModel.importRemark(lat: Double, lng: Double): String =
    "${context.getString(R.string.lat_lng_format_prefix)} (${CoordinateUtils.displayText(lat, lng)})"

private suspend fun MainViewModel.fetchWifiFromWigleSync(lat: Double, lng: Double): Boolean {
    val token = settingsRepository.getWigleApiToken()
    if (token.isBlank()) return false

    val wgs84 = CoordinateUtils.gcj02ToWgs84(lat, lng)
    return try {
        val networks = wifiRepository.fetchWifiData(wgs84.lat, wgs84.lng, token)
        if (networks.isEmpty()) return false

        val nearby = networks.mapIndexed { i, ap ->
            WifiAccessPoint(
                bssid = ap.bssid,
                ssid = ap.ssid,
                vendor = MacVendorHelper.getVendor(ap.bssid),
                level = -50 - (i * 2),
                capabilities = "[WPA2-PSK-CCMP][ESS]",
                frequency = MacVendorHelper.channelToFrequency(ap.channel),
            )
        }

        withContext(Dispatchers.IO) {
            saveEnvironmentData(
                lat,
                lng,
                SignalEnvironment(wifi = WifiEnvironment(nearby = nearby)),
                placeName = context.getString(R.string.wigle_import),
                remark = importRemark(lat, lng),
            )
        }
        true
    } catch (e: Exception) {
        Log.w("LocationSpoofer", "WiGLE fetch failed", e)
        AppSnackbar.show(context.getString(R.string.wigle_fetch_failed), long = true)
        false
    }
}

private suspend fun MainViewModel.fetchCellFromOpenCellIdSync(lat: Double, lng: Double): Boolean {
    val token = settingsRepository.getOpencellidApiToken()
    if (token.isBlank()) return false

    val wgs84 = CoordinateUtils.gcj02ToWgs84(lat, lng)
    return try {
        val cells = opencellidClient.fetchCellData(wgs84.lat, wgs84.lng, token)
        if (cells.isEmpty()) return false

        withContext(Dispatchers.IO) {
            saveEnvironmentData(
                lat,
                lng,
                SignalEnvironment(cells = cells),
                placeName = context.getString(R.string.opencellid_import),
                remark = importRemark(lat, lng),
            )
        }
        true
    } catch (e: Exception) {
        Log.w("LocationSpoofer", "OpenCellID fetch failed", e)
        AppSnackbar.show(context.getString(R.string.opencellid_fetch_failed), long = true)
        false
    }
}
