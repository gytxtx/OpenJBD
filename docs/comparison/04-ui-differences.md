# 界面差异

本节不罗列原版完整 `Activity` 清单，只对比界面结构、控件和功能差异。

## 1. UI 框架

| 原版 | OpenJBD |
|---|---|
| `AppCompatActivity`, `BaseActivity`, `BaseFragment`, `BaseLazyFragment`, XML layouts, `Theme.AppCompat`, `ImmersionBar`, `QMUITipDialog`, `Toast`, `Dialog` | Jetpack Compose + Material 3, `Theme.Material3.DayNight.NoActionBar`, `OpenJbdTheme`, `Scaffold`, `NavigationBar`, `NavigationRail`, `NavHost`, `Surface`, `GroupCard`, `ReadoutRow`, `PullToRefreshBox`, `TextAutoSize`, edge-to-edge |
| `RecyclerView`, `ViewPager`, `RadioGroup`, `GridView`, `Spinner`, `EditText`, `Switch`, `SeekBar`, `ProgressBar`, `MPAndroidChart`, `CircleArcView`, `MyLineChart`, `MyViewPager`, `PublicFragmentAdapter` | Compose `LazyColumn`, `Column`, `Row`, `FlowRow`, `Canvas`, `rememberSaveable`, `Saver`, `ScrollState`, `SingleChoiceSegmentedButtonRow`, `Switch`, `AlertDialog`, `TelemetryProgress`, `SignalBars`, `StatusBadge`, `IconTile`, `MiniReadout`, `ListGroup`, `ListDetailRow`, `InsetDivider`, `pageWidth` |
| `screenOrientation="portrait"`, `singleTask`, `singleTop`, `overridePendingTransition`, `ImmersionBar` | `MainActivity` no orientation lock; `DashboardActivity` `screenOrientation="landscape"`, `FLAG_KEEP_SCREEN_ON`, fullscreen; `supportsRtl`, `android:localeConfig`, adaptive `screenWidthDp>=600 && screenHeightDp>=280`, `saveState`, `restoreState`, `popUpTo`, `launchSingleTop`, `OpenJbdMotion` |

## 2. 主界面与 Tabs

**原版**：`MainV2Activity`, `RadioGroup`, `ViewPager`, **5 tabs** `History`, `Control`, `RT/Now`, `Parameter`, `Mine/My`; default RT; `setOffscreenPageLimit`; original `StartPageActivity`, `GuideActivity`, `ScanBleDevicesActivity`, `ScreenListActivity3`, login/QR/cloud, portrait, `ImmersionBar`, `R.string`.

**OpenJBD**：`MainActivity`, `MainScreen`, **3 tabs** `overview`, `parameters`, `settings`; `MainTab.Overview`, `MainTab.Parameters`, `MainTab.Settings`; no `History`, `Control`, `My`, `Screen` tabs; `MainTopBar`, `AppBarAction`, `SelectDevice`, `SwitchDevice`, `Dashboard`, `Disconnect`, `CancelReconnect`, `reconnect_banner_title`; `LEGACY_CURRENT_PAGE` `current_page` `1→Parameters`, `2→Settings`, else `Overview`; `enableEdgeToEdge`, `AppSettings.preferredContext`, `applyThemePreference`, `attachBaseContext`.

No exhaustive original `Activity` list; the main difference is feature count, not core layout.

## 3. 实时 / Overview 差异

### 原版 `NowFragment`

- `CircleArcView`, `SOC`, `Charging`, `Discharge`, `TotalVolt`, `Current`, `Power`, `VolHigh`, `VolLow`, `VolDiff`, `AveVol`, `Cycle-Index`, `Remaining capacity`, `nominal`, `MOS`, `Protection`, `Balance`, `Charge`, `Discharge`, `BLE name`, `MAC`, `Not Connected`, `QR`, `Screen/Battery`, `displayVoltage`, `displayRemainder`, `humidity`, `temps`, `Temperature*Adapter`, `SingleVoltageAdapter`, `RecyclerView`, `GridLayoutManager`, `Dialog`, `Toast`.
- `SetChargingIcon`, `txt_charge_power_time`, `txt_clear_power_time`, `Estimated charge/discharge time`, `RSOC>=95`, `nominalPower`, `learnCapacity`, `mCellOverVoltage`, `RxTimeTool`, `DecimalFormat`.
- original sends `0x03+0x04`, `sendFactoryCmd`, `CellOverVoltage`, `BMS*`, `BleInfoUpdateHelper`, `UpdateNowData`, `UpDeviceInfoHelper`, `cloud`, `SP_*`, `isOldVersion`, `canableOperate`, `showPswDialog`, `bind`, `screen`, `QR`; no Compose; no separate dashboard.

