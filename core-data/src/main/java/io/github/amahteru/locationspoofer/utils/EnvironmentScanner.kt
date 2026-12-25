package io.github.amahteru.locationspoofer.utils

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.telephony.*
import android.telephony.CellIdentityNr
import android.telephony.CellSignalStrengthNr
import android.telephony.cdma.CdmaCellLocation
import android.telephony.gsm.GsmCellLocation
import android.util.Log
import io.github.amahteru.locationspoofer.model.BluetoothBeacon
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.model.WifiAccessPoint
import io.github.amahteru.locationspoofer.model.WifiEnvironment
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.*
import kotlinx.coroutines.CoroutineScope

@SuppressLint("MissingPermission")
class EnvironmentScanner(private val context: Context) {

    @SuppressLint("MissingPermission")
    private suspend fun connectedWifiInfo(connectivityManager: ConnectivityManager): WifiInfo? {
        var callback: ConnectivityManager.NetworkCallback? = null
        return try {
            withTimeoutOrNull(WIFI_INFO_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val networkCallback =
                        object :
                            ConnectivityManager.NetworkCallback(
                                ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO
                            ) {
                            override fun onCapabilitiesChanged(
                                network: Network,
                                caps: NetworkCapabilities,
                            ) {
                                val info = caps.transportInfo as? WifiInfo ?: return
                                if (continuation.isActive) continuation.resume(info)
                            }
                        }
                    callback = networkCallback
                    val request =
                        NetworkRequest.Builder()
                            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                            .build()
                    connectivityManager.registerNetworkCallback(request, networkCallback)
                }
            }
        } catch (e: Exception) {
            null
        } finally {
            callback?.let { runCatching { connectivityManager.unregisterNetworkCallback(it) } }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun freshScanResults(
        wifiManager: WifiManager
    ): List<android.net.wifi.ScanResult> {
        val scanStart = SystemClock.elapsedRealtime()
        var receiver: BroadcastReceiver? = null
        try {
            withTimeoutOrNull(WIFI_SCAN_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val finished = AtomicBoolean(false)
                    val finish = {
                        if (finished.compareAndSet(false, true)) continuation.resume(Unit)
                    }
                    val scanReceiver =
                        object : BroadcastReceiver() {
                            override fun onReceive(context: Context, intent: Intent) {
                                finish()
                            }
                        }
                    context.applicationContext.registerReceiver(
                        scanReceiver,
                        IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
                        Context.RECEIVER_NOT_EXPORTED,
                    )
                    receiver = scanReceiver
                    if (!wifiManager.startScan()) finish()
                }
            }
        } finally {
            receiver?.let { context.applicationContext.unregisterReceiver(it) }
        }
        val oldestAllowed = scanStart - WIFI_RESULT_MAX_AGE_MS
        return wifiManager.scanResults.filter { it.timestamp / 1000 >= oldestAllowed }
    }

