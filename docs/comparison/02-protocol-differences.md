# 协议差异

## 1. BLE GATT

原版与 OpenJBD 使用相同 JBD/小象 BLE 槽位：

| | UUID |
|---|---|
| Service | `0000ff00-0000-1000-8000-00805f9b34fb` |
| Notify | `0000ff01-0000-1000-8000-00805f9b34fb` |
| Write | `0000ff02-0000-1000-8000-00805f9b34fb` |
| CCCD | `00002902-0000-1000-8000-00805f9b34fb` |

差异：

- 原版通过 FastBle `BleManager` `notify`, `write`, `openIndicate`, `stopIndicate`, `setMtu`, `cancelScan`, `connect`, `disconnect`, `disconnectAllDevice`, `destroy`; `com.inuker.bluetooth.library.BluetoothService`; scan `serviceUuids={FF00}`.
- OpenJBD 直接 `BluetoothGatt`; `setCharacteristicNotification`; CCCD `ENABLE_NOTIFICATION_VALUE`; `WRITE_TYPE_DEFAULT`; API33+ `writeCharacteristic(wc, command, WRITE_TYPE_DEFAULT)`, `writeDescriptor(descriptor, ENABLE_NOTIFICATION_VALUE)`, API33- `setCharacteristicNotification` + `descriptor.value` + `writeDescriptor`; `BluetoothStatusCodes.SUCCESS`; `@SuppressLint("MissingPermission")`; no `setMtu`, no indicate.
- OpenJBD scan `ScanFilter.setServiceUuid(SERVICE_UUID)`, `SCAN_MODE_LOW_LATENCY`, `setReportDelay(0)`, `SCAN_MS=8000`; original scan `BleScanRuleConfig.setServiceUuids`, `setAutoConnect(false)`, `setScanTimeOut(3000)`, search, QR, MAC, saved devices, battery/screen `0003`; original uses GPS/location and `BLUETOOTH_ADVERTISE`.
- 原版 `onConnectSuccess` → `openNotify`; `sendAppKey`; original `Screen`/`Battery` `isDeviceType`; original `ScreenListActivity3`. OpenJBD `DeviceListActivity.isDisplayDevice` `0003` only labels `display/battery`, no screen page.

## 2. 帧格式

原版 `BMSCommandEntity.calCmdApi` 与 OpenJBD `JbdCommands.writeCommand` 相同：

```text
request:
0xDD | mode(0xA5 read / 0x5A write) | cmd | len | payload | checksum_hi checksum_lo | 0x77

response:
0xDD | cmd | status | len | payload | checksum_hi checksum_lo | 0x77
```

- `mode=READ_MODE=0xA5=165`; `mode=WRITE_MODE=0x5A=90`.
- `CMD_START=0xDD=221`; `CMD_END=0x77=119`; `BASE_BYTE_LEN=7`.
- payload fields big-endian.
- `len = payload.size`; total response length `len + 7`.
- `status=0x00` success; non-zero `JbdParseException`/`readFailed`.
- checksum `((~(cmd + len + sum(payload as unsigned bytes)) + 1) & 0xFFFF`, high byte first.
- request checksum over `cmd + len + payload`, not `0xDD/mode/0x77`.
- response checksum over `status + len + payload`.
- OpenJBD `JbdFrame.parse` 校验 `frame.size>=7`, `0xDD`, `0x77`, `size==len+7`, checksum.
- 原版 `BMSCommandEntity.checkSum`, `checkSum(byte[])`, `getContent`, `getResponseStatus`, `BleCommand.CheckSum`, `getBLECommand`, `getWriteBLECommand`, `readComplete`, `readFailed`.
- 原版还识别 `0xDD`, `0xFF`, `221`, `0xFFAA` BLE-name/password 帧；OpenJBD 不处理 `0xFFAA`.
- `JbdCommands` 是 `object`, `Byte` constants, `@JvmStatic`, checksum `internal`, `JbdFrame.parse @JvmStatic`, `JbdFrameAssembler` `JbdParseException` drop.

