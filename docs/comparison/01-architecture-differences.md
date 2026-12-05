# 架构差异

## 1. 技术栈

| 维度 | 原版 | OpenJBD |
|---|---|---|
| 语言 | Java + Kotlin 混合；多数 `.java`, 部分 Kotlin 编译产物 | 100% Kotlin |
| 模块 | 多库反编译包：AppCompat、AndroidX、RxJava、Retrofit/OkHttp、Gson、EventBus、FastBle、inuker、Telink、MPAndroidChart、PermissionX、QR、Umeng 等 | 单模块 `:app`, 不引入原版第三方 BLE/网络/图表库 |
| DI | 无 Hilt/Dagger；手工单例 `BluetoothUtil`, `BleManager`, `EventBus`, `SPUtils`, `MyHttpClient`, `NettyClient`, `BleChartHelper`, `BMSRealTimeController`, `BleDeviceController` | Hilt `@HiltAndroidApp`, `@Singleton`, `@AndroidEntryPoint`, `@ApplicationContext`, `@Inject`, KSP；`OpenJbdApplication` |
| UI | `AppCompatActivity`, `BaseActivity`, `BaseFragment`, `BaseLazyFragment`, XML layouts, `RecyclerView`, `ViewPager`, `RadioGroup`, `Switch`, `Dialog`, `Toast`, `ImmersionBar`, `QMUITipDialog` | Jetpack Compose + Material 3, `Scaffold`, `NavHost`, `NavigationBar`, `NavigationRail`, `PullToRefreshBox`, `SingleChoiceSegmentedButtonRow`, `TextAutoSize`, `OpenJbdTheme`, `ComposePageContent`, `SystemBars` |
| 异步 | `Handler`, `CountDownTimer`, `SystemClock`, `Thread`, `JobScheduler`, `RxJava`, `EventBus`, `ResponseAsyncTask`, `LinkedBlockingQueue`, `ExecutorService` | Kotlin `StateFlow`, `Handler(Looper.getMainLooper())`, `ArrayDeque`, `BluetoothGattCallback`, sequential command draining；无 RxJava/EventBus |
| BLE | FastBle `BleManager`, `BleScanRuleConfig`, `BleGattCallback`, `BleNotifyCallback`, `BleWriteCallback`, `BleMtuChangedCallback`; inuker `BluetoothService`; Telink OTA | 直接 `BluetoothManager`, `BluetoothAdapter`, `BluetoothLeScanner`, `BluetoothGatt`, `BluetoothGattCallback`, `ScanFilter`, `ScanSettings`, `BluetoothGattCharacteristic`, `BluetoothGattDescriptor`; `@SuppressLint("MissingPermission")`; API 31/33 分支 |
| 网络 | `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `usesCleartextTraffic`, `MyHttpClient`, `BleInfoUpdateHelper`, `NettyClient`, `DownloadIntentService`, `FileProvider`, `cloud.jiabaida.com`, Umeng/Tencent | 无网络代码；无 `INTERNET`; About 仅打开外部浏览器；App 自身不联网 |
| 本地存储 | `SharedPreferences`, `SPUtils`, `SP_KEY_*`; 本地 `BMSRealTimeController`, `BleDeviceController`, `BMSRealTimeDataBean`, `BleDeviceListBean`, `BmsBaseInfoBean`; `allowBackup=true`, external storage | 仅 `SharedPreferences("openjbd_settings")`; `AppSettings`; `allowBackup=false`; 无 DB |
| 测试 | 反编译产物未见等同 `app/src/test` / `androidTest` 结构 | JUnit4 + kotlinx-coroutines-test; Compose UI tests; `Material3ResourceTest`, `PermissionRecoveryTest`, `JbdFrameTest`, `JbdFrameAssemblerTest`, `JbdParserTest`, `BmsTestData`, `BmsTestRules`, `withoutBmsAutoConnect`; `deploy-debug.ps1`, `tests/deploy-debug.Tests.ps1` |

## 2. 状态模型

### 原版

- `BluetoothUtil` 单例持有 `BleDevice mbleDevice`, `LinkedBlockingQueue<BMSCommandEntity> cmdQueue`, `HashMap<String, ArrayList<BMSCommandEntity>> cmdWaitingList`, `ExecutorService responseExecutor`, `byte[] readContent`, `Queue<byte[]> mDataQueue`, `TestLine`, `penetrateData`, `appLastConnectBelMap`, `isCanAutoConnect`.
- `BMSCommandEntity` 持有 `cmd`, `rwMode`, `cmdContent`, `cmdApi`, `cmdApiString`, `contentLength`, `returnContent`, `srcDatas`, `readState`, `responseStatus`, `mCmdResponse`, `retryTime=3`, `cmdTryTimes`, `responseTimeout=2000`, `responseable`, `lastSendTime`, `supportVersion`, `paramField`, `paramBefore`, `paramAfter`, `beforeRemark`, `afterRemark`.
- `readState`: `COMMAND_SENDABLE=0`, `READ_STATE_WAIT=1`, `READ_STATE_READING=2`, `READ_STATE_END=3`.
- `RESPONSE_SUCCESS=0`, `RESPONSE_DATA_ERROR=-1`, `RESPONSE_TIMEOUT=-2`, `RESPONSE_UNRESPONSE=-10000`.
- `EventBus`/`EventBusMsg` 发布 UI、BLE、密码、云、OTA、参数事件；各 `Activity/Fragment` 自行订阅；`CustomActivityManager`, `BaseActivity`, `BaseFragment` 管理生命周期。
- `BMSRealTimeController` 保存历史快照；`BleDeviceController` 保存设备；`SPUtils` 保存设置/账号/设备。

### OpenJBD

- `@Singleton BmsRepository` 持有 `MutableStateFlow<BmsUiState>`, 对外 `StateFlow`, `getSnapshot`, `update`.
- `BmsUiState` 不可变 `data class`: `connected`, `connectionState`, `deviceName`, `deviceAddress`, `status`, `basicInfo`, `cellVoltages`, `deviceInfo`, `updatedAtMillis`.
- `withConnectionState`, `withBasicInfo`, `withCellVoltages`, `withDeviceInfo`, `disconnected`, `withConnectionState(...)`; 每个 `with*` bump `updatedAtMillis`, 防 `StateFlow` 去重；`refreshLocalizedStatus` 依赖重新发射。
- `BmsConnectionManager` 是唯一状态写入方；UI `collectAsStateWithLifecycle()`.
- `ConnectionState` 18 个: `DISCONNECTED`, `CONNECTING`, `DISCOVERING_SERVICES`, `ENABLING_NOTIFICATIONS`, `READING`, `WAITING_RECONNECT`, `BLUETOOTH_UNAVAILABLE`, `BLUETOOTH_OFF`, `PERMISSION_REQUIRED`, `INVALID_DEVICE`, `CONNECTION_FAILED`, `SERVICE_DISCOVERY_FAILED`, `SERVICE_NOT_FOUND`, `CHARACTERISTICS_NOT_FOUND`, `NOTIFICATIONS_FAILED`, `ERROR`, `PARSE_ERROR`, `READY`.
- `JbdBasicInfo`, `JbdCellVoltages`, `JbdDeviceInfo` 不可变；`JbdDeviceInfo.with*`, custom `copy`, `EMPTY`, `hasAnyField`.
- 无 `EventBus`, 无原版 `SP_KEY_*` 多页面事件, 无原版 `isOldVersion/icType` 分支。

## 3. 线程模型

### 原版

- FastBle 回调 + `Handler` + `EventBus(MAIN)` + `responseExecutor` + `SystemClock.sleep` + `SendCMDThread` + `CommandRunThread`。
- `CommandRunThread` 继承 `Thread`; 其 `run()` 在反编译输出中未还原，原版重试/节流细节不能完全从静态文件确认。
- `NowFragment` 启动 `SendCMDThread`, `pauseThread`, `onPause`, `onResume`, `threadPause`, `threadResume`, `MSG_*`.
- `PeriodicJobService` 用 `JobScheduler` 每分钟触发 `BleChartHelper.sendCmd`.
- `BMSCommandEntity` `setCmdResponse`, `ICMDResponse.success/fail`; `BluetoothUtil.ResponseAsyncTask` `executeOnExecutor`.

### OpenJBD

- `connectGatt` 不传 `Handler`; GATT 回调可能在 binder thread。
- `BmsConnectionManager.updateState` 检查 `Looper.myLooper()==Looper.getMainLooper()`, 非主线程 `handler.post`; read-modify-write 串行到 main looper。
- 单命令 `ArrayDeque<CommandRequest>`, `writeInFlight`, `currentCommand`, `drainCommandQueue`, `sendCommand`, `completeCurrentCommand`, `commandTimeoutRunnable`.
- 帧 `frameAssembler.append`, 再 main `handler.post` `JbdParser`.
- `handler` main looper; `setRefreshInterval`, `setAutoReconnect`, `cancelReconnect`, `disconnect`, `scheduleReconnect`.
- 无 `Handler` GATT arg; `@SuppressLint("MissingPermission")` + `hasConnectPermission` API31+ `BLUETOOTH_CONNECT`.

## 4. 命令队列差异

| 原版 | OpenJBD |
|---|---|
| `LinkedBlockingQueue<BMSCommandEntity>` + `cmdWaitingList` keyed by `cmdApiString`; `notifyAll`; `readState`; `readContent`; `readComplete`; `readFailed`; `mDataQueue`; `penetrateData`; `CountDownTimer(3000,500)` 重发 `mDataQueue.peek()`; `BMSTransferCMDEntity` `cmdQueue.clear`; `cmdWaitingList.clear`; `responseTimeout=2000`; `retryTime=3`; `cmdTryTimes`; `cmdTryEnable`; `clearCmdTry`; `responseable`; `CommandRunThread`; `ResponseAsyncTask` | `ArrayDeque<CommandRequest>`; `commandQueue.clear`; `writeInFlight`; `currentCommand`; `COMMAND_TIMEOUT_MS=2200`; no per-command retry; no `cmdWaitingList`; no `penetrate`; no `ResponseAsyncTask`; `CommandKind`; `responseCommand`; `JbdCommands.readCommand`; `completeCurrentCommand` on matching response or timeout |
| 原版 `COMMAND_SENDABLE`, `READ_STATE_*`, `RESPONSE_*` | OpenJBD no per-command state; `PARSE_ERROR`, `ConnectionState` |

## 5. 协议层结构差异

原版 `protocol` 等同物分散在 `entity/` + `util/` + `BleCommand` + `BMS*CMDEntity` + `ParamFormat` + `CommandDefineEntity`。OpenJBD 独立 `protocol/`:

- `JbdCommands`: frame builder/checksum/read/write/factory/extended.
- `JbdFrame`: boundary/length/checksum/status.
- `JbdFrameAssembler`: split/coalesced/malformed handling.
- `JbdParser`: `parseBasicInfo`, `parseCellVoltages`, `parseText`, `parseSerialNumber`, `parseExtendedParams`, `u16`, `s16`, `textFromBytes`, `hexFromBytes`, `GB2312`.
- `JbdBasicInfo`, `JbdCellVoltages`, `JbdDeviceInfo`, `JbdParseException`.
- `ble/BleConstants`.
- no `ParamFormat`, no `CommandDefineEntity`, no `BMSBatchExecCMDEntity`, no `BMSParamsCMDEntity`, no `BMS*CMDEntity` write layer.

## 6. 持久化差异

| 原版 | OpenJBD |
|---|---|
| `SPUtils`, `SharedPreferences`, `SP_KEY_*`, `SP_KEY_BLE_*`, `SP_KEY_User*`, `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`, `SP_KEY_UserToken`, `SP_KEY_UserName`, `SP_KEY_UserPwd`, `SP_KEY_UserEmail`, `SP_KEY_UserPhone`, `SP_KEY_Log`, `SP_KEY_BLE_DeviceInfo`, `SP_KEY_BLE_MAC`, `SP_KEY_BLE_Name`, `SP_KEY_BLE_BindDevice`, `BleVersion`, `BleproductDate`, `PRIVACY`, `allowBackup=true` | 仅 `openjbd_settings`; `theme`, `language`, `temp_unit`, `refresh_interval_ms`, `auto_connect`, `last_device_address`, `last_device_name`; no `CAMERA`, no external storage, no DB, `allowBackup=false` |
| `BMSRealTimeController`, `BMSRealTimeDataBean`, `BleDeviceController`, `BleDeviceListBean`, `BmsBaseInfoBean`, `PeriodicJobService`, `BleChartHelper`, `HistoryFragment`, `BMSRealTime*`, `BleInfoUpdateHelper`, `SOCKET_SYNC_DATA`, `SOCKET_UPDATE_BASEINFO`, `historyStatus` | no local history, no chart DB, no cloud sync |
| `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `requestLegacyExternalStorage`, `FileProvider`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `KILL_BACKGROUND_PROCESSES`, `VIBRATE`, `INTERNET`, `usesCleartextTraffic`, `allowBackup=true` | no such storage/network/service permissions; no backup |

## 7. 关键差异结论

- OpenJBD 的架构更小、更显式、更可测；原版更大、事件驱动、功能更全但更复杂。
- OpenJBD 把 BLE 生命周期、协议解析、UI 状态、设置拆成 `BmsConnectionManager`, `protocol/`, `BmsRepository`, `AppSettings`.
- 原版把 BLE、参数、云、OTA、历史、账号、UI 放在大量 `Activity/Fragment/Entity/Util` 和 EventBus 事件中。
- OpenJBD 的 `PARSE_ERROR`, `WAITING_RECONNECT`, `updatedAtMillis`, `JbdFrameAssembler`, `JbdDeviceInfo` 是原版没有或不够显式的增强。