    @SuppressLint("MissingPermission")
    suspend fun scanWifi(): WifiEnvironment =
        withContext(Dispatchers.IO) {
            val wifiManager =
                context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val connectivityManager =
                context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as ConnectivityManager
            try {
                val connectionInfo = connectedWifiInfo(connectivityManager)
                val isWifiConnected = connectionInfo != null

                val connectedBssid = connectionInfo?.bssid
                val results = freshScanResults(wifiManager)

                val connected =
                    if (
                        connectionInfo != null &&
                            connectedBssid != null &&
                            connectedBssid != "02:00:00:00:00:00"
                    ) {
                        val rawSsid = connectionInfo.ssid
                        var cleanSsid =
                            if (
                                rawSsid != null &&
                                    rawSsid.startsWith("\"") &&
                                    rawSsid.endsWith("\"")
                            ) {
                                rawSsid.substring(1, rawSsid.length - 1)
                            } else {
                                rawSsid ?: ""
                            }

                        val match = results.find { it.BSSID == connectedBssid }
                        if (cleanSsid == "<unknown ssid>" || cleanSsid.isEmpty()) {
                            val matchSsid = match?.ssidText()
                            if (!matchSsid.isNullOrEmpty()) {
                                cleanSsid = matchSsid
                            }
                        }

                        WifiAccessPoint(
                            bssid = connectedBssid,
                            ssid = if (cleanSsid == "<unknown ssid>") "" else cleanSsid,
                            vendor = MacVendorHelper.getVendor(connectedBssid),
                            level = connectionInfo.rssi,
                            frequency = connectionInfo.frequency,
                            channel = MacVendorHelper.frequencyToChannel(connectionInfo.frequency),
                            capabilities = match?.capabilities ?: "[WPA2-PSK-CCMP][ESS]",
                            macAddress = "02:00:00:00:00:00",
                            linkSpeed = connectionInfo.linkSpeed,
                            networkId = connectionInfo.networkId,
                            wifiStandard = connectionInfo.wifiStandard,
                        )
                    } else null

                val seenBssids = mutableSetOf<String>()
                if (isWifiConnected && connectedBssid != null) {
                    seenBssids.add(connectedBssid)
                }
                val nearby = results.mapNotNull { scanResult ->
                    val bssid = scanResult.BSSID
                    if (bssid == null || !seenBssids.add(bssid)) return@mapNotNull null
                    WifiAccessPoint(
                        bssid = bssid,
                        ssid = scanResult.ssidText(),
                        vendor = MacVendorHelper.getVendor(bssid),
                        level = scanResult.level,
                        capabilities = scanResult.capabilities ?: "",
                        frequency = scanResult.frequency,
                        channel = MacVendorHelper.frequencyToChannel(scanResult.frequency),
                    )
                }
                WifiEnvironment(
                    isConnected = isWifiConnected,
                    connected = connected,
                    nearby = nearby,
                )
            } catch (e: Exception) {
                Log.w("LocationSpoofer", "Wi-Fi scan read failed", e)
                WifiEnvironment()
            }
        }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    suspend fun scanCell(): List<CellTower> =
        withContext(Dispatchers.IO) {
            val telephonyManager =
                context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val cells = mutableListOf<CellTower>()
            val operator = telephonyManager.networkOperator.orEmpty()
            val operatorMcc = operator.take(3).toIntOrNull() ?: 0
            val operatorMnc = operator.drop(3).toIntOrNull() ?: 0
            try {
                val allCellInfo =
                    try {
                        withTimeoutOrNull(3000L) {
                            suspendCancellableCoroutine { continuation ->
                                telephonyManager.requestCellInfoUpdate(
                                    context.mainExecutor,
                                    object : TelephonyManager.CellInfoCallback() {
                                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                            if (continuation.isActive) continuation.resume(cellInfo)
                                        }

                                        override fun onError(errorCode: Int, detail: Throwable?) {
                                            if (continuation.isActive)
                                                continuation.resume(
                                                    telephonyManager.allCellInfo ?: emptyList()
                                                )
                                        }
                                    },
                                )
                            }
                        } ?: (telephonyManager.allCellInfo ?: emptyList())
                    } catch (e: Exception) {
                        telephonyManager.allCellInfo ?: emptyList()
                    }

                if (allCellInfo.isEmpty()) {
                    val cellLoc =
                        try {
                            telephonyManager.cellLocation
                        } catch (e: Exception) {
                            null
                        }
                    if (cellLoc is GsmCellLocation) {
                        cells +=
                            CellTower(
                                isRegistered = true,
                                type = "GSM",
                                lac = cellLoc.lac,
                                cid = cellLoc.cid,
                                psc = cellLoc.psc,
                                dbm = -85,
                                mcc = operatorMcc,
                                mnc = operatorMnc,
                            )
                    } else if (cellLoc is CdmaCellLocation) {
                        cells +=
                            CellTower(
                                isRegistered = true,
                                type = "CDMA",
                                mcc = operatorMcc,
                                mnc = operatorMnc,
                                networkId = cellLoc.networkId,
                                systemId = cellLoc.systemId,
                                basestationId = cellLoc.baseStationId,
                                dbm = -85,
                            )
                    }
                }

                allCellInfo.forEach { cellInfo ->
                    val registered = cellInfo.isRegistered
                    cells +=
                        when (cellInfo) {
                            is CellInfoLte -> {
                                val id = cellInfo.cellIdentity
                                CellTower(
                                    isRegistered = registered,
                                    type = "LTE",
                                    mcc = id.mccString?.toIntOrNull() ?: operatorMcc,
                                    mnc = id.mncString?.toIntOrNull() ?: operatorMnc,
                                    tac = id.tac,
                                    ci = id.ci,
                                    pci = id.pci,
                                    dbm = cellInfo.cellSignalStrength.dbm,
                                )
                            }

                            is CellInfoGsm -> {
                                val id = cellInfo.cellIdentity
                                CellTower(
                                    isRegistered = registered,
                                    type = "GSM",
                                    mcc = id.mccString?.toIntOrNull() ?: operatorMcc,
                                    mnc = id.mncString?.toIntOrNull() ?: operatorMnc,
                                    lac = id.lac,
                                    cid = id.cid,
                                    dbm = cellInfo.cellSignalStrength.dbm,
                                )
                            }

                            is CellInfoWcdma -> {
                                val id = cellInfo.cellIdentity
                                CellTower(
                                    isRegistered = registered,
                                    type = "WCDMA",
                                    mcc = id.mccString?.toIntOrNull() ?: operatorMcc,
                                    mnc = id.mncString?.toIntOrNull() ?: operatorMnc,
                                    lac = id.lac,
                                    cid = id.cid,
                                    psc = id.psc,
                                    dbm = cellInfo.cellSignalStrength.dbm,
                                )
                            }

                            is CellInfoNr -> {
                                val id = cellInfo.cellIdentity as? CellIdentityNr
                                val signal = cellInfo.cellSignalStrength as? CellSignalStrengthNr
                                CellTower(
                                    isRegistered = registered,
                                    type = "NR",
                                    mcc = id?.mccString?.toIntOrNull() ?: operatorMcc,
                                    mnc = id?.mncString?.toIntOrNull() ?: operatorMnc,
                                    tac = id?.tac ?: Int.MAX_VALUE,
                                    nci = id?.nci ?: Long.MAX_VALUE,
                                    pci = id?.pci ?: Int.MAX_VALUE,
                                    dbm = signal?.dbm ?: 0,
                                )
                            }

                            is CellInfoCdma -> {
                                val id = cellInfo.cellIdentity
                                CellTower(
                                    isRegistered = registered,
                                    type = "CDMA",
                                    mcc = operatorMcc,
                                    mnc = operatorMnc,
                                    networkId = id.networkId,
                                    systemId = id.systemId,
                                    basestationId = id.basestationId,
                                    dbm = cellInfo.cellSignalStrength.dbm,
                                )
                            }

                            else -> return@forEach
                        }
                }
            } catch (e: Exception) {
                Log.w("LocationSpoofer", "Cell info read failed", e)
            }
            cells
        }

    @SuppressLint("MissingPermission")
    suspend fun scanBluetooth(): List<BluetoothBeacon> =
        withContext(Dispatchers.IO) {
            val bluetoothManager =
                context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bluetoothManager?.adapter
            val scanner = adapter?.bluetoothLeScanner

            val beacons = mutableListOf<BluetoothBeacon>()
            if (scanner == null || !adapter.isEnabled) {
                return@withContext beacons
            }

            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    val resultsList = ConcurrentLinkedQueue<ScanResult>()
                    val callback =
                        object : ScanCallback() {
                            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                                if (result != null) {
                                    resultsList.add(result)
                                }
                            }

                            override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                                if (results != null) {
                                    resultsList.addAll(results)
                                }
                            }

                            override fun onScanFailed(errorCode: Int) {}
                        }

                    scanner.startScan(callback)

                    CoroutineScope(cont.context).launch {
                        delay(2000)
                        try {
                            scanner.stopScan(callback)
                        } catch (_: Exception) {}

                        val deduped = resultsList.distinctBy { it.device.address }
                        deduped.forEach { res ->
                            beacons +=
                                BluetoothBeacon(
                                    address = res.device.address,
                                    name = res.device.name ?: "",
                                    rssi = res.rssi,
                                    scanRecordHex =
                                        res.scanRecord?.bytes?.joinToString("") {
                                            "%02X".format(it)
                                        } ?: "",
                                )
                        }
                        if (cont.isActive) {
                            cont.resume(Unit)
                        }
                    }

                    cont.invokeOnCancellation {
                        try {
                            scanner.stopScan(callback)
                        } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                Log.w("LocationSpoofer", "Bluetooth scan failed", e)
            }

            beacons
        }

    private fun android.net.wifi.ScanResult.ssidText(): String =
        wifiSsid?.toString()?.removeSurrounding("\"").orEmpty()

    companion object {
        private const val WIFI_INFO_TIMEOUT_MS = 1_500L
        private const val WIFI_SCAN_TIMEOUT_MS = 8_000L
        private const val WIFI_RESULT_MAX_AGE_MS = 30_000L
    }
}
