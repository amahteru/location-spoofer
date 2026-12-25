package io.github.amahteru.locationspoofer.utils

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import io.github.amahteru.locationspoofer.model.SpoofAddress
import io.github.amahteru.locationspoofer.model.SpoofConfig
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

class ConfigManager(
    private val context: Context,
    private val settingsManager: SettingsManager,
) {
    private var lastGeocodedLat = -999.0
    private var lastGeocodedLng = -999.0
    private var cachedAddress = SpoofAddress()
    private var lastGeocodeFailureMs = 0L

    suspend fun saveConfig(config: SpoofConfig): Boolean =
        withContext(Dispatchers.IO) {
            val positioned =
                if (config.active) config.copy(address = addressAt(config.lat, config.lng))
                else config
            writeMutex.withLock {
                ensureActive()
                writeLocked(withPersistentSettings(positioned))
            }
        }

    private val _writeFailures =
        MutableSharedFlow<Unit>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    val writeFailures: SharedFlow<Unit> = _writeFailures

    suspend fun patchConfig(mutate: (SpoofConfig) -> SpoofConfig): Boolean =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val base = lastConfig ?: return@withLock false
                writeLocked(withPersistentSettings(mutate(base)))
            }
        }

    suspend fun addressAt(lat: Double, lng: Double): SpoofAddress = geocodeMutex.withLock {
        refreshGeocodeIfMoved(lat, lng)
        cachedAddress
    }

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
                Geocoder(context)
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

    private suspend fun refreshGeocodeIfMoved(lat: Double, lng: Double) {
        val dist = FloatArray(1)
        if (lastGeocodedLat != -999.0) {
            Location.distanceBetween(lastGeocodedLat, lastGeocodedLng, lat, lng, dist)
        }
        if (lastGeocodedLat != -999.0 && dist[0] <= 500f) return
        val now = SystemClock.elapsedRealtime()
        if (lastGeocodeFailureMs != 0L && now - lastGeocodeFailureMs < GEOCODE_RETRY_MS) return
        val addr =
            try {
                val wgs = CoordinateUtils.gcj02ToWgs84(lat, lng)
                geocode(wgs.lat, wgs.lng)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        if (addr == null) {
            lastGeocodeFailureMs = now
            setCachedAddress(null)
            return
        }
        lastGeocodeFailureMs = 0L
        lastGeocodedLat = lat
        lastGeocodedLng = lng
        setCachedAddress(addr)
    }

    private fun setCachedAddress(addr: Address?) {
        cachedAddress =
            if (addr == null) SpoofAddress()
            else
                SpoofAddress(
                    province = addr.adminArea ?: "",
                    city = addr.locality ?: addr.subAdminArea ?: "",
                    district = addr.subLocality ?: "",
                    street = addr.thoroughfare ?: "",
                    streetNum = addr.subThoroughfare ?: "",
                    text = addr.getAddressLine(0) ?: "",
                    country = addr.countryName ?: "",
                    poiName = addr.featureName ?: "",
                )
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
            runCatching { Json.decodeFromString<SpoofConfig>(it) }.getOrNull()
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
                            lastConfig?.let {
                                publishLocked(it, service, notifyFailure = false)
                            }
                    }
            }
        }
    }

    @SuppressLint("UseKtx")
    private fun writeLocked(config: SpoofConfig): Boolean {
        if (
            !transportPrefs.edit().putString("desired_config", Json.encodeToString(config)).commit()
        ) {
            _writeFailures.tryEmit(Unit)
            return false
        }
        lastConfig = config
        publicationPending = true
        val service = XposedModuleStatus.mService
        if (service == null) {
            Log.w("LocationSpoofer", "Framework disconnected; latest configuration queued")
            _writeFailures.tryEmit(Unit)
            return false
        }
        return publishLocked(config, service)
    }

    private fun publishLocked(
        config: SpoofConfig,
        service: io.github.libxposed.service.XposedService,
        notifyFailure: Boolean = true,
    ): Boolean {
        return try {
            val prefs = service.getRemotePreferences(FrameworkConfigChannel.GROUP)
            publisher.publish(
                Json.encodeToString(config),
                object : FrameworkConfigStore {
                    @SuppressLint("UseKtx")
                    override fun commit(snapshot: String): Boolean =
                        prefs
                            .edit()
                            .putString(FrameworkConfigChannel.SNAPSHOT_KEY, snapshot)
                            .commit()

                    override fun writeFile(name: String, payload: ByteArray) {
                        ParcelFileDescriptor.AutoCloseOutputStream(service.openRemoteFile(name))
                            .use { it.write(payload) }
                    }

                    override fun writeHead(snapshot: String) {
                        ParcelFileDescriptor.AutoCloseOutputStream(
                                service.openRemoteFile(FrameworkConfigChannel.HEAD_FILE)
                            )
                            .use {
                                it.channel.truncate(0)
                                it.write(snapshot.toByteArray(Charsets.UTF_8))
                            }
                    }

                    override fun listFiles(): List<String> = service.listRemoteFiles().toList()

                    override fun deleteFile(name: String) {
                        service.deleteRemoteFile(name)
                    }
                },
            )
            publicationPending = false
            true
        } catch (error: Exception) {
            Log.e("LocationSpoofer", "Framework config publication failed", error)
            publicationPending = true
            if (notifyFailure) _writeFailures.tryEmit(Unit)
            false
        }
    }
}
