package io.github.amahteru.locationspoofer.viewmodel

import android.app.LocaleManager
import android.os.LocaleList
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.model.*
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.screen.spoofing.SpoofingIntent
import io.github.amahteru.locationspoofer.utils.AltitudeModel
import io.github.amahteru.locationspoofer.utils.XposedModuleStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

@OptIn(kotlinx.coroutines.FlowPreview::class)
internal fun MainViewModel.initialize() {
    viewModelScope.launch {
        var lastShown = 0L
        locationRepository.configWriteFailures.collect {
            val now = System.currentTimeMillis()
            if (now - lastShown < 10_000L) return@collect
            lastShown = now
            AppSnackbar.show(context.getString(R.string.config_write_failed), long = true)
        }
    }
    viewModelScope.launch(Dispatchers.IO) {
        val root = locationRepository.recoverAfterBoot(context)
        motionController.syncFromSpoofingStateIfIdle()

        val restoredPosition = when {
            settingsRepository.isSpoofingActive -> settingsRepository.lastSpoofedLat to settingsRepository.lastSpoofedLng
            settingsRepository.keepLastMapPosition -> settingsRepository.getLastMapPosition()
            else -> null
        }
        mutableUiState.update {
            it.copy(
                isInitializing = false,
                hasRootAccess = root,
                isSpoofingActive = settingsRepository.isSpoofingActive,
                latitudeInput = restoredPosition?.first ?: it.latitudeInput,
                longitudeInput = restoredPosition?.second ?: it.longitudeInput,
                routePlanStage = RoutePlanStage.IDLE,
                amapApiKey = settingsRepository.getAmapApiKey(),
                baiduApiKey = settingsRepository.getBaiduApiKey(),
                googleApiKey = settingsRepository.getGoogleApiKey(),
                appSha1 = getAppSignatureSHA1()
            )
        }
        if (restoredPosition == null) {
            fetchCurrentLocation(context)
        }
        withContext(Dispatchers.Main) { evaluateMockCapabilities() }
    }

    observeMotionController()

    viewModelScope.launch {
        combine(environmentLocations, collectionRoutes) { locations, routes -> locations to routes }.collect {
            evaluateMockCapabilities()
        }
    }

    viewModelScope.launch {
        mutableUiState
            .map { it.latitudeInput to it.longitudeInput }
            .distinctUntilChanged()
            .sample(2_000)
            .collect { (lat, lng) ->
                if (lat.toDoubleOrNull() != null && lng.toDoubleOrNull() != null) {
                    settingsRepository.setLastMapPosition(lat, lng)
                }
            }
    }

    viewModelScope.launch {
        XposedModuleStatus.isModuleActive.collect { active ->
            mutableUiState.update {
                it.copy(
                    isLSPosedActive = active
                )
            }
        }
    }

    viewModelScope.launch {
        locationRepository.getSavedRoutes().collect { entities ->
            val routes = entities.map { entity ->
                val points = mutableListOf<RoutePoint>()
                try {
                    val arr = org.json.JSONArray(entity.pointsJson)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        points.add(RoutePoint(obj.getDouble("lat"), obj.getDouble("lng")))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                SavedRoute(entity.name, points, entity.id)
            }
            mutableUiState.update { it.copy(savedRoutes = routes) }
        }
    }
}

internal fun MainViewModel.setMapType(type: AppMapType) {
    settingsRepository.setMapType(type.name)
    mutableUiState.update { it.copy(mapType = type) }
}

internal fun MainViewModel.setMapEngine(engine: MapEngine) {
    settingsRepository.setMapEngine(engine.name)
    mutableUiState.update { it.copy(mapEngine = engine) }
}

internal fun MainViewModel.testRootSetup() {
    viewModelScope.launch(Dispatchers.IO) {
        mutableUiState.update { it.copy(isTestingRootSetup = true) }
        val result = locationRepository.testRootSetup()
        mutableUiState.update { it.copy(isTestingRootSetup = false, rootSetupTestResult = result) }
    }
}

internal fun MainViewModel.dismissRootSetupTestResult() {
    mutableUiState.update { it.copy(rootSetupTestResult = null) }
}

internal fun MainViewModel.requestRestartHookedApps() {
    mutableUiState.update { it.copy(hookedAppsToRestart = lsposedManager.getHookedApps(context)) }
}

internal fun MainViewModel.dismissRestartHookedAppsDialog() {
    mutableUiState.update { it.copy(hookedAppsToRestart = null) }
}

internal fun MainViewModel.confirmRestartHookedApps(onDone: (Int) -> Unit = {}) {
    val apps = mutableUiState.value.hookedAppsToRestart ?: return
    mutableUiState.update { it.copy(isRestartingHookedApps = true, hookedAppsToRestart = null) }
    viewModelScope.launch(Dispatchers.IO) {
        locationRepository.checkRootAccess()
        locationRepository.forceStopApps(apps.map { it.packageName })
        mutableUiState.update { it.copy(isRestartingHookedApps = false) }
        withContext(Dispatchers.Main) { onDone(apps.size) }
    }
}

internal fun MainViewModel.selectLanguage(languageCode: String) {
    context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(languageCode)
    settingsRepository.setLanguageSet(true)
    mutableUiState.update { it.copy(isLanguageSet = true) }
}

internal fun MainViewModel.recheckRootAccess(onResult: (Boolean) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        val root = locationRepository.checkRootAccess()
        mutableUiState.update { it.copy(hasRootAccess = root) }
        withContext(Dispatchers.Main) { onResult(root) }
    }
}

