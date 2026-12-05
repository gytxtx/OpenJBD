# 连接与运行行为差异

## 1. 连接流程

### 原版

- `ScanBleDevicesActivity`: FastBle scan `FF00`, `setScanTimeOut(3000)`, `startScan`, `cancelScan`, `setServiceUuids`, `setAutoConnect(false)`, search, QR, MAC, saved `BleDevice`, `Screen/Battery`, `GPS`, permissions, `GuideActivity`, `ScreenListActivity3`, `CustomActivityManager`, `EventBus`.
- `BleGattCallback.onConnectSuccess`: `setBleDevice`, `openNotify`, `sendAppKey`, `SP_KEY_BLE_DeviceInfo`, `SP_KEY_BLE_MAC`, `SP_KEY_BLE_Name`, `isCanAutoConnect`, `BleUtils.isCheckOta`, `BleManager.cancelScan`, `BleManager.disconnect`, `BleManager.destroy`, `MSG_*`.
- `onConnectFail`, `onDisConnected`, `onStartConnect`; `showLoading`, `hideLoading`, `connect_fail`, `active_disconnected`, `MSG_APP_BLE_DISCONNECTED`, `MSG_BLE_DISCONNECTED`, `MSG_APP_BLE_NOTIFY_SUCCESS`, `MSG_APP_BLE_GET_RANDOM`.
- original `BleManager.notify`, `openIndicate`, `closeNotify`, `setMtu`, `writeData`, `writeDataToDevice`, `writeDataToDevice2`, `send`, `readData`.
- original `NowFragment` can `BleManager.connect`, `disconnect`, `changeBle`, `checkPermissions`, `checkGPSIsOpen`, `showPswDialog`, `pswPass`, `pswError`, `sendAppKey`, `cleanPsw`, `sendFactoryCmd`, `getOldParams`.
- original `BleInfoUpdateHelper` cloud heartbeat/login/bind/permissions/update; `NettyClient`; no OpenJBD equivalent.

### OpenJBD

- `connect(address,name)` → `connectInternal(address,name,false)`, `CONNECTING`.
- prechecks `adapter==null` `BLUETOOTH_UNAVAILABLE`; `hasConnectPermission` `PERMISSION_REQUIRED`; `adapter.isEnabled` `BLUETOOTH_OFF`; `IllegalArgumentException` `INVALID_DEVICE`.
- `getRemoteDevice`, `connectGatt(context,false,gattCallback)`, no `Handler`.
- `STATE_CONNECTED` → `hasConnectPermission`, `connected=true`, `reconnectAttempts=0`, `DISCOVERING_SERVICES`, `discoverServices`.
- `onServicesDiscovered` `GATT_SUCCESS`, `getService(FF00)`, `WRITE FF02`, `NOTIFY FF01`, `SERVICE_NOT_FOUND`, `CHARACTERISTICS_NOT_FOUND`, `ENABLING_NOTIFICATIONS`, `enableNotifications`, `NOTIFICATIONS_FAILED`.
- `enableNotifications` `setCharacteristicNotification`, CCCD, API33 branch, `ENABLE_NOTIFICATION_VALUE`; `onDescriptorWrite` `GATT_SUCCESS` → `startReading`.
- `startReading` `READY`, `handler.postDelayed(pollRunnable,500ms)`.
- `STATE_DISCONNECTED` clear queue/write state, `frameAssembler.reset`, `closeGattIfPermitted`, `publishDisconnected`, `scheduleReconnect`.
- `disconnect` `disconnectInternal(true)`, `intentionalDisconnect`, `cancelReconnect`, `disconnect`, `gatt.disconnect`, `gatt.close`, no `BleManager.destroy`; `setAutoReconnect`.
- `hasConnectPermission` API31+ `BLUETOOTH_CONNECT`; `closeGattIfPermitted`; `@SuppressLint("MissingPermission")`.
- no appkey/password/cloud.

## 2. 命令队列与写入

### 原版

