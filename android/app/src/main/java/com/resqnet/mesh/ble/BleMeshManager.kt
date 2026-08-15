package com.resqnet.mesh.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import com.resqnet.models.NodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * BLE mesh extension for nearby node discovery when WiFi Direct is unavailable.
 * Advertises ResQNet service UUID for peer detection; full GATT mesh protocol is future work.
 */
@SuppressLint("MissingPermission")
class BleMeshManager(private val context: Context) {

  companion object {
    const val RESQNET_SERVICE_UUID = "0000resq-0000-1000-8000-00805f9b34fb"
  }

  private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
  private val _peers = MutableStateFlow<List<NodeInfo>>(emptyList())
  val peers: StateFlow<List<NodeInfo>> = _peers.asStateFlow()

  private val scanCallback = object : ScanCallback() {
    override fun onScanResult(callbackType: Int, result: ScanResult?) {
      result ?: return
      val device = result.device
      val node = NodeInfo(
        deviceId = device.address,
        deviceName = device.name ?: "BLE Peer",
        macAddress = device.address,
        signalStrength = result.rssi,
        lastSeenTimestamp = System.currentTimeMillis()
      )
      _peers.value = (_peers.value + node).distinctBy { it.deviceId }
    }
  }

  fun startScan() {
    adapter?.bluetoothLeScanner?.startScan(scanCallback)
  }

  fun stopScan() {
    adapter?.bluetoothLeScanner?.stopScan(scanCallback)
  }
}
