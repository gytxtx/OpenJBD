package com.gytxtx.openjbd

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.gytxtx.openjbd.data.BmsRepository
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var connectionManager: BmsConnectionManager
    @Inject lateinit var repository: BmsRepository

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettings.preferredContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.applyThemePreference(this)
        val legacyState = savedInstanceState?.takeIf { it.containsKey(LEGACY_CURRENT_PAGE) }
        val initialTab = when (legacyState?.getInt(LEGACY_CURRENT_PAGE)) {
            1 -> MainTab.Parameters
            2 -> MainTab.Settings
            else -> MainTab.Overview
        }
        // Keep the legacy selected tab without restoring Fragment instances from an older build.
        super.onCreate(savedInstanceState.takeIf { legacyState == null })
        connectionManager.refreshLocalizedStatus()
        connectionManager.setRefreshInterval(AppSettings.refreshIntervalMs(this))
        configureAutoReconnect()
        enableEdgeToEdge()
        setContent {
            OpenJbdTheme {
                MainScreen(
                    uiState = repository.uiState,
                    initialTab = initialTab,
                    onSelectDevice = ::openDeviceList,
                    onDashboard = { startActivity(Intent(this, DashboardActivity::class.java)) },
                    onDisconnect = connectionManager::disconnect,
                    onCancelReconnect = connectionManager::cancelReconnect,
                    onSettingChanged = ::changeSetting,
                    onAutoConnectChanged = ::changeAutoConnect,
                    onAbout = { startActivity(Intent(this, AboutActivity::class.java)) }
                )
            }
        }
        val snapshot = repository.getSnapshot()
        if (!snapshot.connected && snapshot.connectionState != ConnectionState.CONNECTING &&
            snapshot.connectionState != ConnectionState.WAITING_RECONNECT
        ) {
            maybeAutoConnect()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SELECT_DEVICE || resultCode != RESULT_OK || data == null) return
        val address = data.getStringExtra(DeviceListActivity.EXTRA_DEVICE_ADDRESS)
        if (address == null) {
            Toast.makeText(this, R.string.status_bluetooth_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        val name = data.getStringExtra(DeviceListActivity.EXTRA_DEVICE_NAME)
        AppSettings.prefs(this).edit()
            .putString(AppSettings.PREF_LAST_DEVICE_ADDRESS, address)
            .putString(AppSettings.PREF_LAST_DEVICE_NAME, name ?: address)
            .apply()
        configureAutoReconnect()
        connectionManager.connect(address, name ?: address)
    }

    private fun changeSetting(menu: SettingMenu, value: String) {
        val prefs = AppSettings.prefs(this)
        when (menu) {
            SettingMenu.Theme -> {
                prefs.edit().putString(AppSettings.PREF_THEME, value).apply()
                AppSettings.applyThemePreference(this)
                recreate()
            }
            SettingMenu.Language -> {
                prefs.edit().putString(AppSettings.PREF_LANGUAGE, value).apply()
                connectionManager.refreshLocalizedStatus()
                recreate()
            }
            SettingMenu.Temperature -> prefs.edit().putString(AppSettings.PREF_TEMP_UNIT, value).apply()
            SettingMenu.CellView -> prefs.edit().putString(AppSettings.PREF_CELL_VIEW, value).apply()
            SettingMenu.Refresh -> {
                val interval = value.toLong()
                AppSettings.setRefreshIntervalMs(this, interval)
                connectionManager.setRefreshInterval(interval)
            }
        }
    }

    private fun changeAutoConnect(enabled: Boolean) {
        AppSettings.setAutoConnectEnabled(this, enabled)
        configureAutoReconnect()
        if (enabled && !repository.getSnapshot().connected) maybeAutoConnect(reportMissingDevice = false)
    }

    @Suppress("DEPRECATION")
    private fun openDeviceList() {
        startActivityForResult(Intent(this, DeviceListActivity::class.java), REQUEST_SELECT_DEVICE)
    }

    private fun maybeAutoConnect(reportMissingDevice: Boolean = true) {
        if (!AppSettings.autoConnectEnabled(this)) return
        val prefs = AppSettings.prefs(this)
        val address = prefs.getString(AppSettings.PREF_LAST_DEVICE_ADDRESS, "").orEmpty()
        if (address.isEmpty()) {
            if (reportMissingDevice) {
                repository.update(BmsUiState.withConnectionState(
                    ConnectionState.INVALID_DEVICE, false, null, null,
                    getString(R.string.status_auto_connect_no_device), null, null
                ))
            }
            return
        }
        val name = prefs.getString(AppSettings.PREF_LAST_DEVICE_NAME, address).orEmpty()
        connectionManager.connect(address, name.ifEmpty { address })
    }

    private fun configureAutoReconnect() {
        val prefs = AppSettings.prefs(this)
        val enabled = AppSettings.autoConnectEnabled(this)
        val address = prefs.getString(AppSettings.PREF_LAST_DEVICE_ADDRESS, "").orEmpty()
        val name = prefs.getString(AppSettings.PREF_LAST_DEVICE_NAME, address)
        connectionManager.setAutoReconnect(enabled, address, name)
    }

    private companion object {
        const val REQUEST_SELECT_DEVICE = 101
        const val LEGACY_CURRENT_PAGE = "current_page"
    }
}