### OpenJBD `OverviewScreen`

- `ConnectionCard`, `ConnectPrompt`, `ChargeCard`, `ElectricalReadings`, `BatteryStatusCard`, `PackCard`, `TemperatureCard`, `CellSummary`, `CellVoltage`, `TelemetryProgress`, `StatusBadge`, `MiniReadout`, `LabeledValue`, `LiveStatus`, `liveRegion`, `semantics`, `placeholder`.
- `connection state`, `connected`, `connecting`, `disconnected`, `connection issue`, `reconnect`, `cancel`, `status`, `PARSE_ERROR`, `WAITING_RECONNECT`, `READY`, `READING`, `DISCONNECTED`, `device name`, `address`.
- `SOC`, `remainingAh`, `nominal`, `learnedOrNominalAh`, `current`, `totalVoltage`, `power`, `cycleCount`, `protection`, `balancing`, `charge/discharge MOS`, `cellCount`, `ntcCount`, `softwareVersion`, `temperatures`, `C/F`, `temperature spread`, `MOS probe`, `cell min/max/delta/average`, `cell balancing`, `high/low`, `local_ble_note`.
- `chargeEstimate`, `Full in`, `Empty in`, `estimate_duration_hours_minutes`, `estimate_duration_zero`, `charge_charging`, `charge_discharging`, `charge_idle`, `learnedOrNominalAh`, `current`, no original `RSOC>=95`, no `mCellOverVoltage`.
- `AppSettings.displayTemperature`, `PREF_TEMP_UNIT`, `unit_celsius`, `unit_fahrenheit`, `SharedPreferences.OnSharedPreferenceChangeListener`, `remember`, `DisposableEffect`, `TemperatureTile`, `TemperatureGrid`.
- no `Control`, no `history`, no `QR`, no BLE password, no `bind`, no `Screen`, no `app key`, no network; `BmsUiState`, `JbdBasicInfo`, `JbdCellVoltages`, `JbdDeviceInfo`, `cancelReconnect`, `refreshLocalizedStatus`.

## 4. 参数页差异

### 原版

- `ParamsFragment`, `ParamsAdapter`, `ParamsItemBean`, `BMSBatchExecCMDEntity`, `BMSParamsCMDEntity`, `CommandDefineEntity`, `ParamFormat`, `BMS*`, `BlueCmdUtils`, `canableOperate`, `isLogin`, `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`, `rootPswCheckStatus`, `blePswStatus`, `isOldVersion`, `isHaveAppKey`, `displayInit`, `queryDevicePermissions2`, `DevicePermissionBean`, `BindStatusBean`, `no_operation_permission`.
- `BasicInformation`, `BluetoothInfo`, `OriginSetting`, `ProtectParam`, `ProtectTimes`, `CurrentSettings`, `TempSettings`, `BalanceSettings`, `CapacityVoltmeter`, `ConnectResistance`, `FunctionSetting`, `SystemSetting`, `BluetoothPassword`, `Ota`, `VoltageCalibration`, `BMS address`, `BMS model`, `Rated Chg/Dis`, `BLE name`, `Barcode`, `Serial`, `Manufacturer`, `Production`, `SOC`, `close_soc`, `changeBatteryMode`, `LFP/NMC`, `Bluetooth name`, `Bluetooth password`, `AppKey`, `BMSLock`, `BMSControl`, `BMSBalance`, `BMSCloseSoc`, `BMSNTC`, `BMSFunction`, `BMSSwitch`, `BMSSetChargeTime`, `BMSProtectionStat`, `BMSReadChargeHistory`, `BMSResistance`, `BMSParams`, `BMSBatch`, `BMSFactory`, `BMSCloseFactory`, `BMSICType`.
- not read-only; many screens edit BMS; `setReadMode`, `setWriteMode`, `setContent`, `setSettingValue`, `setParams`, `setUnInit`, `setInit`, `setCmdResponse`, `setParamField`, `setParamBefore`, `setParamAfter`, `beforeRemark`, `afterRemark`, validation, `unitSwitch`, `relativeEntity`, `ParamFormat`, `mill2Normal`, `tenMill`, `format...`, `protect`, `balance`, `electric`, `temperature`, `capacity`, `system`, `function`, `init`, `OTA`, `closeSoc`, `name`, `password`, `appkey`, `unbind`, `factory`, `reboot`, `sleep`, `clear`, `reset`, `resistance`, `calibration`, `protectTimes`, `history`, `cloud`, `login`.