## 3. 帧重组差异

### OpenJBD `JbdFrameAssembler`

- `ByteArrayOutputStream buffer`, `append`, `reset`.
- 找 `0xDD`, 丢弃 garbage; `len=data[cursor+3]&0xFF`, `frameLength=len+7`.
- incomplete frame 保留 tail; complete `JbdFrame.parse`; malformed/checksum failure drop and continue; `cursor += frameLength`.
- handles split/coalesced notifications; `JbdFrameAssemblerTest`.
- `JbdFrameAssembler.reset` on connect/disconnect/new gatt.

### 原版

- `BluetoothUtil.readData` `readContent`, `readState`, `READ_STATE_WAIT/READING/END`.
- first `0xDD || 0xFF || 221`, `readState`, `readContent` append; `b=7`, `0xFF→b=5`; `readContent.length==b+len`; `checkSum`; `readComplete`; `readFailed`; `mDataQueue.poll`; `readContent=new byte[0]`.
- `0x03/0x04` `readContent[1]!=cmd -> readFailed`.
- no standalone `JbdFrameAssembler`; `0xFFAA` special cases.
- original `penetrateTimeCount` `CountDownTimer(3000,500)` re-send `mDataQueue.peek()` when `!penetrateData`; `writeDataToDevice` / `writeData`; `penetrateData`.
- `BMSBaseInfoCMDEntity` `formatParams` boolean; `format...`; original error handling `IllegalArgumentException`, `UnsupportedEncodingException`, `try/catch`; no `JbdParseException`.

## 4. 命令集差异

### OpenJBD `JbdCommands` 完整命令面

| 命令 | mode | payload | 用途 | 原版对应 |
|---|---|---|---|---|
| `CMD_BASIC_INFO=0x03` | `0xA5` | empty | `readBasicInfo` | `BMSBaseInfoCMDEntity` `cmd=3`, `rwMode=165` |
| `CMD_CELL_VOLTAGE=0x04` | `0xA5` | empty | `readCellVoltage` | `BMSBatteryVoltageCMDEntity` `cmd=4`, `rwMode=165` |
| `CMD_FACTORY_MODE=0x00` | `0x5A` | `0x56 0x78` | `openFactoryMode` | `BMSFactoryModeCMDEntity` `cmd=0`, `rwMode=90`, `content="56 78"`; `BleCommand.BleOpenfactory` |
| `CMD_CLOSE_FACTORY_MODE=0x01` | `0x5A` | `0x00 0x00` | `closeFactoryMode` | `BMSCloseFactoryModeCMDEntity` `cmd=1`, `rwMode=90`; default `content="00 00"`; `setUnInit`; `setInit` `"28 28"`; `BleCommand.BleClosefactory` `28 28` |
| `CMD_MANUFACTURING_DATE=0x15` | constant only, not sent | n/a | `CMD_MANUFACTURING_DATE=0x15`; date from basic byte 10 | `CommandDefineEntity.ManufactureDate=21`; original `mManufactureDateCMD` `0x15`; `BleCommand.BMSdate` `0xFA` offset 5 |
| `CMD_SERIAL_NUMBER=0x16` | `0xA5` in app | empty | `readCommand(0x16)` | `CommandDefineEntity.SerialNumber=22`; `mSerialNumberCMD`; `BleCommand.Serialnumber`; `BMSBaseInfoCMDEntity.serial` is cell count |
| `CMD_EXTENDED_PARAMS=0xFA` | `0xA5` | `start_hi start_lo len` | `readExtendedParams(start,length)` | `BMSParamsCMDEntity` `cmd=250`, `rwMode=165`, `setParams`, `setParams(...data)`; original reads many `0xFA` offsets |
| `CMD_MANUFACTURER=0xA0` | `0xA5` | empty | GB2312 text | `BMSManufacturerCMDEntity` `cmd=160`, `gb2312`; `CommandDefineEntity.ManufacturerName=160` |
| `CMD_BATTERY_MODEL=0xA1` | `0xA5` | empty | GB2312 text | `CommandDefineEntity.DeviceName=161`; `mDeviceNameCMD`; `BleCommand.Batterymodel`; `v2_Batterymodel`; `BMS...DeviceName`; naming differs |
| `CMD_BARCODE=0xA2` | `0xA5` | empty | GB2312 text | `CommandDefineEntity.BarCode=162`; `mBarCodeCMD`; `BleCommand.BMSBarCode`; `v2_info_barcode` |
| `readCommand(command)` | `0xA5` | null | generic read | `BMSCommandEntity.setReadMode`, `READ_MODE=165` |
| `writeCommand(command,payload)` | `0x5A` | payload | `JbdCommands.writeCommand`; **not exposed to user features** | original `setWriteMode`, `WRITE_MODE=90`, many `BMS*CMDEntity` `rwMode=90`, `BMSBatchExecCMDEntity.setWriteMode`, `BMSParamsCMDEntity.setParams`, `BMSControl...`, `BMSLock...`, `BMSAdjust...`, `BLEName...`, `BMSTransfer...`, `BMSFactory...`, `BMSCloseFactory...`, `BMSCloseSoc...`, `BMSICType...`, `BMSNTC...`, `BMSFunction...`, `BMSBalance...`, `BMSResistance...`, `BMSProtectionStat...`, `BMSReadChargeHistory...`, `BMSSetChargeTime...`, `BMSSwitch...`, `BMSPasswd...`, `BMSClearPasswd...`, `BMSBatchExec...` |

