# 嘉佰达小象电动协议核验

OpenJBD 与小象电动 Android `3.2.052` 的标准 BLE 只读链路一致，包括 GATT 通道、JBD 帧、`0x03` 基本信息和 `0x04` 单体电压。实机抓包确认，OpenJBD 首轮轮询和官方设备信息页的 `0xFA (117, 4)` 请求及响应逐字节一致，额定放电电流、充电电流和放电功率的解析值也一致。[项目协议差异](02-protocol-differences.md) · [项目待确认事项](07-notable-differences-and-open-questions.md)

## 核验对象

- **小象电动 Android APK**。`aapt2` 验证包名 `com.jiabaida.little_elephant`、`versionName=3.2.052`、`versionCode=150`。APK SHA-256 为 `440f7df43bfac684f3e49ffff326892667ce33f83d38cb458d879168fa963631`。`apksigner` 验证 APK v2 签名通过，签名证书 SHA-256 为 `49f75b65abd2a01b4510747a9c9ab9462f2db4abdbc3cb5393e1f134278c9f9d`。Google Play 条目用于确认应用身份，以下行为证据取自本地 APK 对应的 JADX 输出。原版 `CommandRunThread.run()` 未完整反编译，精确重试和发送时序仍待实测。[小象电动 Google Play 条目](https://play.google.com/store/apps/details?id=com.jiabaida.little_elephant)
- **嘉佰达《软件版通用协议 V4》**。第 1–4 页给出基础帧、`0x03`、`0x04` 和 `0x05`，第 6 页列出 BLE 服务和特征值 UUID。工厂模式和 `0xFA` 扩展参数采用上面的 APK 实现作为对照。[嘉佰达下载页](https://jiabaida-bms.com/pages/download-files) · [通用协议 V4 PDF](https://cdn.shopifycdn.net/s/files/1/0606/5199/5298/files/JDB_RS485-RS232-UART-Bluetooth-Communication_Protocol.pdf?v=1682577935)

## 一致的链路和字段

| 核验项 | 结论与代码依据 |
| --- | --- |
| BLE GATT | 原版 `BluetoothUtil` 和 OpenJBD 均使用 `FF00` 服务、`FF01` 通知、`FF02` 写入。原版使用 FastBle，`BleConnector.setCharacteristicNotification()` 与 OpenJBD 均通过 `2902` 写入 `ENABLE_NOTIFICATION_VALUE`。 [BleConstants.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/ble/BleConstants.kt) · [BmsConnectionManager.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/BmsConnectionManager.kt) |
| 帧与校验和 | 原版 `BMSCommandEntity.calCmdApi()` 和 `checkSum()` 与 OpenJBD 使用 `DD` 起始、`77` 结束、`A5` 读、`5A` 写。请求按 `CMD + LEN + PAYLOAD` 求 16 位补码，响应按 `STATUS + LEN + PAYLOAD` 求 16 位补码，高字节先传。 [JbdCommands.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/protocol/JbdCommands.kt) · [JbdFrame.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/protocol/JbdFrame.kt) |
| `0x03`、`0x04` | 标准字段的布局、常规电流的有符号换算、单体电压毫伏换算、逐串均衡位和 13 个保护位一致。原版 `BMSBaseInfoCMDEntity.formatParams()` 中 `(i * 2) + 22` 是基准，实际读 `+1` 和 `+2`，因此首路温度位于偏移 `23` 和 `24`，两边均按 `(raw - 2731) / 10` 换算。旧对比文档据基准值推断的 NTC 偏移差异已经排除。 [JbdParser.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/protocol/JbdParser.kt) |
| 工厂模式命令 | 两边均以 `5A 00` 携带 `56 78` 进入，以 `5A 01` 携带 `00 00` 完成只读流程。原版 `BMSCloseFactoryModeCMDEntity.setInit()` 的 `28 28` 用于另一条写参数流程，见 `BlueCmdUtils`。 [JbdCommands.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/protocol/JbdCommands.kt) |
| `0xFA` 额定参数 | 原版 `BluetoothInfoActivity.getCMDParams()` 调用 `BMSParamsCMDEntity(117, 4)`，OpenJBD 首轮轮询也按 `(117, 4)` 入队，帧为 `DD A5 FA 03 00 75 04 FE 8A 77`。请求计数 `4` 对应四个双字节字段，两边都从数据区读取后三个字段。 [BmsConnectionManager.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/BmsConnectionManager.kt) |
| `0x16`、`0xA0`–`0xA2` | 原版 `BluetoothInfoActivity.getParams2()` 以无负载读请求获取序列号、制造商、电池型号、条码。`ParamFormat.TwoByte2Int` 的负数加 `65536` 与 `u16` 等价，`Byte2Sting` 与 OpenJBD 均用 GB2312。OpenJBD 会把内嵌 NUL 换成空格。原版把 `0xA1` 的 `DeviceName` 显示在电池型号栏。 [JbdParser.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/protocol/JbdParser.kt) |

## 确认的差异

| 核验项 | 原版 `3.2.052` | OpenJBD 及影响 |
| --- | --- | --- |
| `0xFA` 地址与型号 | 请求 `(170, 6)` 和 `(176, 8)`。地址取三字节头后全部数据，型号取头后的 16 字节，以 GB2312 解析。 | 两个请求参数一致，解析器保留三字节头后的全部数据，型号以 GB2312 解码剩余字节。对于正常 16 字节型号块，两边取值范围一致。 [JbdParser.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/protocol/JbdParser.kt) · [BmsConnectionManager.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/BmsConnectionManager.kt) |
| `0x03` 扩展倍率 | `BMSBaseInfoCMDEntity.formatParams()` 遇到标记 `136` 时，电流和剩余容量重算为原值除以 `10`。剩余容量在该分支沿用有符号高字节。 | 电流重算等价，剩余容量使用 `u16`。带标记且容量原始值大于等于 `0x8000` 时有数值差异，例如 `0x8000` 为 `3276.8 Ah` 与原版的 `-3276.8 Ah`。实际固件取值范围待确认。 [JbdParser.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/protocol/JbdParser.kt) |
| 读取时机和命令范围 | `BluetoothInfoActivity` 进入设备信息页后读扩展信息，旧固件跳过三个 `0xFA` 块，打开工厂模式成功回调会触发 `getParams2()`，其中包含 `0x15` 生产日期。`BleUtils.getICType()` 还有 `A5 00` 携带 `00 00` 的固件分支探测。 | 首轮常规轮询后排入扩展读取，无 `icType` 分支，生产日期取自 `0x03`，不单发 `0x15`。原版还支持参数修改、校准、鉴权和 `0xFFAA` 等额外流程。 [BmsConnectionManager.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/BmsConnectionManager.kt) · [协议差异](02-protocol-differences.md) |

OpenJBD 的三个 `0xFA` 请求使用同一响应命令字。`handleIncoming()` 以命令字推进当前请求，`applyExtendedParams()` 按响应偏移保存数据。如果上一请求超时后收到迟到的有效 `0xFA` 响应，当前请求也可能被提前完成。首轮扩展读取已经整体入队，工厂模式开启应答的非零状态也会继续推进队列。这两项是静态代码可见的失败场景。[BmsConnectionManager.kt](../../app/src/main/kotlin/com/gytxtx/openjbd/BmsConnectionManager.kt)

## 验证结果

- `JbdFrameTest` 验证 `(117, 4)` 的编码。`BmsConnectionManagerTest` 验证实际轮询入队路径产生的完整额定参数请求帧。[组包测试](../../app/src/test/kotlin/com/gytxtx/openjbd/protocol/JbdFrameTest.kt) · [轮询回归测试](../../app/src/test/kotlin/com/gytxtx/openjbd/BmsConnectionManagerTest.kt)
- 用编译后的 OpenJBD 协议实现核验 V4 第 2–3 页完整样帧。`0x03` 请求得到 `DD A5 03 00 FF FD 77`，分片响应重组后得到 `58.88 V`、`72%` SOC、`15` 串和 `20.3 / 21.5 °C` 两路温度。`0x04` 请求得到 `DD A5 04 00 FF FC 77`，响应解析出 `15` 串，电压范围 `3.895–3.942 V`。[通用协议 V4 PDF](https://cdn.shopifycdn.net/s/files/1/0606/5199/5298/files/JDB_RS485-RS232-UART-Bluetooth-Communication_Protocol.pdf?v=1682577935)

## 实机 BLE 抓包

2026-12-06 22:15–22:16（日本时间），在同一台 Android 手机上先后用当前 OpenJBD Debug 构建和小象电动 `3.2.052` 连接同一 BLE 地址。OpenJBD 在首轮轮询发出请求，小象电动在打开「参数 → 基本信息」后发出请求。两次 HCI 记录中的 GATT 写入和通知分别重组出以下 JBD 帧，两边的校验和均通过。[Android HCI 日志说明](https://source.android.com/docs/core/connect/bluetooth/verifying_debugging)

| 方向 | 两个应用捕获到的完整帧 |
| --- | --- |
| 请求 | `DD A5 FA 03 00 75 04 FE 8A 77` |
| 响应 | `DD FA 00 0B 00 75 04 02 CA 00 3C 00 3C 07 5F FD D2 77` |

响应状态为 `0x00`。响应负载长度 `0x0B` 包含三字节头 `00 75 04` 和八字节数据 `02 CA 00 3C 00 3C 07 5F`。将捕获帧回放给 OpenJBD 的 `JbdFrame.parse`、`JbdParser.parseExtendedParams` 和 `BmsConnectionManager.applyExtendedParams`，并按官方 APK 的 `BluetoothInfoActivity` 回调复算。两边均跳过数据区首个双字节字段，对后三个值按大端无符号整数直接读取。[OpenJBD 解码实现](../../app/src/main/kotlin/com/gytxtx/openjbd/BmsConnectionManager.kt)

| 字段 | 数据区偏移 | 原始值 | 两边解析结果 |
| --- | --- | --- | --- |
| 额定放电电流 | `2` | `00 3C` | `60 A` |
| 额定充电电流 | `4` | `00 3C` | `60 A` |
| 额定放电功率 | `6` | `07 5F` | `1887 W` |