### OpenJBD `ParametersScreen`

Read-only `ParameterGroups`, `ReadoutRow`, `GroupCard`, `ListSectionHeading`, `param_unread`, `format_*`, `onOff`, `balanceSummary`, `protectionSummary`, `activeProtectionLabels`, `rememberParameterScrollState`, `ScrollState`, `Saver`, `snapshotFlow`, `rememberSaveable`, `scroll-offset`, `testTag("parameters_list")`, `pageWidth`, `verticalScroll`.

**26 rows, 5 sections**:

| Section | Rows |
|---|---|
| Connection | Bluetooth name, BLE address |
| Battery Info | BMS version, manufacturing date, BMS model, battery model, manufacturer, serial number, barcode |
| Capacity | nominal capacity, remaining capacity, learned capacity, SOC, cycle count |
| Electrical | pack voltage, pack current, pack power, cell count, NTC count, charge MOS, discharge MOS |
| Status | extension marker, alter, balance current, balance state, protection state |

No editable fields; no parameter-setting activities; no `ProtectTimes`; no threshold table; no `OTA`; no `close soc`; no calibration; no `BMS address` row; no rated current/power rows; no original `humidity` row; no cloud `displayInit`/`displayVoltage`. `CMD_MANUFACTURING_DATE`, `CMD_SERIAL_NUMBER`, `CMD_MANUFACTURER`, `CMD_BATTERY_MODEL`, `CMD_BARCODE`, `CMD_EXTENDED_PARAMS`, `JbdDeviceInfo` map to read-only rows; `param_unread`; no mutation.

## 5. 设置页差异

### 原版

- `MyFragment`/system `Setting`, `SPUtils`, `AppConfig`, `PRIVACY`, login, user, device, line, history, OTA, Bluetooth, password, app key, battery optimization, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `POST_NOTIFICATIONS`, `IdsLog`, `SP_KEY_Log`, version, `WebView`, `CommonWeb`, `About`, privacy, user protocol, cloud, unbind, `delAccount`, `logout`, `BleManager`, `MyHttpClient`, `AppCompat`, portrait, no Material3.
- `BalanceSettings`, `InitSettings`, `ProtectParams`, `ProtectTimes`, `ElectricSettings`, `TemperatureSettings`, `CapacityVoltmeter`, `SystemSettings`, `FunctionSetting`, `VoltageCalibration`, `ConnectResistance`, `BluetoothPassword`, `BluetoothInfo`, `Ota`, `BluetoothName`, `close soc`, `LFP/NMC`, restore factory, reset, clear, sleep, reboot, appkey, password, unbind, line, privacy, log, battery, BMS, production, contact, history, cloud, login, about.
- no app-level `C/F`, no original `setting_refresh_interval`, no `SettingMenu`.

### OpenJBD `SettingsScreen`