### 原版额外命令（OpenJBD 不提供）

- **参数写入**: `0x5A`, `CommandDefineEntity`, `BMSBatchExecCMDEntity`, `BMSParamsCMDEntity.setParams`, `ParamFormat`, `BMSBatchExecCMDEntity2`, `BMSFunctionCMDEntity`, `BMSNTCCMDEntity`, `BMSBalanceCMDEntity`, `BMSSwitchCMDEntity`, `BMSSetChargeTimeCMDEntity`, `BMSResistanceCMDEntity`, `BMSProtectionStatCMDEntity`, `BMSReadChargeHistoryCMDEntity`, `BMSICTypeCMDEntity`, `BMSLock...`, `BMSAdjust...`, `BMSCloseSoc...`, `BMSPasswd*`, `BMSClearPasswdCMDEntity`, `BLENameCMDEntity`, `BMSTransferCMDEntity`.
- **`BMSControlCMDEntity` `cmd=0x0A`, write `0x5A`**: `resetCapacity={1,0}`, `clearRecord={2,0}`, `reboot={3,0}`, `clearProtection={4,0}`, `gotoSleep={5,0}`, `gotoDeepSleep={6,0}`, `openBalance={7,0}`; `BleCommand.BleAutomaticEqualization`, `BleClearAlarm`, `BleResetCapacity`, `BleChargingon/off`, `BleDischargeon/off`.
- **MOS/充放电**: `BMSLockCMDEntity` `cmd=0xFB`, `setLock`, `setUnlock`, `setLockState`, `lockFlag=2`, `unlockFlag=0`; `BMSLockOldCMDEntity` `cmd=0xE1`; `BleCommand.BleCharging*`, `BleDischarge*`; original `chargeSwithOnOff/outputSwitchOnOff` read + write.
- **校准**: `BMSAdjustCMDEntity`, `CommandDefineEntity.CurrentStaticAdjust=173`, `CurrentChargeAdjust=174`, `CurrentDischargeAdjust=175`, `VoltageAdjust=176`, `TempAdjust=208`, `setTempContent`, `MSG_ADJUST_VOLTAGE*`, `VoltageCalibration`, `ConnectResistance`, `BMSResistanceCMDEntity`, `BMSNTCCMDEntity`.
- **关闭 SOC**: `BMSCloseSocCMDEntity` `cmd=0x14`, `0x5A`, `00 00`.
- **工厂/参数写**: `BMSFactoryModeCMDEntity`, `BMSCloseFactoryModeCMDEntity`, `BMSBatchExecCMDEntity`, `BlueCmdUtils.setProtectParams`, `setCapacityParams`, `changeBatteryMode`, LFP/NMC, `VoltageCap10..100`, `FullChargeVol`, `ChargeEndVol`, `CycleCapacity`, `FCCCapacity`, `PackNum`, `CellNum`, `SenseResistor`, `RTC`, `sleep`, `LED`, `beep`, `FunctionConfig`, `fet_ctrl_time_set`, `led_disp_time_set`, `tempAdjust`, `BMSParamsCMDEntity`, `BMSICTypeCMDEntity`.
- **BLE name/password/appkey**: `BLENameCMDEntity` `CMD_START=255`, `rwMode=170`, `cmd=7`, `0xFFAA`, `checkBleNameSum`; `BluetoothPasswordActivity`, `BMSPasswdPairCMDEntity`, `BMSPasswdChangeCMDEntity`, `BMSClearPasswdCMDEntity`, `BMSLock...`, `BleUtils.sendFirstLevPsw`, `sendSecondLevPsw`, `sendRootPsw`, `sendAppKey`, `cleanAppKey`, `cleanFirstLevPsw`, `restoreSecondPsw`, `returnFactory`, `getRandom`, `cleanPsw`, `SP_KEY_BLE_Auth`, `SP_KEY_BLE_CONTROL_Auth`, `rootPswCheckStatus`, `isHaveAppKey`, `blePswStatus`, `CLEAN_*`.
- **原始透传/云**: `BMSTransferCMDEntity` raw hex; `SOCKET_DATA_TRANSFER`, `postPenetrateBackService`, `mDataQueue`, `pass-through`, `txnNo`, `msgType=121`, `cmd=121`, `BleInfoUpdateHelper`, `NettyClient`.
- **OTA**: `com.telink.ota`, `OtaActivity`, `OtaSetting`, `startOta`, `stopOta`, `setReadInterval`, `BLEName`, `NEW_FIRMWARE_UPDATE`, `MSG_UPGRADE_SWITCH`, `DownloadIntentService`, `FileProvider`, `REQUEST_INSTALL_PACKAGES`.
- **读更多扩展/统计**: `BMSReadChargeHistoryCMDEntity` `cmd=0xAB`, `BMSResistanceCMDEntity` `cmd=0xF6`, `BMSProtectionStatCMDEntity`, `BMSSetChargeTimeCMDEntity`, `BMSSwitchCMDEntity`, `BMSNTCCMDEntity`, `BMSFunctionCMDEntity`, `BMSBalanceCMDEntity`, `BMSICTypeCMDEntity`, `BleCommand` `0xFA` 大量 offset, `CommandDefineEntity`, `ParamFormat`, `BMSParamsCMDEntity.formatProductDate`, `formatString`, `formatHex`.