internal fun MainViewModel.getBlockedPermissions(): Set<String> = settingsRepository.getBlockedPermissions()

internal fun MainViewModel.setBlockedPermissions(value: Set<String>) = settingsRepository.setBlockedPermissions(value)

internal fun MainViewModel.completePermissionSetup() {
    settingsRepository.setPermissionSetupDone(true)
    mutableUiState.update { it.copy(isPermissionSetupDone = true) }
}

fun MainViewModel.getSavedLanguage(): String =
    context.getSystemService(LocaleManager::class.java).applicationLocales.get(0)?.language.orEmpty()

internal fun MainViewModel.setAltitude(altitude: String) {
    settingsRepository.altitude = altitude
    mutableUiState.update { it.copy(altitudeInput = altitude) }
}

internal fun MainViewModel.setAltitudeVariation(meters: Int) {
    val value = meters.coerceIn(0, AltitudeModel.MAX_VARIATION_M)
    settingsRepository.altitudeVariationM = value
    mutableUiState.update { it.copy(altitudeVariationM = value) }
}

internal fun MainViewModel.setSatelliteCount(count: String) {
    settingsRepository.satelliteCount = count
    mutableUiState.update { it.copy(satelliteCountInput = count) }
}

internal fun MainViewModel.normalizeCellArrayForStorage(cellsArray: org.json.JSONArray): org.json.JSONArray {
    val formattedCells = org.json.JSONArray()
    for (i in 0 until cellsArray.length()) {
        val cell = cellsArray.optJSONObject(i) ?: continue
        val area = cellArea(cell)
        val identity = cellIdentity(cell)
        if (area <= 0 || identity <= 0) {
            continue
        }

        val type = normalizeCellType(cell.optString("type", cell.optString("radio", "LTE")))
        val cellObj = org.json.JSONObject().apply {
            put("type", type)
            put("radio", cell.optString("radio", type))
            put("mcc", positiveCellInt(cell, "mcc", default = 460))
            put("mnc", positiveCellInt(cell, "mnc", "net", default = 0))
            put("tac", area)
            put("lac", area)
            put("ci", identity)
            put("cid", identity)
            put("cellid", identity)
            put(
                "pci",
                positiveCellInt(cell, "pci", default = (identity % 504).coerceIn(0, 503))
            )
            put("dbm", cellSignalDbm(cell, i))
            put("isRegistered", cell.optBoolean("isRegistered", i == 0))
        }
        formattedCells.put(cellObj)
    }
    return formattedCells
}

internal fun MainViewModel.normalizeCellType(rawType: String): String {
    return when (rawType.uppercase(Locale.US)) {
        "GSM" -> "GSM"
        "UMTS", "WCDMA" -> "WCDMA"
        "NR", "NR5G", "5G" -> "NR"
        "CDMA" -> "CDMA"
        else -> "LTE"
    }
}

internal fun MainViewModel.cellArea(cell: org.json.JSONObject): Int =
    positiveCellInt(cell, "tac", "lac", "area", default = 0)

internal fun MainViewModel.cellIdentity(cell: org.json.JSONObject): Int =
    positiveCellInt(cell, "ci", "cid", "cellid", "cell", default = 0)

