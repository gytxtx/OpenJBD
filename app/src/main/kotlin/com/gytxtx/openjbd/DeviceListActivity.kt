package com.gytxtx.openjbd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gytxtx.openjbd.ble.BleConstants
import java.util.LinkedHashMap
import java.util.Locale

class DeviceListActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_DEVICE_ADDRESS = "com.gytxtx.openjbd.DEVICE_ADDRESS"
        const val EXTRA_DEVICE_NAME = "com.gytxtx.openjbd.DEVICE_NAME"
        private const val REQUEST_BLE_PERMISSIONS = 200
        private const val SCAN_MS = 8000L

        @JvmStatic
        fun shouldOpenAppSettings(canShowAnyPermissionRationale: Boolean): Boolean =
            !canShowAnyPermissionRationale
    }

    private val handler = Handler(Looper.getMainLooper())
    private val scanResults = LinkedHashMap<String, DiscoveredDevice>()

    private var adapter: BluetoothAdapter? = null
    private var scanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private var waitingForAppSettings = false
    private var uiState by mutableStateOf(DeviceListUiState(
        DeviceListPlaceholder(R.string.device_placeholder_scanning_title, scanningSubtitle())
    ))

    private val stopScanRunnable = Runnable { stopScan() }

    private fun newScanCallback() = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (scanCallback === this) addScanResult(result)
        }

        override fun onBatchScanResults(results: List<ScanResult>) {
            if (scanCallback === this) results.forEach(::addScanResult)
        }

        override fun onScanFailed(errorCode: Int) {
            if (scanCallback !== this) return
            scanCallback = null
            handler.removeCallbacks(stopScanRunnable)
            uiState = uiState.copy(
                refreshing = false,
                status = getString(R.string.status_scan_failed, errorCode),
                placeholder = DeviceListPlaceholder(
                    R.string.device_placeholder_scanner_unavailable_title,
                    R.string.device_placeholder_scanner_unavailable_subtitle
                )
            )
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettings.preferredContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.applyThemePreference(this)
        super.onCreate(savedInstanceState)
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        adapter = manager?.adapter
        scanner = adapter?.bluetoothLeScanner
        enableEdgeToEdge()
        setContent {
            OpenJbdTheme {
                DeviceListScreen(
                    state = uiState,
                    onRefresh = ::startScanWithPermissions,
                    onRecoverPermission = ::recoverBlePermission,
                    onOpenSystemSettings = { action -> startActivity(Intent(action)) },
                    onSelect = ::selectDevice,
                    onBack = ::finish
                )
            }
        }
        startScanWithPermissions()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopScan()
    }

    override fun onResume() {
        super.onResume()
        if (!waitingForAppSettings) {
            return
        }
        waitingForAppSettings = false
        if (hasBlePermissions()) {
            startScanWithPermissions()
        } else {
            setStatus(getString(R.string.status_ble_permission_denied))
            showPermissionDeniedPlaceholder()
        }
    }

    private fun startScanWithPermissions() {
        if (adapter?.isEnabled != true) {
            setRefreshing(false)
            toast(getString(R.string.toast_bluetooth_off))
            setStatus(getString(R.string.status_bluetooth_off))
            showPlaceholder(
                R.string.device_placeholder_bluetooth_off_title,
                R.string.device_placeholder_bluetooth_off_subtitle
            )
            return
        }
        if (!hasBlePermissions()) {
            setRefreshing(false)
            setStatus(getString(R.string.status_requesting_permissions))
            requestPermissions(requiredPermissions(), REQUEST_BLE_PERMISSIONS)
            return
        }
        if (Build.VERSION.SDK_INT < 31 && !isLocationEnabled()) {
            setRefreshing(false)
            setStatus(getString(R.string.status_location_off))
            showPlaceholder(
                R.string.device_placeholder_location_off_title,
                R.string.device_placeholder_location_off_subtitle,
                R.drawable.ic_location_off_24
            )
            return
        }
        startScan()
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        if (scanner == null) {
            scanner = adapter?.bluetoothLeScanner
        }
        if (scanner == null) {
            setRefreshing(false)
            setStatus(getString(R.string.status_ble_scanner_unavailable))
            showPlaceholder(
                R.string.device_placeholder_scanner_unavailable_title,
                R.string.device_placeholder_scanner_unavailable_subtitle
            )
            return
        }
        stopScan()
        scanResults.clear()
        showPlaceholder(R.string.device_placeholder_scanning_title, scanningSubtitle())
        val callback = newScanCallback()
        scanCallback = callback
        uiState = uiState.copy(refreshing = true, status = getString(R.string.status_scanning))
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0L)
            .build()
        val filters = listOf(
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(BleConstants.SERVICE_UUID))
                .build()
        )
        scanner?.startScan(filters, settings, callback)
        handler.postDelayed(stopScanRunnable, SCAN_MS)
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        handler.removeCallbacks(stopScanRunnable)
        val callback = scanCallback
        scanCallback = null
        if (callback != null) {
            scanner?.stopScan(callback)
            val count = scanResults.size
            setStatus(resources.getQuantityString(R.plurals.status_found_devices, count, count))
            if (scanResults.isEmpty()) {
                showPlaceholder(
                    R.string.device_placeholder_no_devices_title,
                    R.string.device_placeholder_no_devices_subtitle
                )
            }
        }
        setRefreshing(false)
    }

    @SuppressLint("MissingPermission")
    private fun addScanResult(result: ScanResult) {
        val address = result.device.address
        recordScanResult(address) {
            DiscoveredDevice(address, deviceName(result), result.rssi, isDisplayDevice(result))
        }
    }

    @VisibleForTesting
    internal fun recordScanResult(address: String, device: () -> DiscoveredDevice) {
        if (scanResults.containsKey(address)) {
            return
        }
        scanResults[address] = device()
        uiState = uiState.copy(devices = scanResults.values.toList())
    }

    private fun selectDevice(device: DiscoveredDevice) {
        val data = Intent()
            .putExtra(EXTRA_DEVICE_ADDRESS, device.address)
            .putExtra(EXTRA_DEVICE_NAME, device.name)
        setResult(RESULT_OK, data)
        finish()
    }

    private fun showPlaceholder(
        @StringRes title: Int,
        @StringRes subtitle: Int,
        @DrawableRes icon: Int = R.drawable.ic_bluetooth_searching_24,
        recovery: PermissionRecovery? = null
    ) {
        uiState = uiState.copy(
            placeholder = DeviceListPlaceholder(title, subtitle, icon, recovery),
            devices = emptyList()
        )
    }

    private fun showPermissionDeniedPlaceholder() {
        val recovery = if (shouldOpenAppSettings(canShowAnyPermissionRationale())) {
            PermissionRecovery.OpenSettings
        } else {
            PermissionRecovery.Request
        }
        showPlaceholder(
            R.string.device_placeholder_permission_denied_title,
            R.string.device_placeholder_permission_denied_subtitle,
            R.drawable.ic_bluetooth_disabled_24,
            recovery
        )
    }

    private fun canShowAnyPermissionRationale(): Boolean {
        for (permission in requiredPermissions()) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
                && shouldShowRequestPermissionRationale(permission)
            ) {
                return true
            }
        }
        return false
    }

    private fun recoverBlePermission(recovery: PermissionRecovery) {
        if (recovery == PermissionRecovery.OpenSettings) {
            waitingForAppSettings = true
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }
        setStatus(getString(R.string.status_requesting_permissions))
        requestPermissions(requiredPermissions(), REQUEST_BLE_PERMISSIONS)
    }

    @StringRes
    private fun scanningSubtitle(): Int {
        if (Build.VERSION.SDK_INT < 31) {
            return R.string.device_placeholder_scanning_subtitle_legacy_location
        }
        return R.string.device_placeholder_scanning_subtitle
    }

    private fun isDisplayDevice(result: ScanResult): Boolean {
        val record = result.scanRecord?.bytes ?: return false
        val scanHex = toHex(record)
        val mac = result.device.address
        val forward = mac.replace(":", "").uppercase(Locale.US)
        val reversed = reverseMacBytes(mac)
        return hasScreenType(scanHex, forward) || hasScreenType(scanHex, reversed)
    }

    private fun hasScreenType(scanHex: String, macHex: String): Boolean {
        val index = scanHex.indexOf(macHex)
        if (index < 0 || index + 16 > scanHex.length) {
            return false
        }
        return "0003" == scanHex.substring(index + 12, index + 16)
    }

    private fun reverseMacBytes(mac: String): String {
        val parts = mac.split(":")
        val builder = StringBuilder()
        for (i in parts.indices.reversed()) {
            builder.append(parts[i])
        }
        return builder.toString().uppercase(Locale.US)
    }

    private fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        val table = "0123456789ABCDEF".toCharArray()
        for (i in bytes.indices) {
            val value = bytes[i].toInt() and 0xFF
            chars[i * 2] = table[value ushr 4]
            chars[i * 2 + 1] = table[value and 0x0F]
        }
        return String(chars)
    }

    @SuppressLint("MissingPermission")
    private fun deviceName(result: ScanResult): String {
        val name = result.scanRecord?.deviceName
        if (!name.isNullOrEmpty()) return name
        // BluetoothDevice.name is a nullable platform type: devices without a name in the
        // advertisement and without a cached/bonded name report null, so null-check before use.
        val fallback = result.device.name
        return if (fallback.isNullOrEmpty()) getString(R.string.device_unnamed) else fallback
    }

    private fun hasBlePermissions(): Boolean {
        for (permission in requiredPermissions()) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return true
    }

    private fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_BLE_PERMISSIONS) {
            return
        }
        if (hasBlePermissions()) {
            startScanWithPermissions()
        } else {
            setRefreshing(false)
            toast(getString(R.string.toast_ble_permission_denied))
            setStatus(getString(R.string.status_ble_permission_denied))
            showPermissionDeniedPlaceholder()
        }
    }

    private fun isLocationEnabled(): Boolean {
        val manager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= 28) {
            manager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    private fun setStatus(status: String) {
        uiState = uiState.copy(status = status)
    }

    private fun toast(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    private fun setRefreshing(refreshing: Boolean) {
        uiState = uiState.copy(refreshing = refreshing)
    }
}