### `BMSICTypeCMDEntity`

原版 `BMSICTypeCMDEntity` `cmd=0`, read `0xA5`, content `00 00`, `icType`, `BleUtils.icType`, `isOldVersion=icType==0`, `BleUtils.getICType`, `isFirstGetIcType`, `supportVersion`, `softwareVersion`, `mSerial`, `NEW_FIRMWARE`, `showOtaDialog`, `*OldActivity`, `paramProcess`, `displayInit`, `isHaveAppKey`, `BMSLockOld`, `isOldVersion`. **OpenJBD 不读 `icType`, 不分老/新固件。**

## 5. 工厂模式与扩展读取差异

### OpenJBD

- `CMD_FACTORY_MODE=0x00`, `openFactoryMode` `0x5A 0x00 0x02 0x56 0x78`.
- `CMD_CLOSE_FACTORY_MODE=0x01`, `closeFactoryMode` `0x5A 0x01 0x02 0x00 0x00`.
- 首轮 `enqueuePollCycle` `extendedInfoRequested=false`: open factory → `0x16` → `0xA2` → `0xA0` → `0xA1` → `readExtendedParams(117,8)` → `readExtendedParams(170,6)` → `readExtendedParams(176,8)` → close factory. `extendedInfoRequested=true`; new non-reconnect `connect` resets.
- `readExtendedParams(start,length)` `0xA5 0xFA start_hi start_lo len`.
- `EXT_RATINGS_START=117`, len8; `EXT_BMS_ADDRESS_START=170`, len6; `EXT_BMS_MODEL_START=176`, len8.
- `applyExtendedParams` `params.start`, `params.data.size>=8`, `u16(2) ratedDischargeCurrent`, `u16(4) ratedChargeCurrent`, `u16(6) ratedDischargePower`, `withRatings`, `withBmsAddress(hexFromBytes)`, `withBmsModel(textFromBytes)`.
- `JbdDeviceInfo` `serialNumber`, `barcode`, `batteryModel`, `manufacturer`, `bmsModel`, `bmsAddress`, `ratedChargeCurrentA`, `ratedDischargeCurrentA`, `ratedDischargePowerW`; `EMPTY`, `with*`, `copy`, `hasAnyField`.
- **read-only**: `docs` says factory only read extended read-only info; no user-facing parameter modification/calibration/OTA.

