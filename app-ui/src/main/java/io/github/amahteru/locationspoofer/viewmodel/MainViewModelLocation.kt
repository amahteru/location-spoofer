package io.github.amahteru.locationspoofer.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.displayName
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
import java.util.*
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

internal fun MainViewModel.fetchCurrentLocation(
    ctx: Context,
    forceCallback: ((Double, Double) -> Unit)? = null,
) {
    viewModelScope.launch(Dispatchers.Main) {
        val client =
            try {
                AMapLocationClient(ctx.applicationContext)
            } catch (e: Exception) {
                fallbackToNativeLocation(ctx, forceCallback, true)
                return@launch
            }
        client.setLocationOption(oneShotLocationOption())
        client.setLocationListener { loc ->
            if (loc != null && loc.errorCode == 0) {
                if (
                    mutableUiState.value.longitudeInput.isEmpty() ||
                        mutableUiState.value.latitudeInput.isEmpty()
                ) {
                    mutableUiState.update {
                        it.copy(
                            latitudeInput = CoordinateUtils.format(loc.latitude),
                            longitudeInput = CoordinateUtils.format(loc.longitude),
                            showCoordinateError = false,
                        )
                    }
                }
                forceCallback?.invoke(loc.latitude, loc.longitude)
            } else {
                fallbackToNativeLocation(ctx, forceCallback, true)
            }
            client.stopLocation()
            client.onDestroy()
        }
        client.startLocation()
    }
}

@SuppressLint("MissingPermission")
private fun MainViewModel.fallbackToNativeLocation(
    ctx: Context,
    forceCallback: ((Double, Double) -> Unit)?,
    convertToGcj: Boolean,
) {
    try {
        val locationManager = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider =
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                LocationManager.NETWORK_PROVIDER
            } else {
                LocationManager.GPS_PROVIDER
            }

        locationManager.getCurrentLocation(provider, null, ctx.mainExecutor) { location ->
            if (location != null) applyNativeLocation(ctx, location, forceCallback, convertToGcj)
            else if (forceCallback != null)
                AppSnackbar.show(ctx.getString(R.string.location_unavailable), long = true)
        }
    } catch (e: SecurityException) {
        if (forceCallback != null) {
            AppSnackbar.show(ctx.getString(R.string.location_permission_denied), long = true)
        }
    } catch (e: Exception) {
        Log.w("LocationSpoofer", "Native location request failed", e)
    }
}

private fun MainViewModel.applyNativeLocation(
    ctx: Context,
    location: Location,
    forceCallback: ((Double, Double) -> Unit)?,
    convertToGcj: Boolean,
) {
    var finalLat = location.latitude
    var finalLng = location.longitude

    if (convertToGcj) {
        val converter =
            com.amap.api.maps.CoordinateConverter(ctx).apply {
                from(com.amap.api.maps.CoordinateConverter.CoordType.GPS)
                coord(com.amap.api.maps.model.LatLng(location.latitude, location.longitude))
            }
        val gcj = converter.convert()
        finalLat = gcj.latitude
        finalLng = gcj.longitude
    }

    if (
        mutableUiState.value.longitudeInput.isEmpty() ||
            mutableUiState.value.latitudeInput.isEmpty()
    ) {
        mutableUiState.update {
            it.copy(
                latitudeInput = CoordinateUtils.format(finalLat),
                longitudeInput = CoordinateUtils.format(finalLng),
                showCoordinateError = false,
            )
        }
    }
    forceCallback?.invoke(finalLat, finalLng)
}

internal suspend fun MainViewModel.fetchRealLocationSilent(ctx: Context): Pair<Double, Double>? {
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
    return amapResult ?: fallbackToNativeLocationSilent(ctx, true)
}

@SuppressLint("MissingPermission")
private suspend fun MainViewModel.fallbackToNativeLocationSilent(
    ctx: Context,
    convertToGcj: Boolean,
): Pair<Double, Double>? =
    withTimeoutOrNull(5_000) {
        suspendCancellableCoroutine { cont ->
            val locationManager = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val cancellation = CancellationSignal()
            cont.invokeOnCancellation { cancellation.cancel() }
            try {
                val provider =
                    when {
                        locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                            LocationManager.NETWORK_PROVIDER
                        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                            LocationManager.GPS_PROVIDER
                        else -> {
                            cont.resume(null)
                            return@suspendCancellableCoroutine
                        }
                    }
                val lastLocation = locationManager.getLastKnownLocation(provider)
                if (lastLocation != null) {
                    cont.resume(getNativeConverted(ctx, lastLocation, convertToGcj))
                    return@suspendCancellableCoroutine
                }
                locationManager.getCurrentLocation(provider, cancellation, ctx.mainExecutor) {
                    location ->
                    if (cont.isActive)
                        cont.resume(location?.let { getNativeConverted(ctx, it, convertToGcj) })
                }
            } catch (error: Exception) {
                cancellation.cancel()
                if (cont.isActive) cont.resume(null)
            }
        }
    }

private fun MainViewModel.getNativeConverted(
    ctx: Context,
    location: Location,
    convertToGcj: Boolean,
): Pair<Double, Double> {
    var finalLat = location.latitude
    var finalLng = location.longitude
    if (convertToGcj) {
        val converter =
            com.amap.api.maps.CoordinateConverter(ctx).apply {
                from(com.amap.api.maps.CoordinateConverter.CoordType.GPS)
                coord(com.amap.api.maps.model.LatLng(location.latitude, location.longitude))
            }
        val gcj = converter.convert()
        finalLat = gcj.latitude
        finalLng = gcj.longitude
    }
    return Pair(finalLat, finalLng)
}

internal fun MainViewModel.updateLongitude(value: String) {
    if (isValidCoord(value)) {
        mutableUiState.update { it.copy(longitudeInput = value, showCoordinateError = false) }
        evaluateMockCapabilities()
    }
}

internal fun MainViewModel.updateLatitude(value: String) {
    if (isValidCoord(value)) {
        mutableUiState.update { it.copy(latitudeInput = value, showCoordinateError = false) }
        evaluateMockCapabilities()
    }
}

private fun MainViewModel.isValidCoord(value: String): Boolean {
    if (value.isEmpty() || value == "-") return true
    return value.toDoubleOrNull() != null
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
                    latitudeInput = record.location.lat.toString(),
                    longitudeInput = record.location.lng.toString(),
                    selectedCollectionRouteId = null,
                    pinnedCollectedLocationId = locationId,
                    pinnedLocationName = name,
                )
            }
            evaluateMockCapabilitiesSuspend(record.location.lat, record.location.lng)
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
        it.copy(
            canMockWifi = EnvironmentResolver.hasWifi(records),
            canMockCell = EnvironmentResolver.hasCell(records),
            canMockBluetooth = EnvironmentResolver.hasBluetooth(records),
            collectedEnvironment = environment,
        )
    }
}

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
    String.format(
        Locale.US,
        "%s (%.6f, %.6f)",
        context.getString(R.string.lat_lng_format_prefix),
        lng,
        lat,
    )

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
                channel = ap.channel,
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