- `send(BMSCommandEntity)`, `send(...,ICMDResponse)`, `cmdQueue`, `cmdWaitingList`, `CommandRunThread`, `notifyAll`, `readState`, `readContent`, `mDataQueue`, `writeData`, `BleManager.write`, `BleWriteCallback`, `onWriteSuccess`, `onWriteFailure`, `penetrate`, `CountDownTimer`, `RESPONSE_*`, `readComplete`, `readFailed`, `responseExecutor`, `ResponseAsyncTask`, `EventBus`.
- `cmdWaitingList` keyed `getCmdApiStr`, `cmdQueue.clear`, `cmdWaitingList.clear`, `BMSTransferCMDEntity`, `MSG_*`, `pause/resume`, `SystemClock.sleep`, `SendCMDThread`, `PeriodicJobService`.
- `responseTimeout=2000`, `retryTime=3`, `cmdTryTimes`, `cmdTryEnable`, `clearCmdTry`, `responseable`, `READ_STATE_*`, `COMMAND_SENDABLE`.
- `CommandRunThread.run` not restored in original output; retry ordering can't be fully confirmed statically.

### OpenJBD

- `ArrayDeque<CommandRequest>`, `commandQueue.addLast`, `pollFirst`, `clear`.
- `currentCommand`, `writeInFlight`, `drainCommandQueue`, `sendCommand`, `onCharacteristicWrite`, `onCharacteristicChanged`, `completeCurrentCommand`.
- `COMMAND_TIMEOUT_MS=2200`, `commandTimeoutRunnable`; on write success arm timeout; on write failure complete; on matching response complete; no retry.
- `CommandRequest.read`, `CommandKind`, `responseCommand`, `JbdCommands.readCommand`, `JbdCommands.openFactoryMode`, `closeFactoryMode`, `readExtendedParams`.
- `onCharacteristicChanged` `frameAssembler.append`, main `handler.post`, `JbdParser`, `PARSE_ERROR`, `completeCurrentCommand` on matching response even if parse fails.
- no `cmdWaitingList`, `readContent`, `readState`, `penetrate`, `mDataQueue`, `ResponseAsyncTask`, `retryTime`, `cmdTry*`, original `RESPONSE_*`.

## 3. 轮询

### OpenJBD

- `pollRunnable` skip if `!connected || writeInFlight || currentCommand!=null || commandQueue.isNotEmpty`.
- `enqueuePollCycle`: `CMD_BASIC_INFO=0x03`, `CMD_CELL_VOLTAGE=0x04`.
- `drainCommandQueue`: sequential `pollFirst`, `sendCommand`; empty → `handler.postDelayed(pollRunnable, refreshIntervalMs)`.
- `refreshIntervalMs=max(1000, interval)`, default `2000`.
- `setRefreshInterval`, UI `1000/2000/5000/10000`, `MainActivity.changeSetting`, `AppSettings`, `PREF_REFRESH_INTERVAL_MS`.
- `500ms` after notifications before first poll.
- `setRefreshInterval` re-arms `pollRunnable` if connected.
- no background service, no `JobScheduler`, no history sampling.

### 原版

- `NowFragment` `SendCMDThread` `while(true)`, `pauseThread`, `onPause`, `onResume`, `isPause`, `threadPause`, `threadResume`, sends `BMSBaseInfoCMDEntity` `0x03` + `BMSBatteryVoltageCMDEntity` `0x04`, `SystemClock.sleep(2000L)`, `sendFactoryCmd`, `getOldParams`, `mCellOverVoltage`.
- `BleInfoTime=1000` constant; `NowFragment` observed loop uses 2000ms; `counter%30`; `UpdateNowData`.
- `PeriodicJobService` `JobScheduler` `JOBID=100`, `InterValTime=DateUtils.MILLIS_PER_MINUTE`, `onStartJob` `BleChartHelper.sendCmd`, `startScheduler`, `cancelScheduler`.
- `BleChartHelper` sends `0x03` + `0x04`, inserts `BMSRealTimeDataBean`, `BMSRealTimeController`.
- `HistoryFragment` refresh `5000ms`, `100`-minute window, `chartAverageTimeNum`, `BMSRealTimeController.searchByWhereTime`, `deleteAll`, `getDBChartData`.
- original `BleInfoUpdateHelper` cloud `MSG_SEND_HEART_BEAT`, `sendHeartPkg`, `SOCKET_HEARTBEAT`, `SOCKET_SYNC_DATA`, `postPenetrateBackService`, `UpDeviceInfoHelper`, no OpenJBD.
- no user-configurable refresh in original read code; `setMtu`, `writeData`, `penetrate`, etc.; OpenJBD `setting_refresh_interval`.

## 4. 工厂模式 / 扩展读取

### OpenJBD