### 原版

- `BMSFactoryModeCMDEntity` `0x56 0x78`.
- `BMSCloseFactoryModeCMDEntity` `cmd=1`, default `content="00 00"`, `CONTENT_INIT="28 28"`, `setUnInit` `00 00`, `setInit` `28 28`; `BleCommand.BleClosefactory` `28 28`.
- original `NowFragment.sendFactoryCmd` open factory then read `CellOverVoltage` `cmd='$'`; close default `00 00`.
- original `BluetoothInfoActivity` open factory, `paramProcess`, `getCMDParams`, `getParams2`, `checkProcess`, `closeFactory`, `mManufactureDateCMD`, `BMSParamsCMDEntity(117,4)`, `(170,6)`, `(176,8)`, `closeSoc`, `BMSICType`, `isOldVersion`.
- original `BlueCmdUtils` 参数写完 `setInit()` close factory `28 28`; `BalanceSettings*`, `CapacityVoltmeter*`, `ConnectResistance`, `ElectricSettings*`, `FunctionSetting*`, `InitSettings*`, `ProtectParams*`, `SystemSettings*`, `TemperatureSettings*`, `VoltageCalibration`, `NowFragment`, `BluetoothInfo`.
- original reads many extended `0xFA` constants; OpenJBD reads only `117/170/176`.
- original rated currents/power `Rated Chg Current`, `Rated Dis Current`, `Rated Dis Power`, `ratedChargingCurrent`, `ratedDischargeCurrent`, `ratedDischargePower`, `Chargingvoltage`, `BMS address`, `BMS model`, `BatteryManufacturer`, `BMSModel`, `Serialnumber`, `BMSdate`, `BarCode`, `Batterymodel`, `BMSId`.
- **`CMD_CLOSE_FACTORY_MODE` payload 差异**：OpenJBD `0x00 0x00`; original default `00 00`, original write-after-init `setInit` `28 28`, `BleCommand.BleClosefactory` `28 28`. 

## 6. 基本信息 `0x03` 字段差异

OpenJBD `JbdParser.parseBasicInfo` 要求 `command==0x03`, `status==0`, `payload.size>=23`, big-endian.