internal fun MainViewModel.positiveCellInt(cell: org.json.JSONObject, vararg keys: String, default: Int): Int {
    for (key in keys) {
        if (!cell.has(key) || cell.isNull(key)) continue
        val value = cell.optInt(key, Int.MIN_VALUE)
        if (value > 0) return value
        val parsed = cell.optString(key).toIntOrNull()
        if (parsed != null && parsed > 0) return parsed
    }
    return default
}

internal fun MainViewModel.cellSignalDbm(cell: org.json.JSONObject, index: Int): Int {
    val direct = cell.optInt("dbm", Int.MIN_VALUE)
    if (direct in -140..-40) return direct
    val average = cell.optInt("averageSignalStrength", Int.MIN_VALUE)
    if (average in -140..-40) return average
    val signal = cell.optInt("signal", Int.MIN_VALUE)
    if (signal in -140..-40) return signal
    return (-70 - index * 3).coerceAtLeast(-110)
}

@android.annotation.SuppressLint("MissingPermission")

internal fun MainViewModel.setAmapApiKey(key: String) {
    settingsRepository.setAmapApiKey(key)
    mutableUiState.update { it.copy(amapApiKey = key) }
}

internal fun MainViewModel.setBaiduApiKey(key: String) {
    settingsRepository.setBaiduApiKey(key)
    mutableUiState.update { it.copy(baiduApiKey = key) }
}

internal fun MainViewModel.setGoogleApiKey(key: String) {
    settingsRepository.setGoogleApiKey(key)
    mutableUiState.update { it.copy(googleApiKey = key) }
}

internal fun MainViewModel.setWigleApiToken(token: String) {
    settingsRepository.setWigleApiToken(token)
    mutableUiState.update { it.copy(wigleToken = token) }
}

internal fun MainViewModel.setOpencellidApiToken(token: String) {
    settingsRepository.setOpencellidApiToken(token)
    mutableUiState.update { it.copy(opencellidToken = token) }
}

private fun MainViewModel.getAppSignatureSHA1(): String {
    try {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.PackageInfoFlags.of(
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES.toLong()
            )
        )
        val signatures = info.signingInfo?.apkContentsSigners ?: return "Unknown"
        if (signatures.isEmpty()) return "Unknown"
        val cert = signatures[0].toByteArray()
        val md = java.security.MessageDigest.getInstance("SHA1")
        val publicKey = md.digest(cert)
        val hexString = StringBuilder()
        for (b in publicKey) {
            val appendString = Integer.toHexString(0xFF and b.toInt())
            if (appendString.length == 1) hexString.append("0")
            hexString.append(appendString)
            hexString.append(":")
        }
        return hexString.toString().dropLast(1).uppercase()
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return "Unknown"
}

internal fun MainViewModel.handleSpoofingIntent(intent: SpoofingIntent) {
    when (intent) {
        is SpoofingIntent.SetSaveDialogVisible -> mutableSpoofingUiState.update {
            it.copy(
                showSaveDialog = intent.visible
            )
        }

        is SpoofingIntent.SetSavedLocationsVisible -> mutableSpoofingUiState.update {
            it.copy(
                showSavedLocationsDialog = intent.visible
            )
        }

        is SpoofingIntent.SetMapTypeDialogVisible -> mutableSpoofingUiState.update {
            it.copy(
                showMapTypeDialog = intent.visible
            )
        }

        is SpoofingIntent.SetCustomCoordDialogVisible -> mutableSpoofingUiState.update {
            it.copy(
                showCustomCoordDialog = intent.visible
            )
        }

        is SpoofingIntent.SetStartSpoofingDialogVisible -> {
            mutableSpoofingUiState.update { it.copy(showStartSpoofingDialog = intent.visible) }
        }


        is SpoofingIntent.ConfirmMapPoint -> {
            mapMoveJob?.cancel()
            confirmMapPoint(intent.lat, intent.lng)
        }

        is SpoofingIntent.MapPointMoved -> {
            val now = System.currentTimeMillis()
            if (now - lastMapMoveTime > 500) {
                lastMapMoveTime = now
                confirmMapPoint(intent.lat, intent.lng, isDragging = true)
            } else {
                mapMoveJob?.cancel()
                mapMoveJob = viewModelScope.launch {
                    delay(500 - (now - lastMapMoveTime))
                    lastMapMoveTime = System.currentTimeMillis()
                    confirmMapPoint(intent.lat, intent.lng, isDragging = true)
                }
            }
        }
    }
}
