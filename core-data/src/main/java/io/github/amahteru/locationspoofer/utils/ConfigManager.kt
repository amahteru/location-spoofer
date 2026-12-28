package io.github.amahteru.locationspoofer.utils

import android.app.LocaleManager
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.SystemClock
import android.util.Log
import io.github.amahteru.locationspoofer.model.SpoofAddress
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.libxposed.service.XposedService
import kotlin.coroutines.resume
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

private const val GEOCODE_RETRY_MS = 30_000L
private const val GEOCODE_TIMEOUT_MS = 5_000L

class ConfigManager(private val context: Context, private val settingsManager: SettingsManager) {
    private var geocoded: Pair<CoordinateUtils.LatLng, SpoofAddress>? = null
    private var lastGeocodeFailureMs = 0L

    suspend fun saveConfig(config: SpoofConfig) {
        withContext(Dispatchers.IO) {
            val positioned =
                if (config.active) config.copy(address = addressAt(config.lat, config.lng))
                else config
            writeMutex.withLock {
                ensureActive()
                writeLocked(withPersistentSettings(positioned))
            }
        }
    }

    private val _writeFailures =
        MutableSharedFlow<Unit>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    val writeFailures: SharedFlow<Unit> = _writeFailures

    suspend fun patchConfig(mutate: (SpoofConfig) -> SpoofConfig) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                lastConfig?.let { writeLocked(withPersistentSettings(mutate(it))) }
            }
        }
    }

    suspend fun addressAt(lat: Double, lng: Double): SpoofAddress = geocodeMutex.withLock {
        geocoded
            ?.takeIf { (position, _) ->
                GeoMath.distance(position, CoordinateUtils.LatLng(lat, lng)) <= 500.0
            }
            ?.let {
                return it.second
            }
        val now = SystemClock.elapsedRealtime()
        if (lastGeocodeFailureMs != 0L && now - lastGeocodeFailureMs < GEOCODE_RETRY_MS)
            return SpoofAddress()
        val address =
            try {
                val wgs = CoordinateUtils.gcj02ToWgs84(lat, lng)
                geocode(wgs.lat, wgs.lng)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        if (address == null) {
            lastGeocodeFailureMs = now
            return SpoofAddress()
        }
        lastGeocodeFailureMs = 0L
        address.toSpoofAddress().also { geocoded = CoordinateUtils.LatLng(lat, lng) to it }
    }

    private fun Address.toSpoofAddress() =
        SpoofAddress(
            province = adminArea ?: "",
            city = locality ?: subAdminArea ?: "",
            district = subLocality ?: "",
            street = thoroughfare ?: "",
            streetNum = subThoroughfare ?: "",
            text = getAddressLine(0) ?: "",
            country = countryName ?: "",
            poiName = featureName ?: "",
        )

    fun realismParams(): Pair<Int, Int> =
        lastConfig?.takeIf { it.active }?.let { it.realismLevel to it.speedFluctuationPct }
            ?: (settingsManager.realismLevel to settingsManager.speedFluctuationPct)

    private fun withPersistentSettings(config: SpoofConfig): SpoofConfig =
        config.copy(
            altitudeVariationM = settingsManager.altitudeVariationM.toDouble(),
            enableStepSimulation = settingsManager.stepSimulationEnabled,
        )

    private suspend fun geocode(lat: Double, lng: Double): Address? =
        withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                Geocoder(
                        context,
                        context.getSystemService(LocaleManager::class.java).systemLocales[0],
                    )
                    .getFromLocation(
                        lat,
                        lng,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                cont.resume(null)
                            }
                        },
                    )
            }
        }

    private val writeMutex = Mutex()
    private val geocodeMutex = Mutex()

    private val transportPrefs =
        context.getSharedPreferences("framework_config_state", Context.MODE_PRIVATE)
    private val publisher = FrameworkConfigPublisher()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastConfig: SpoofConfig? =
        transportPrefs.getString("desired_config", null)?.let {
            runCatching { LenientJson.decodeFromString<SpoofConfig>(it) }
                .getOrDefault(SpoofConfig())
        }
    @Volatile private var publicationPending = lastConfig != null

    fun desiredConfig(): SpoofConfig? = lastConfig

    init {
        scope.launch {
            XposedModuleStatus.service.collect { service ->
                if (service != null)
                    writeMutex.withLock {
                        publisher.onReconnect()
                        lastConfig?.let { publishLocked(it, service) }
                    }
            }
        }
        scope.launch {
            while (isActive) {
                delay(3_000)
                if (publicationPending)
                    writeMutex.withLock {
                        val service = XposedModuleStatus.mService
                        if (publicationPending && service != null)
                            lastConfig?.let { publishLocked(it, service, notifyFailure = false) }
                    }
            }
        }
    }

    private fun writeLocked(config: SpoofConfig) {
        if (
            !transportPrefs.edit().putString("desired_config", Json.encodeToString(config)).commit()
        ) {
            _writeFailures.tryEmit(Unit)
            return
        }
        lastConfig = config
        publicationPending = true
        val service = XposedModuleStatus.mService
        if (service == null) {
            Log.w("LocationSpoofer", "Framework disconnected; latest configuration queued")
            _writeFailures.tryEmit(Unit)
            return
        }
        publishLocked(config, service)
    }

    private fun publishLocked(
        config: SpoofConfig,
        service: XposedService,
        notifyFailure: Boolean = true,
    ) {
        try {
            publisher.publish(Json.encodeToString(config), service)
            publicationPending = false
        } catch (error: Exception) {
            Log.e("LocationSpoofer", "Framework config publication failed", error)
            publicationPending = true
            if (notifyFailure) _writeFailures.tryEmit(Unit)
        }
    }
}