| offset | OpenJBD | 原版 `BMSBaseInfoCMDEntity` | 差异 |
|---|---|---|---|
| 0 | `totalVoltage=u16/100f` | `totalVoltage` `/100f` | same |
| 2 | `current=s16/100f`; marker `136→/10f` | `current` `(content[2]<<8)+(content[3]&255)` `/100f`; marker `136→/10f` | OpenJBD 显式 `s16`; 原版 no `s16` mask 修正 current/nominal |
| 4 | `remainingAh=u16/100f`; marker `136→/10f` | `remaindPower` `/100f`; `f<0+655.36`; marker `136→/10f` | OpenJBD `u16`; original `remaindPower` name + `+655.36`; `learnedOrNominalAh` |
| 6 | `nominalAh=u16/100f` | `nominalPower` `/100f`; `f2<0+655.36` | naming + signed handling difference; `nominalAh` vs `nominalPower`; `learnCapacityAh` |
| 8 | `cycleCount=u16` | `cycleTimes` | naming |
| 10 | `productionDate=2000+(v>>9)`, `(v>>5)&0x0F`, `v&0x1F`, `YYYY-M-D` | `formatProductDate`, `BleproductDate`, `productDate`, `mManufactureDateCMD`, `0x15` | same base field; `0x15` not sent in OpenJBD |
| 12 | `balanceState=u16(12)<<16 or u16(14)`; `balanceStates` `[1],[0],[3],[2]` map `0..31` | `balanceState=c12|c13|c14|c15`; `formatBalanceStates` `[1],[0],[3],[2]` | OpenJBD `balanceState` assembled; original `balanceState` OR; per-cell `balanceStates` same |
| 16 | `protectionState=u16`; `protectionStates BooleanArray(13)`; `Ext.kt` | `protectionState[0]=c16`, `protectionState[1]=c17`; `formatProtectionState`; `protectionTypes`; `protectionStateList`; `protectionStateIndex` | OpenJBD all triggered; original `protectionStateIndex` last/first display |
| 18 | `softwareVersion` `X.Y` hex | `formatVersion`, `version`, `versionInt`, `BleUtils.softwareVersion` | same; original `isOldVersion` |
| 19 | `soc=u8` | `RSOC`; `format_value_percent` | naming |
| 20 | `fetState bit0 chargeEnabled bit1 dischargeEnabled` | `formatFetState`, `chargeSwithOnOff`, `outputSwitchOnOff`, `fetState` | naming; original can write |
| 21 | `cellCount=u8` | `serial`; `BleUtils.mSerial`; `NowFragment.serial`; `avgVoltage=totalVoltage/serial` | **original `serial`=cell count**, not BLE serial number |
| 22 | `ntcCount=u8` | `ntcNum` | naming |
| 23+2*ntc | NTC `(u16-2731)/10f` C; `temperaturesC`; `TemperatureGrid` C/F; `temperature_delta`; `MOS probe` | `formatTemp`, `tempList`, `BleCommand.TemperatureConversion`, `SendTemperatureConversion`, `BMSAdjustCMDEntity.setTempContent`, `NowFragment.formatTemp`, `BleChartHelper`, `humiditynum` | OpenJBD `temperaturesC`; original `tempList`; `BleCommand.SendTemperatureConversion(i)=i*10+2731`; `TemperatureConversion(raw)=(raw-2731)/10`; original `txt_humidity` |
| extraStart=23+2*ntc | `hasExtendedInfo`, `extensionMarker`; `param_extension_marker` | `humidity`, `NowFragment.humiditynum`, `txt_humidity`; marker `136` | **`extensionMarker` vs `humidity` naming**; original `humiditynum` not assigned in read output; `extensionMarker==136` scaling in both |
| +1 | `alter`, `hasExtendedInfo`, `param_alter` | `alter` | same |
| +3 | `learnCapacityAh=u16/100`, `hasLearnCapacity=learnCapacityAh>0`, `learnedOrNominalAh`, `param_learn_capacity` | `learnCapacity`, `BleUtils.learnCapacity`, `SetChargingIcon` | naming + `learnedOrNominalAh` |
| +5 | `balanceCurrentA=u16/100`, `hasBalanceCurrent`, `param_balance_current` | `balanceCurrent`, `/100f` | same value; `hasBalanceCurrent` explicit |