- `extendedInfoRequested` false initially; first `enqueuePollCycle` adds extended; set true; reset on `connectInternal(!reconnect)`.
- sequential `CommandKind` `FACTORY_MODE`, `CLOSE_FACTORY_MODE`, `SERIAL_NUMBER`, `BARCODE`, `MANUFACTURER`, `BATTERY_MODEL`, `EXT_RATINGS`, `EXT_BMS_ADDRESS`, `EXT_BMS_MODEL`.
- `CMD_FACTORY_MODE` `0x00 0x56 0x78`; `CMD_CLOSE_FACTORY_MODE` `0x01 0x00 0x00`.
- `0xFA` `readExtendedParams` `start,len`; `applyExtendedParams`; `JbdDeviceInfo`.
- read-only; no param write, no calibration, no OTA.

### 原版

- `NowFragment.sendFactoryCmd` `BMSFactoryModeCMDEntity`, `getOldParams`, `BMSBatchExecCMDEntity('$')`, `mCellOverVoltage`, `BMSCloseFactoryModeCMDEntity`.
- `BluetoothInfoActivity`, `BlueCmdUtils`, `BalanceSettings*`, `CapacityVoltmeter*`, `ConnectResistance`, `ElectricSettings*`, `FunctionSetting*`, `InitSettings*`, `ProtectParams*`, `SystemSettings*`, `TemperatureSettings*`, `VoltageCalibration`.
- original `mCellOverVoltage` read; charge-time estimate `mCellOverVoltage<4000`, `RSOC>=95`, `nominalPower`, `learnCapacity`, `isOldVersion`. OpenJBD `chargeEstimate` `learnedOrNominalAh`, no cell-overvoltage threshold read.
- original close factory `00 00` default and `setInit 28 28`; see protocol doc.
- original `BMSICTypeCMDEntity` read `0x00` `0xA5` `00 00`, `icType`, `isOldVersion`; OpenJBD no.

## 5. 自动连接 / 自动重连

### OpenJBD

- `autoReconnectEnabled`, `intentionalDisconnect`, `reconnectScheduled`, `autoReconnectAddress`, `autoReconnectName`, `reconnectAttempts`.
- `setAutoReconnect(enabled,address,name)`, `shouldAutoReconnect`, `scheduleReconnect`, `reconnectRunnable`, `cancelReconnect`.
- `WAITING_RECONNECT`, `AUTO_RECONNECT_BASE_DELAY_MS=5000`, `AUTO_RECONNECT_MAX_DELAY_MS=30000`, `5s * reconnectAttempts`, cap `30s`, `reconnectAttempts=0` on success/disable.
- `MainActivity.maybeAutoConnect`, `PREF_AUTO_CONNECT`, `PREF_LAST_DEVICE_ADDRESS`, `PREF_LAST_DEVICE_NAME`, `INVALID_DEVICE`, `status_auto_connect_*`, `status_reconnecting`, `status_reconnect_cancelled`, `reconnect_banner_title`, `action_cancel_reconnect`.
- `failConnection`, `publishDisconnected`, `handleConnectPrecheckFailure`, `closeGattIfPermitted`.
- `setting_auto_connect`, `changeAutoConnect`, `configureAutoReconnect`.
- no appkey/password/cloud reconnect.

### 原版

- FastBle `setAutoConnect`, `BleManager`, `isCanAutoConnect`, `appLastConnectBelMap`, saved `SP_KEY_BLE_DeviceInfo`, `SP_KEY_BLE_MAC`, `SP_KEY_BLE_Name`, `MainV2Activity`, `StartPageActivity`, `ScanBleDevicesActivity`, `NowFragment`, `BleManager.disconnect`, `BleManager.destroy`, `BleManager.cancelScan`, `MSG_APP_BLE_DISCONNECTED`, `MSG_BLE_DISCONNECTED`, `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`.
- original reconnect not as explicit `WAITING_RECONNECT 5s*n cap30s` in app code; exact FastBle retry not restored.
- `PeriodicJobService`, `JobScheduler`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `battery_setting`, cloud `sendHeartPkg`, `SP_KEY_BLE_Auth`, `rootPswCheckStatus`, `isHaveAppKey`, `blePswStatus`, `BleUtils`, no OpenJBD.
- `SP_KEY_BLE_DeviceInfo`, `SP_KEY_BLE_MAC`, `SP_KEY_BLE_Name`, `SP_KEY_BLE_BindDevice`, `PREF_*`, `BleUtils.bleList`, `Screen/Battery`, `changeBle`, `UnBindDevice`, `BleDeviceController`.

