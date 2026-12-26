package io.github.amahteru.locationspoofer.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.db.*
import io.github.amahteru.locationspoofer.ui.screen.managedata.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ManageDataUiState(
    val dataList: List<CompleteLocation> = emptyList(),
    val collectionRoutes: List<CompleteCollectionRoute> = emptyList(),
    val isLoading: Boolean = false,
)

class ManageDataViewModel(private val environmentDao: EnvironmentDao) : ViewModel() {
    val uiState: StateFlow<ManageDataUiState> =
        combine(
                environmentDao.observeAllCompleteLocations(),
                environmentDao.observeCollectionRoutes(),
            ) { list, routes ->
                ManageDataUiState(list.filter { it.location.collectionRouteId == null }, routes)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ManageDataUiState(isLoading = true))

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

    fun saveLocationWifi(id: Long, original: EditableWifiItem?, edited: EditableWifiItem) =
        editLocation(id) {
            val bssid = edited.device.bssid
            original?.let { deleteLocationWifi(id, it.device.bssid) }
            insertWifiDevice(edited.device)
            insertLocationWifi(LocationWifi(id, bssid, edited.level))
            val connected = edited.connected
            if (connected != null) insertConnectedWifi(connected.copy(locationId = id))
            else if (original?.connected != null) deleteConnectedWifi(id)
            if (edited.isDesignated) updateSelectedWifi(id, bssid)
            else if (original?.isDesignated == true) updateSelectedWifi(id, null)
        }

    fun deleteLocationWifi(locationId: Long, bssid: String) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.deleteLocationWifi(locationId, bssid)
            val target = uiState.value.dataList.find { it.location.id == locationId }
            if (target?.connectedWifi?.bssid.equals(bssid, ignoreCase = true)) {
                environmentDao.deleteConnectedWifi(locationId)
            }
            if (target?.location?.selectedWifiBssid.equals(bssid, ignoreCase = true)) {
                environmentDao.updateSelectedWifi(locationId, null)
            }
        }
    }

    fun saveLocationCell(id: Long, original: EditableCellItem?, edited: EditableCellItem) =
        editLocation(id) {
            val cellKey = edited.device.cellKey
            original?.let { deleteLocationCell(id, it.device.cellKey) }
            insertCellDevice(edited.device)
            insertLocationCell(LocationCell(id, cellKey, edited.dbm, edited.isRegistered))
            if (edited.isDesignated) updateSelectedCell(id, cellKey)
            else if (original?.isDesignated == true) updateSelectedCell(id, null)
        }

    fun deleteLocationCell(locationId: Long, cellKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.deleteLocationCell(locationId, cellKey)
            val target = uiState.value.dataList.find { it.location.id == locationId }
            if (target?.location?.selectedCellKey.equals(cellKey, ignoreCase = true)) {
                environmentDao.updateSelectedCell(locationId, null)
            }
        }
    }

    fun saveLocationBluetooth(
        id: Long,
        original: EditableBluetoothItem?,
        edited: EditableBluetoothItem,
    ) =
        editLocation(id) {
            val address = edited.device.address
            original?.let { deleteLocationBluetooth(id, it.device.address) }
            insertBluetoothDevice(edited.device)
            insertLocationBluetooth(LocationBluetooth(id, address, edited.rssi))
            if (edited.isDesignated) updateSelectedBluetooth(id, address)
            else if (original?.isDesignated == true) updateSelectedBluetooth(id, null)
        }

    fun deleteLocationBluetooth(locationId: Long, address: String) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.deleteLocationBluetooth(locationId, address)
            val target = uiState.value.dataList.find { it.location.id == locationId }
            if (target?.location?.selectedBluetoothAddress.equals(address, ignoreCase = true)) {
                environmentDao.updateSelectedBluetooth(locationId, null)
            }
        }
    }

    private fun editLocation(id: Long, edit: suspend EnvironmentDao.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            environmentDao.runInTransaction {
                environmentDao.edit()
                id
            }
        }
    }
}