### 保护位 13 项

OpenJBD `protectionStates`, `protectionSummary`, `activeProtectionLabels`, `protection_none`, `protection_active`, `metric_protection`, `protection_*`. 原版 `protectionTypes`, `protectionStateList`, `protectionStateIndex`, `NowFragment.setProtectionState`, `cell_over_vol`, `cell_under_vol`, `pack_over_vol`, `pack_under_vol`, `charge_over_temp`, `charge_low_temp`, `output_over_temp`, `output_low_temp`, `charge_over_current`, `outpub_over_current`, `DSG_protection`, `IC_error`, `software_lock_mos`, `txt_protect_state`, `txt_protect_*`, `protection_*`.

1. `Cell over-voltage`
2. `Cell under-voltage`
3. `Pack over-voltage`
4. `Pack under-voltage`
5. `Charge over-temperature`
6. `Charge low-temperature`
7. `Discharge over-temperature`
8. `Discharge low-temperature`
9. `Charge over-current`
10. `Discharge over-current`
11. `Short-circuit protection`
12. `IC error`
13. `Software lock MOS`

## 7. 单体电压 `0x04`

- OpenJBD `parseCellVoltages`: `command==0x04`, `status==0`, `payload.size%2==0`, u16/1000f, `JbdCellVoltages(cells)`, `min`, `max`, `delta`, `average`, empty→0. `OverviewScreen.CellSummary`, `CellVoltage`, `Cell 01`, `min/max/delta/average`, `balancing`, `isHigh/isLow`, `TelemetryProgress`.
- 原版 `BMSBatteryVoltageCMDEntity`: `cmd=4`, `rwMode=165`, `/1000f`, `maxVoltage`, `minVoltage`, `VoltageDataStruct`, `serial`, `voltageLevel`, `isBalance`, `max-min>=0.02` low/high `1/2`, `getVoltageList`, `ArrayIndexOutOfBoundsException→false`, `SingleVoltageAdapter`, `VoltageAdapter`, `VolHigh/VolLow/VolDiff/AveVol`, `GridLayoutManager(3)`, `CircleArcView`. `isBalance` not set in read output.
- original `BleChartHelper` `avgVoltage=totalVoltage/cellCount`, `power=totalVoltage*current`, `ceilingVoltage`, `minimumVoltage`, `voltageSeries`; OpenJBD no history.

## 8. 文本与错误差异

- OpenJBD `GB2312`, `parseText`, `parseSerialNumber` `u16`, `textFromBytes`, `hexFromBytes`, `replace`, `trim`, `JbdParseException`, `PARSE_ERROR`, `JbdFrameAssembler` drop malformed, `JbdParser` nonzero status, `JbdFrame` boundary/checksum.
- 原版 `gb2312`, `UnsupportedEncodingException`, `formatParams=false`, `readFailed`, `readComplete`, `IllegalArgumentException("数据不对,不显示ui")`, `RESPONSE_*`, EventBus, no `JbdParseException`, no `PARSE_ERROR`; `BMSParamsCMDEntity.formatString` uses UTF-8 in one place while others use `gb2312`.
- **原版读到的实现细节**：`BMSBaseInfoCMDEntity` temp offset uses `(i2*2)+22`, likely off-by-one vs `23+2*i`; `nominalPower` `+655.36` if negative; `protectionStateIndex`; `humiditynum`; `CommandRunThread.run` not restored. OpenJBD `23 + i*2`, `s16`, no retry. These are differences, not runtime verification.
