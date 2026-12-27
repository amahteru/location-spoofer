package io.github.amahteru.locationspoofer.viewmodel

import android.app.LocaleManager
import android.content.pm.PackageManager
import android.os.LocaleList
import android.util.Log
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.model.*
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.utils.AltitudeModel
import io.github.amahteru.locationspoofer.utils.CoordinateUtils
import io.github.amahteru.locationspoofer.utils.SettingsManager
import io.github.amahteru.locationspoofer.utils.XposedModuleStatus
import java.security.MessageDigest
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal fun AppState.withSettings(settings: SettingsManager): AppState =
    copy(
        savedLocations = settings.getSavedLocations(),
        mockWifi = settings.mockWifi,
        mockCell = settings.mockCell,
        mockBluetooth = settings.mockBluetooth,
        enableJitter = settings.enableJitter,
        restartAppsOnSpoof = settings.restartAppsOnSpoof,
        altitudeInput = settings.altitude,
        altitudeVariationM = settings.altitudeVariationM,
        satelliteCountInput = settings.satelliteCount,
        realismLevel = settings.realismLevel,
        speedFluctuationPct = settings.speedFluctuationPct,
        stepSimulationEnabled = settings.stepSimulationEnabled,
        keepLastMapPosition = settings.keepLastMapPosition,
        mapType = AppMapType.entries.find { it.name == settings.mapType } ?: mapType,
        mapEngine = MapEngine.entries.find { it.name == settings.mapEngine } ?: mapEngine,
        amapApiKey = settings.amapApiKey,
        baiduApiKey = settings.baiduApiKey,
        googleApiKey = settings.googleApiKey,
        wigleToken = settings.wigleApiToken,
        opencellidToken = settings.opencellidApiToken,
    )

@OptIn(FlowPreview::class)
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
        val wasActive = locationRepository.activeConfig() != null
        val root = locationRepository.recoverAfterBoot(context)
        val activeConfig = locationRepository.activeConfig()
        if (wasActive && activeConfig == null) motionController.onStopped()

        val restoredPosition =
            when {
                activeConfig != null ->
                    CoordinateUtils.format(activeConfig.lat) to
                        CoordinateUtils.format(activeConfig.lng)
                settingsManager.keepLastMapPosition -> settingsManager.getLastMapPosition()
                else -> null
            }
        mutableUiState.update {
            it.copy(
                isInitializing = false,
                hasRootAccess = root,
                isSpoofingActive = activeConfig != null,
                latitudeInput = restoredPosition?.first ?: it.latitudeInput,
                longitudeInput = restoredPosition?.second ?: it.longitudeInput,
                useRealRoute = activeConfig?.useRealRoute ?: it.useRealRoute,
                followsRealRoute = activeConfig?.useRealRoute == true,
                appSha1 = getAppSignatureSHA1(),
            )
        }
        if (restoredPosition == null) {
            fetchCurrentLocation()
        }
        withContext(Dispatchers.Main) { evaluateMockCapabilities() }
    }

    observeMotionController()

    viewModelScope.launch {
        collectedData.collect { evaluateMockCapabilities() }
    }

    viewModelScope.launch {
        mutableUiState
            .map { it.latitudeInput to it.longitudeInput }
            .distinctUntilChanged()
            .sample(2_000)
            .collect { (lat, lng) ->
                if (lat.toDoubleOrNull() != null && lng.toDoubleOrNull() != null) {
                    settingsManager.setLastMapPosition(lat, lng)
                }
            }
    }

    viewModelScope.launch {
        XposedModuleStatus.isModuleActive.collect { active ->
            mutableUiState.update {
                it.copy(isLSPosedActive = active)
            }
        }
    }

    viewModelScope.launch {
        locationRepository.getSavedRoutes().collect { entities ->
            val routes = entities.map { entity ->
                val points =
                    try {
                        Json.decodeFromString<List<RoutePoint>>(entity.pointsJson)
                    } catch (e: Exception) {
                        Log.w("LocationSpoofer", "Saved route points decode failed", e)
                        emptyList()
                    }
                SavedRoute(entity.name, points, entity.id)
            }
            mutableUiState.update { it.copy(savedRoutes = routes) }
        }
    }
}

