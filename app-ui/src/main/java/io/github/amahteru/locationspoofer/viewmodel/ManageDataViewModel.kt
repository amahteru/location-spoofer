package io.github.amahteru.locationspoofer.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.db.*
import io.github.amahteru.locationspoofer.ui.screen.managedata.ManageDataUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ManageDataViewModel(private val environmentDao: EnvironmentDao) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ManageDataUiState())
    val uiState: StateFlow<ManageDataUiState> = mutableUiState.asStateFlow()
    private var observationJob: Job? = null

    init {
        loadManageData()
    }

    fun loadManageData() {
        observationJob?.cancel()
        mutableUiState.update { it.copy(isLoading = true) }
        observationJob = viewModelScope.launch {
            combine(
                    environmentDao.observeAllCompleteLocations(),
                    environmentDao.observeCollectionRoutes(),
                ) { list, routes ->
                    list.filter { it.location.collectionRouteId == null } to routes
                }
                .distinctUntilChanged()
                .collect { (list, routes) ->
                    mutableUiState.update {
                        it.copy(dataList = list, collectionRoutes = routes, isLoading = false)
                    }
                }
        }
    }

    fun deleteManageDataSingle(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.deleteLocationWithDevices(id)
        }
    }

    fun updateManageDataMetadata(
        id: Long,
        lat: Double,
        lng: Double,
        placeName: String,
        remark: String,
        selectedWifiBssid: String?,
        selectedBluetoothAddress: String?,
        selectedCellKey: String?,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                environmentDao.updateMetadata(
                    id,
                    lat,
                    lng,
                    placeName,
                    remark,
                    selectedWifiBssid,
                    selectedBluetoothAddress,
                    selectedCellKey,
                )
            }
            onSaved()
        }
    }

    fun saveOrUpdateLocationWifi(
        locationId: Long,
        bssid: String,
        ssid: String,
        frequency: Int,
        level: Int,
        capabilities: String,
        vendor: String,
        isConnected: Boolean,
        isDesignatedSimulation: Boolean,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val device =
                WifiDevice(
                    bssid = bssid.uppercase().trim(),
                    ssid = ssid.trim(),
                    frequency = frequency,
                    capabilities = capabilities.ifBlank { "[WPA2-PSK-CCMP][RSN]" },
                    vendor = vendor,
                )
            environmentDao.insertWifiDevice(device)
            environmentDao.insertLocationWifi(
                LocationWifi(
                    locationId = locationId,
                    bssid = bssid.uppercase().trim(),
                    level = level,
                )
            )

            if (isConnected) {
                val conn =
                    LocationConnectedWifi(
                        locationId = locationId,
                        bssid = bssid.uppercase().trim(),
                        ssid = ssid.trim(),
                        vendor = vendor,
                        macAddress = bssid.uppercase().trim(),
                        frequency = frequency,
                        linkSpeed = 65,
                        level = level,
                        capabilities = capabilities.ifBlank { "[WPA2-PSK-CCMP][RSN]" },
                        networkId = 1,
                        wifiStandard = 6,
                    )
                environmentDao.insertConnectedWifi(conn)
            }

            if (isDesignatedSimulation) {
                environmentDao.updateSelectedWifi(locationId, bssid.uppercase().trim())
            }
        }
    }

    fun deleteLocationWifi(locationId: Long, bssid: String) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.deleteLocationWifi(locationId, bssid)
            val target = mutableUiState.value.dataList.find { it.location.id == locationId }
            if (target?.connectedWifi?.bssid.equals(bssid, ignoreCase = true)) {
                environmentDao.deleteConnectedWifi(locationId)
            }
            if (target?.location?.selectedWifiBssid.equals(bssid, ignoreCase = true)) {
                environmentDao.updateSelectedWifi(locationId, null)
            }
        }
    }

    fun saveOrUpdateLocationCell(
        locationId: Long,
        cellKey: String,
        type: String,
        mcc: Int,
        mnc: Int,
        tac: Int,
        ci: Int,
        pci: Int,
        lac: Int,
        cid: Int,
        psc: Int,
        nci: Long,
        networkId: Int,
        systemId: Int,
        basestationId: Int,
        dbm: Int,
        isRegistered: Boolean,
        isDesignated: Boolean,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val device =
                CellDevice(
                    cellKey = cellKey.trim(),
                    type = type.uppercase().trim(),
                    mcc = mcc,
                    mnc = mnc,
                    tac = tac,
                    ci = ci,
                    pci = pci,
                    lac = lac,
                    cid = cid,
                    psc = psc,
                    nci = nci,
                    networkId = networkId,
                    systemId = systemId,
                    basestationId = basestationId,
                )
            environmentDao.insertCellDevice(device)
            environmentDao.insertLocationCell(
                LocationCell(
                    locationId = locationId,
                    cellKey = cellKey.trim(),
                    dbm = dbm,
                    isRegistered = isRegistered || isDesignated,
                )
            )
            if (isDesignated) {
                environmentDao.updateSelectedCell(locationId, cellKey.trim())
            }
        }
    }

    fun deleteLocationCell(locationId: Long, cellKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.deleteLocationCell(locationId, cellKey)
            val target = mutableUiState.value.dataList.find { it.location.id == locationId }
            if (target?.location?.selectedCellKey.equals(cellKey, ignoreCase = true)) {
                environmentDao.updateSelectedCell(locationId, null)
            }
        }
    }

    fun saveOrUpdateLocationBluetooth(
        locationId: Long,
        address: String,
        name: String,
        scanRecordHex: String,
        rssi: Int,
        isDesignated: Boolean,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val device =
                BluetoothDevice(
                    address = address.uppercase().trim(),
                    name = name.trim(),
                    scanRecordHex = scanRecordHex.trim(),
                )
            environmentDao.insertBluetoothDevice(device)
            environmentDao.insertLocationBluetooth(
                LocationBluetooth(
                    locationId = locationId,
                    address = address.uppercase().trim(),
                    rssi = rssi,
                )
            )
            if (isDesignated) {
                environmentDao.updateSelectedBluetooth(locationId, address.uppercase().trim())
            }
        }
    }

    fun deleteLocationBluetooth(locationId: Long, address: String) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.deleteLocationBluetooth(locationId, address)
            val target = mutableUiState.value.dataList.find { it.location.id == locationId }
            if (target?.location?.selectedBluetoothAddress.equals(address, ignoreCase = true)) {
                environmentDao.updateSelectedBluetooth(locationId, null)
            }
        }
    }
}