- `SettingMenu.Theme`, `SettingMenu.Language`, `SettingMenu.Temperature`, `SettingMenu.Refresh`, `SettingOption`, `SettingsDialog`, `SingleChoiceSegmentedButtonRow`, `Switch`, `SwitchThumb`, `RadioButton`, `Role`, `selectable`, `toggleable`, `heightIn 48dp`.
- `settings_group_interface`, `settings_group_device`, `settings_group_other`.
- `setting_dark_theme`: `system`, `light`, `dark`.
- `setting_language`: `system`, `zh`, `en`.
- `setting_temperature_unit`: `c`, `f`, `unit_celsius`, `unit_fahrenheit`, `displayTemperature`, `C→F`.
- `setting_refresh_interval`: `1s/2s/5s/10s`, default `2s`, `PREF_REFRESH_INTERVAL_MS`, `setRefreshInterval`, `setRefreshIntervalMs`, `setting_refresh_*`.
- `setting_auto_connect`, `PREF_AUTO_CONNECT`, `PREF_LAST_DEVICE_*`, `changeAutoConnect`, `maybeAutoConnect`, `configureAutoReconnect`.
- `setting_about`, `AboutActivity`, `LicensesActivity`, `REPOSITORY_URL`, `appVersionName`, `license`, `source code`.
- no BMS parameter settings; no original `Protect*`, `Balance*`, `Electric*`, `Temperature*`, `Capacity*`, `System*`, `Function*`, `Init*`, `BluetoothPassword`, `Ota`, `ConnectResistance`, `VoltageCalibration`, `ProtectTimes`, `BMS*`, `LFP/NMC`, `closeSoc`, `factory`, `reset`, `clear`, `sleep`, `reboot`, `unbind`, `cloud`, `login`, `history`, `BluetoothName`, `appkey`, `password`, `OTA`, `AppCompat`, `ImmersionBar`, `battery optimization`, `privacy`.
- `MainActivity.changeSetting`, `changeAutoConnect`, `recreate`, `refreshLocalizedStatus`, `applyThemePreference`, `PREF_*`, `AppSettings`, `SharedPreferences`, `applyNight...`, `Locale`, `LocaleList`, `locales_config`, `values-zh-rCN`, `values`, `M3`, `SingleChoice`, `segmented`, `switch`, `dialog`, `about`, `licenses`.

## 6. 设备列表差异

### 原版

- `ScanBleDevicesActivity`, `ScanBleDevicesAdapter`, `BleDeviceController`, `BleDeviceListBean`, `BleDevice`, `BleManager`, `BleScanRuleConfig`, `serviceUuids`, `setScanTimeOut`, `startScan`, `cancelScan`, `scanBleDevicesBeanList`, `BleUtils.bleList`, `showConnectedDevice`, `addDevicesToList`, `clear`, `notifyDataSetChanged`, `notifyItemChanged`, `notifyLocalDevice`, `setData`, `setShowDevice`, `Screen/Battery`, `ScreenListActivity3`, `screen_tip`, `GuideActivity`, `QR`, `ZbarCodeScanActivity`, `ZBarConstants`, `search`, `edt_search`, `tv_search`, `MAC`, `name`, `address`, `SERVICE_UUID`, `CAMERA`, `FLASHLIGHT`, `GPS`, `ACCESS_FINE_LOCATION`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `REQUEST_CODE_*`, `PermissionX`, `PermissionHelper`, `goToAppSetting`, `SwipeRefreshLayout`, `already_connected`, `connect_fail`, `please_open_blue`, `gpsNotifyMsg`, `setting`, `password`, `appkey`, `bind`, `unbind`, `cloud`, `BleInfoUpdateHelper`, `SP_KEY_BLE_*`, `SavedDevice`, `UnBindDevice`, `Screen`, `Battery`, `Display`, `QR`.
- saved device list + bind/unbind; no OpenJBD.

### OpenJBD `DeviceListActivity/DeviceListScreen`