## 6. 错误处理差异

### OpenJBD

- `JbdParseException`, `PARSE_ERROR`, `status_parse_error`.
- non-zero `status`, bad `0xDD/0x77`, bad length, bad checksum, too short, `Odd cell-voltage payload length`, `Basic-info payload too short`, `Not a basic-info frame`, `Not a cell-voltage frame`, `Not an extended-params frame`, `BMS returned status`, `Extended-params payload too short`, `Serial-number payload too short`, `JbdParseException`.
- `JbdFrameAssembler` drop malformed; `PARSE_ERROR` `ConnectionState`; `completeCurrentCommand`; no crash; no `readFailed` retry.
- `connectGatt` `IllegalArgumentException`; `GATT_SUCCESS`; `status`; `SERVICE_DISCOVERY_FAILED`, `SERVICE_NOT_FOUND`, `CHARACTERISTICS_NOT_FOUND`, `NOTIFICATIONS_FAILED`, `CONNECTION_FAILED`, `BLUETOOTH_*`, `PERMISSION_REQUIRED`, `INVALID_DEVICE`, `ERROR`, `PARSE_ERROR`.
- `refreshLocalizedStatus`, `PARSE_ERROR` keeps `connected`, status; no cloud error.

### 原版

- `formatParams=false`, `RESPONSE_DATA_ERROR`, `RESPONSE_TIMEOUT`, `RESPONSE_UNRESPONSE`, `RESPONSE_SUCCESS`, `readFailed`, `readComplete`, `retryTime=3`, `cmdTryTimes`, `pending`, `pass-through`, `EventBus`, `hideLoading`, `showMsg`, `showDefaultMsg`, `txt_Settingfailed`, `txt_Setsuccessfully`, `operation_failed`, `operation_succeeded`, `operation_timeout`, `connect_fail`, `password_error`, `no_operation_permission`, `txt_my_gologin`, `active_disconnected`, `MSG_*`, `IdsLog`, `LogUtils`, `TestLine`, `SP_KEY_Log`, `DEBUG_SAVE`.
- `BMSBaseInfoCMDEntity` `IllegalArgumentException`, `UnsupportedEncodingException`, `BMSBatteryVoltageCMDEntity` `ArrayIndexOutOfBoundsException`, `BMSParamsCMDEntity` try/catch, original `readContent` checksum failure, `0x03/0x04` mismatch.
- original `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`, `canableOperate`, `isLogin`, `rootPswCheckStatus`, `isHaveAppKey`, `blePswStatus`, `no_operation_permission`, `HTTP_*`, `SOCKET_*`, `BleInfoUpdateHelper`, `NettyClient` errors; no `PARSE_ERROR`.

## 7. 只读 vs 原版写

OpenJBD:
- no user-level `0x5A`; only `openFactoryMode/closeFactoryMode` `0x5A`; extended uses `0xA5 0xFA`.
- `JbdCommands.writeCommand` exists at protocol layer but app doesn't expose; no UI write; no `BMSBatchExec`; no `BlueCmdUtils`.
- read-only `chargeEnabled/dischargeEnabled`, `protectionState`, `balanceStates`; no control.
- `AGENTS.md` no user-facing parameter modification/calibration/OTA; `docs/protocol.md` read-only factory.

原版:
- `0x5A`, `BMS*CMDEntity`, `CommandDefineEntity`, `ParamFormat`, `BMSBatchExec`, `BlueCmdUtils`, `BMSControl`, `BMSLock`, `BMSAdjust`, `BMSCloseSoc`, `BMSParams`, `BMSICType`, `BMSNTC`, `BMSFunction`, `BMSBalance`, `BMSResistance`, `BMSProtectionStat`, `BMSReadChargeHistory`, `BMSSetChargeTime`, `BMSSwitch`, `BMSPasswd*`, `BMSClearPasswd`, `BLEName`, `BMSTransfer`, `Ota`, cloud `SOCKET_*`.
- read-only behavior not enforced; parameter-setting UI gated by `canableOperate`, `isLogin`, `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`, `rootPswCheckStatus`, `blePswStatus`, `isHaveAppKey`, `isOldVersion`, `displayInit`, `no_operation_permission`, `queryDevicePermissions2`, `DevicePermissionBean`, `BindStatusBean`, `SP_KEY_BLE_*`, `HTTP_PERMISSION`, `SOCKET_PERMISSION`.