internal fun MainViewModel.setMapType(type: AppMapType) {
    settingsManager.mapType = type.name
    mutableUiState.update { it.copy(mapType = type) }
}

internal fun MainViewModel.setMapEngine(engine: MapEngine) {
    settingsManager.mapEngine = engine.name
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

internal fun MainViewModel.confirmRestartHookedApps() {
    val apps = mutableUiState.value.hookedAppsToRestart ?: return
    mutableUiState.update { it.copy(isRestartingHookedApps = true, hookedAppsToRestart = null) }
    viewModelScope.launch(Dispatchers.IO) {
        locationRepository.checkRootAccess()
        locationRepository.forceStopApps(apps.map { it.packageName })
        mutableUiState.update { it.copy(isRestartingHookedApps = false) }
        AppSnackbar.show(
            context.resources.getQuantityString(
                R.plurals.restart_hooked_apps_done,
                apps.size,
                apps.size,
            )
        )
    }
}

internal fun MainViewModel.selectLanguage(languageCode: String) {
    context.getSystemService(LocaleManager::class.java).applicationLocales =
        LocaleList.forLanguageTags(languageCode)
    settingsManager.isLanguageSet = true
    mutableUiState.update { it.copy(isLanguageSet = true) }
}

internal fun MainViewModel.recheckRootAccess() {
    viewModelScope.launch(Dispatchers.IO) {
        mutableUiState.update { it.copy(isCheckingRoot = true) }
        val root = locationRepository.checkRootAccess()
        mutableUiState.update { it.copy(isCheckingRoot = false, hasRootAccess = root) }
        if (!root) AppSnackbar.show(context.getString(R.string.env_root_denied), long = true)
    }
}

internal fun MainViewModel.completePermissionSetup() {
    settingsManager.isPermissionSetupDone = true
    mutableUiState.update { it.copy(isPermissionSetupDone = true) }
}

fun MainViewModel.getSavedLanguage(): String =
    context
        .getSystemService(LocaleManager::class.java)
        .applicationLocales
        .get(0)
        ?.language
        .orEmpty()

internal fun MainViewModel.setAltitude(altitude: String) {
    settingsManager.altitude = altitude
    mutableUiState.update { it.copy(altitudeInput = altitude) }
}

internal fun MainViewModel.setAltitudeVariation(meters: Int) {
    val value = meters.coerceIn(0, AltitudeModel.MAX_VARIATION_M)
    settingsManager.altitudeVariationM = value
    mutableUiState.update { it.copy(altitudeVariationM = value) }
}

internal fun MainViewModel.setSatelliteCount(count: String) {
    settingsManager.satelliteCount = count
    mutableUiState.update { it.copy(satelliteCountInput = count) }
}

internal fun MainViewModel.setAmapApiKey(key: String) {
    settingsManager.amapApiKey = key.trim()
    mutableUiState.update { it.copy(amapApiKey = key.trim()) }
}

internal fun MainViewModel.setBaiduApiKey(key: String) {
    settingsManager.baiduApiKey = key.trim()
    mutableUiState.update { it.copy(baiduApiKey = key.trim()) }
}

internal fun MainViewModel.setGoogleApiKey(key: String) {
    settingsManager.googleApiKey = key.trim()
    mutableUiState.update { it.copy(googleApiKey = key.trim()) }
}

internal fun MainViewModel.setWigleApiToken(token: String) {
    settingsManager.wigleApiToken = token.trim()
    mutableUiState.update { it.copy(wigleToken = token.trim()) }
}

internal fun MainViewModel.setOpencellidApiToken(token: String) {
    settingsManager.opencellidApiToken = token.trim()
    mutableUiState.update { it.copy(opencellidToken = token.trim()) }
}

private fun MainViewModel.getAppSignatureSHA1(): String {
    try {
        val info =
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(
                    PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                ),
            )
        val signatures = info.signingInfo?.apkContentsSigners ?: return "Unknown"
        if (signatures.isEmpty()) return "Unknown"
        val cert = signatures[0].toByteArray()
        val md = MessageDigest.getInstance("SHA1")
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
        Log.w("LocationSpoofer", "App signature read failed", e)
    }
    return "Unknown"
}