- `BluetoothLeScanner`, `ScanFilter`, `ScanSettings`, `SCAN_MODE_LOW_LATENCY`, `setReportDelay(0)`, `SCAN_MS=8000`, `LinkedHashMap`, `scanResults`, `recordScanResult`, `DiscoveredDevice`, `isDisplay`, `deviceName`, `RSSI`, `SignalBars`, `PullToRefreshBox`, `onRefresh`, `startScanWithPermissions`, `stopScan`, `onScanFailed`, `onBatchScanResults`, `onScanResult`, `PermissionRecovery.Request/OpenSettings`, `canShowAnyPermissionRationale`, `shouldOpenAppSettings`, `hasBlePermissions`, `requiredPermissions`, `ACTION_APPLICATION_DETAILS_SETTINGS`, `ACTION_BLUETOOTH_SETTINGS`, `ACTION_LOCATION_SOURCE_SETTINGS`, `isLocationEnabled`, `requestPermissions`, `onRequestPermissionsResult`, `onResume`, `waitingForAppSettings`, `toast`, `setStatus`, `setRefreshing`, `placeholder`, `no devices`, `scanner unavailable`, `Bluetooth off`, `location off`, `permission denied`, `scanning`, `found devices`, `EXTRA_DEVICE_ADDRESS`, `EXTRA_DEVICE_NAME`, `RESULT_OK`, `onSelect`, `onBack`, `unnamed`.
- `0003`, `hasScreenType`, `reverseMacBytes`, `toHex`, `forward`, `reversed`, `device_type_display`, `device_type_battery`, `ic_monitor`, `ic_battery`, `signal`, `rssi`, `dBm`, `address`, `name`, `refresh`, `pull-to-refresh`, `retry`, `grant permission`, `open app settings`, `Bluetooth settings`, `Location settings`, `retry scan`.
- no QR; no search; no saved list; no bind; no `ScreenListActivity3`; no `Guide`; no `CAMERA`; no `FLASHLIGHT`; no `GPS` permission; no `BLUETOOTH_ADVERTISE`; no `INTERNET`. Original `0003` -> screen label; OpenJBD `0003` -> `display` label only.
- simpler scan list vs original device management; no exhaustive original `Activity` list.

## 7. 全屏仪表盘差异

- **原版** no comparable Compose `DashboardActivity`; `CircleArcView`, `NowFragment`, `ScreenListActivity3`, `Screen/Battery`, `MPAndroidChart`, `History`, portrait, no `FLAG_KEEP_SCREEN_ON`, no `DashboardTheme`, no fullscreen `SystemBars`.
- **OpenJBD** `DashboardActivity`, `DashboardScreen`, `MainTopBar` `Dashboard`, `screenOrientation="landscape"`, `FLAG_KEEP_SCREEN_ON`, `DashboardTheme`, `SystemBars.enableDashboardEdgeToEdge`, `applyFullscreen`, `onWindowFocusChanged`, `onStart`, `safeDrawingPadding`, `TextAutoSize.StepBased`, `R.dimen.dashboard_*`, `TelemetryProgress`, `DashboardMetric`, `DashboardHeader`, `dashboard_live`, `dashboard_waiting_data`, `SOC`, `Voltage`, `Current`, `Power`, `onBack`, `collectAsStateWithLifecycle`.
- `DashboardScreen` does **not** show cell list/history/protection; only SOC/V/I/P + status. no original `ScreenListActivity3` screen-specific UI.

## 8. 原版独有 / OpenJBD 不保留的界面

- **Control**: `ControlFragment`, `BMSLock*`, `BMSControl`, `BMSAdjust`, `VoltageCalibration`, `ConnectResistance`, clear warning, reset capacity, auto balance, charge/discharge, current calibration, `factory`, `closeFactory`, `no_operation_permission`, `canableOperate`, `isLogin`, `SP_KEY_BLE_CONTROL_Auth`, `old/new`, `factoryResponse`, `closeFactoryResponse`, dialog/toast. → no control page.
- **History**: `HistoryFragment`, `MPAndroidChart`, `MyLineChart`, `LineData`, `LineDataSet`, `XAxis`, `YAxis`, `Legend`, `MarkerView`, `SampleMarkerView`, `BMSRealTime*`, `BMSRealTimeController`, `PeriodicJobService`, `BleChartHelper`, `RxTimeTool`, `Curve clear`, `No data`, `login`, `displayVoltage`, `historyStatus`, `SOCKET_SYNC_DATA`, `SOCKET_UPDATE_BASEINFO`, `BleInfoUpdateHelper`, `lineChartHistoryA/B/C`, `chartA/B/C`, Voltage/Current, Capacity/Current, Temperature/Current, `100min`, `5s`, `1min`, `deleteAll`. → no history/charts/local DB.
- **Mine/My/cloud**: `MyFragment`, login/register/forgot, `AddInfo`, `UnBind`, `CommonWeb`, `WebView`, `About`, `SelectLine`, `MyHttpClient`, `BleInfoUpdateHelper`, `NettyClient`, `SP_KEY_User*`, `SP_KEY_BLE_Bind*`, `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`, `POST_NOTIFICATIONS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `INTERNET`, `allowBackup`, `PRIVACY`, `USER_AGREEMENT`, `LOGIN_AGREE_PRIVACY`, `INIT_PRIVACY`, `unbind`, `bind`, `logout`, `delAccount`, `historyStatus`, `voltageStatus`, `initStatus`, `paramSet`, `line`, `cloud`, `Umeng`, `Tencent`, `web`, `contact`, `version`, `screen`, `QR`, `app key`, `password`, `factory`, `OTA`. → Settings + About; no accounts/cloud/unbind.
- **Parameter editing**: `InitSettings*`, `ProtectParams*`, `ProtectTimes`, `ElectricSettings*`, `TemperatureSettings*`, `BalanceSettings*`, `CapacityVoltmeter*`, `ConnectResistance`, `SystemSettings*`, `FunctionSetting*`, `VoltageCalibration`, `BluetoothPassword`, `BluetoothName`, `BluetoothInfo`, `closeSoc`, `LFP/NMC`, protect/balance/current/temperature/capacity/system/function/init/factory/reset/clear/sleep/reboot/resistance/NTC/FET/switch, `BMS*`, `BlueCmdUtils`, `ParamFormat`, `CommandDefineEntity`, `BMSBatchExec`, `BMSParams`, `BMSICType`, `BMSControl`, `BMSLock`, `BMSAdjust`, `BMSCloseSoc`, `BMSClearPasswd`, `BMSPasswd*`, `BMSTransfer`, `BLEName`, `Ota`, `cloud`, `login`, `canableOperate`, `isLogin`, `SP_KEY_BLE_*`, `no_operation_permission`, `rootPsw`, `appkey`, `BMSFactory`, `BMSCloseFactory`, `BMSNTC`, `BMSFunction`, `BMSBalance`, `BMSResistance`, `BMSProtectionStat`, `BMSReadChargeHistory`, `BMSSetChargeTime`, `BMSSwitch`, `BMSManufacturer`, `BMSBaseInfo`, `BMSBatteryVoltage`. → no editing.
- **OTA/firmware**: `OtaActivity`, `com.telink.ota`, `DownloadIntentService`, `FileProvider`, `REQUEST_INSTALL_PACKAGES`, `NEW_FIRMWARE_UPDATE`, `MSG_UPGRADE_SWITCH`, `BLEName`, `OtaSetting`, `startOta`, `stopOta`, `readRawFirmware`, `readFirmware`, `select OTA`, `service/characteristic`, `setReadInterval`, `speed`, `progress`, `firmware version`, `app update`, `checkUpdate`, `VersionResponseBean*`, `INTERNET`, `READ/WRITE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `APK`, `foundVersion`, `found_firmware`, `to_upgrade`, `start_upgrade`, `select_ota`, `speed_desc`, `BleUtils.icType`, `softwareVersion`, `mSerial`, `showOtaDialog`, `MSG_*`, `Download*`, `Provider`. → no OTA/app update.
- **QR/设备绑定/显示器**: QR `ZbarCodeScanActivity`, `ZBarConstants`, `CAMERA`, `FLASHLIGHT`, MAC scan, `ScreenListActivity3`, `Screen`, `Battery`, `Screen/Battery`, `isDeviceType`, `0003`, `screen`, `display`, `UnBindDevice`, `UnBind`, `bind`, `BleDeviceController`, `BleDeviceListBean`, `BleInfoUpdateHelper`, `SOCKET_BIND*`, `SOCKET_UNBIND*`, `SP_KEY_BLE_Bind*`, `Guide`, `screen tip`, `cloud`. → no QR; `0003` label only.
- **云/账号/权限**: login/register/forgot, `UnBind`, `My`, `CommonWeb`, `WebView`, `About`, `Privacy`, `UserProtocol`, `MyHttpClient`, `Retrofit`, `OkHttp`, `Netty`, `BleInfoUpdateHelper`, `UpDeviceInfoHelper`, `BleInfoTime`, `MSG_SEND_HEART_BEAT`, `SOCKET_*`, `HTTP_*`, `SP_KEY_User*`, `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`, `SP_KEY_BLE_DATA_SCOPE`, `SP_KEY_BLE_Bind*`, `DevicePermissionBean`, `BindStatusBean`, `PRIVACY`, `USER_AGREEMENT`, `INTERNET`, `allowBackup`, `Umeng`, `Tencent`, `CAMERA`, `FLASHLIGHT`, `READ/WRITE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `REQUEST_INSTALL_PACKAGES`, `KILL_BACKGROUND_PROCESSES`, `VIBRATE`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_PRIVILEGED`, `DYNAMIC_RECEIVER`, `FileProvider`, `InitializationProvider`, `JobScheduler`, `DownloadService`, `QR`, `screen`, `OTA`, `history`, `cloud`. → no such in OpenJBD.

## 9. 本地化 / 主题 / 无障碍差异

- **原版** many `values-*` locales, `values-en`, Chinese `values`, `AppUtils.isChineseLanguage`, `BleUtils.isChinese`, `R.string`, `AppCompat`, `ImmersionBar`, portrait, no app-level `C/F`, no Material3 audit.
- **OpenJBD** default `values` English, `values-zh-rCN`, `locales_config.xml`, `android:localeConfig`, `VALUE_SYSTEM`, `VALUE_ZH`, `VALUE_EN`, `Locale.SIMPLIFIED_CHINESE`, `Locale.ENGLISH`, `Locale.setDefault`, `LocaleList`, `setLocales`, `setLocale`, `preferredContext`, `applyThemePreference`, `MODE_NIGHT_*`, `values-night`, `Material3`, `WCAG`, `supportsRtl`, `Material3ResourceTest`, no middle dot `U+00B7 U+0387 U+2022 U+2027 U+2219 U+22C5 U+30FB U+FF65`, `translatable=false`, strings parity, `formatted`, `placeholder`, `plural`, `RTL`, `tabular`, `displayText`.
- `temp_unit` C/F only OpenJBD; original temps C + `BleCommand.TemperatureConversion`, `SendTemperatureConversion`, `txt_humidity`, `BMSAdjustCMDEntity.setTempContent`.
- OpenJBD `recreate`, `refreshLocalizedStatus`, `PREF_THEME`, `PREF_LANGUAGE`, `VALUE_AUTO→system`, `Theme.Material3.DayNight.NoActionBar`, `DashboardTheme`, `SystemBars`, `edge-to-edge`, `FLAG_KEEP_SCREEN_ON`, `TextAutoSize`, `semantics`, `liveRegion`, `heading`, `contentDescription`, `clearAndSetSemantics`, `mergeDescendants`, `Role`, `testTag`, scroll restoration, `48dp`, `RTL`, `WCAG 4.5/3.0`, no middle dot; original `ImmersionBar`, `AppCompat`, portrait.

## 10. 界面差异结论

- 原版是 **功能完整的 Android Views 管理 App**：`History/Control/RT/Params/My`, 编辑/控制/OTA/云/密码/QR/历史页面, portrait.
- OpenJBD 是 **只读 Compose Material 3 监视器**：`Overview/Parameters/Settings`, `DeviceList`, `Dashboard`, `About/Licenses`, no `Control/History/My`, no editable BMS, no QR/cloud/OTA/history, no password, adaptive + landscape dashboard.
- **不罗列原版所有 `Activity`**；差异按 `RT`, `Params`, `Control`, `History`, `My`, `OTA`, `Bluetooth`, `cloud`, `QR`, `screen`, `settings`, `dashboard`, `localization`, `accessibility` 分类。
