# JBD / 嘉佰达 BLE 协议说明

本文档记录 OpenJBD 在 `ble/` 与 `protocol/` 包中实际实现的 JBD BLE 通信格式、命令集与字段解码规则。

## BLE GATT 服务与特征值

定义于 [BleConstants.kt](../app/src/main/kotlin/com/gytxtx/openjbd/ble/BleConstants.kt)：

| 用途 | UUID | 说明 |
| --- | --- | --- |
| 主服务（Service） | `0000ff00-0000-1000-8000-00805f9b34fb` | 设备扫描 `ScanFilter` 与服务发现目标 |
| 通知特征（Notify） | `0000ff01-0000-1000-8000-00805f9b34fb` | BMS 异步分段推送响应帧 |
| 写入特征（Write） | `0000ff02-0000-1000-8000-00805f9b34fb` | App 下发指令帧（`WRITE_TYPE_DEFAULT`） |
| 客户端特征配置（CCCD） | `00002902-0000-1000-8000-00805f9b34fb` | 写入 `ENABLE_NOTIFICATION_VALUE` 启用通知 |

### 设备类型识别（电池 vs 显示屏）

`DeviceListActivity` 在解析 BLE 广播包（`ScanRecord.bytes`）的十六进制表示时，会查找设备 MAC 地址（正序或字节反序）：若 MAC 紧随的 2 字节（4 个十六进制字符）为 `0003`，则标记为 **显示屏（Display）**，否则标记为 **电池（Battery）**。

## 二进制帧格式

JBD 协议帧采用大端字节序（Big-Endian），请求与响应均为变长二进制帧：

```text
+------+----------+------------+-----+---------+--------------+------+
| 0xDD | Byte 1   | Byte 2     | LEN | PAYLOAD | CHECKSUM (2) | 0x77 |
+------+----------+------------+-----+---------+--------------+------+
  起始   模式/命令   命令/状态    长度   N 字节    2 字节大端     结束
```

- **请求帧（App → BMS，见 `JbdCommands`）**：
  - `Byte 0`：`0xDD`
  - `Byte 1`：操作模式（读操作为 `0xA5`，写操作为 `0x5A`）
  - `Byte 2`：命令字 `CMD`
  - `Byte 3`：负载长度 `LEN`
  - `Byte 4 .. 4+LEN-1`：请求负载 `PAYLOAD`
  - `Checksum`：对 `CMD + LEN + sum(PAYLOAD)` 求按位取反加 1 的 16 位补码：`((~sum) + 1) & 0xFFFF`
  - `End`：`0x77`

- **响应帧（BMS → App，见 `JbdFrame` / `JbdFrameAssembler`）**：
  - `Byte 0`：`0xDD`
  - `Byte 1`：回显命令字 `CMD`
  - `Byte 2`：状态码 `STATUS`（`0x00` 表示成功，非 0 抛出 `JbdParseException`）
  - `Byte 3`：负载长度 `LEN`（整帧总长度为 `LEN + 7`）
  - `Checksum`：对 `STATUS + LEN + sum(PAYLOAD)` 计算相同的 16 位补码校验和
  - `End`：`0x77`

由于 BLE 通知可能拆包或粘包，`JbdFrameAssembler` 会持续缓存接收字节，按 `0xDD` 起始字节与 `LEN + 7` 帧长提取完整帧，遇到损坏或校验失败的数据段则跳过继续同步下一帧。

## 支持的命令与轮询策略

### 命令列表（`JbdCommands`）

| 命令字 | 模式 | 名称 | 用途 |
| --- | --- | --- | --- |
| `0x03` | `0xA5`（读） | `CMD_BASIC_INFO` | 读取总电压、电流、容量、SOC、MOS、温度、均衡与保护状态 |
| `0x04` | `0xA5`（读） | `CMD_CELL_VOLTAGE` | 读取各单体电芯电压 |
| `0x00` | `0x5A`（写） | `CMD_FACTORY_MODE` | 开启扩展读取模式（负载 `0x56 0x78`） |
| `0x01` | `0x5A`（写） | `CMD_CLOSE_FACTORY_MODE` | 关闭扩展读取模式（负载 `0x00 0x00`） |
| `0x15` | `0xA5`（读） | `CMD_MANUFACTURING_DATE` | 生产日期命令常量（当前从 `0x03` 帧内偏移 10 解析） |
| `0x16` | `0xA5`（读） | `CMD_SERIAL_NUMBER` | 读取设备序列号（`u16`） |
| `0xA0` | `0xA5`（读） | `CMD_MANUFACTURER` | 读取制造商（GB2312 文本） |
| `0xA1` | `0xA5`（读） | `CMD_BATTERY_MODEL` | 读取电池型号（GB2312 文本） |
| `0xA2` | `0xA5`（读） | `CMD_BARCODE` | 读取条形码（GB2312 文本） |
| `0xFA` | `0xA5`（读） | `CMD_EXTENDED_PARAMS` | 按偏移与长度读取扩展寄存器块 |

### 扩展参数偏移（`BmsConnectionManager`）

连接就绪后的**首个轮询周期**会包裹在工厂模式开关之间读取以下扩展参数块：

| `start` 偏移 | 请求计数 | 解码字段 |
| --- | --- | --- |
| `117` | `4` | 额定放电电流（`u16(2)`）、额定充电电流（`u16(4)`）、额定放电功率（`u16(6)`） |
| `170` | `6` | BMS 地址（十六进制字符串） |
| `176` | `8` | BMS 型号（GB2312 文本） |

额定参数块的请求计数 `4` 对应四个双字节字段。请求帧为 `DD A5 FA 03 00 75 04 FE 8A 77`，上述解码偏移从响应三字节头后的数据区起算。

> OpenJBD 仅使用工厂模式命令来读取上述只读扩展信息，不提供修改保护阈值、校准参数或开关 MOS 的用户入口。

## 负载字段解析（`JbdParser`）

### 1. 基础信息帧（`0x03` → `JbdBasicInfo`）

负载至少 23 字节，多字节整数均为大端：

| 偏移 | 长度 | 类型 | 换算/含义 |
| --- | --- | --- | --- |
| `0` | 2 | `u16` | 总电压：`value / 100f`（V） |
| `2` | 2 | `s16` | 电流：`value / 100f`（A；若 `extensionMarker == 136` 则为 `value / 10f`） |
| `4` | 2 | `u16` | 剩余容量：`value / 100f`（Ah；若 `extensionMarker == 136` 则为 `value / 10f`） |
| `6` | 2 | `u16` | 标称容量：`value / 100f`（Ah） |
| `8` | 2 | `u16` | 循环次数 |
| `10` | 2 | `u16` | 生产日期：年 `2000 + (v >> 9)`，月 `(v >> 5) & 0x0F`，日 `v & 0x1F` |
| `12` | 4 | bitmask | 均衡状态位掩码（支持最多 32 节，按 `[1], [0], [3], [2]` 字节序映射第 `0..31` 串） |
| `16` | 2 | `u16` | 保护状态位掩码（低位起共 13 项保护标记，见下表） |
| `18` | 1 | `u8` | 软件版本：按十六进制格式化为 `X.Y` |
| `19` | 1 | `u8` | 剩余电量百分比 SOC（0–100） |
| `20` | 1 | `u8` | FET/MOS 状态：bit 0 充电 MOS，bit 1 放电 MOS |
| `21` | 1 | `u8` | 电芯串数 `cellCount` |
| `22` | 1 | `u8` | NTC 温度探头数量 `ntcCount` |
| `23` | `2 * ntcCount` | `u16[]` | 各路温度（0.1 K 偏移）：`(raw - 2731) / 10f`（℃） |
| `23 + 2 * ntcCount` | 可选扩展区 | — | 依次包含 `extensionMarker`（1B）、`alter`（2B）、`learnCapacityAh`（2B, `/100f`）、`balanceCurrentA`（2B, `/100f`） |

#### 保护状态位定义（`protectionState` bits 0–12）

| Bit | 保护项 |
| --- | --- |
| `0` | 单体过压 |
| `1` | 单体欠压 |
| `2` | 总压过压 |
| `3` | 总压欠压 |
| `4` | 充电高温 |
| `5` | 充电低温 |
| `6` | 放电高温 |
| `7` | 放电低温 |
| `8` | 充电过流 |
| `9` | 放电过流 |
| `10` | 短路保护 |
| `11` | IC 错误 |
| `12` | 软件锁 MOS |

### 2. 单体电压帧（`0x04` → `JbdCellVoltages`）

- 负载长度为 `2 * N` 字节，每 2 字节为一个大端 `u16` 毫伏值：`u16 / 1000f`（V）。
- `JbdCellVoltages` 在构造时自动计算 `min`、`max`、`delta`（`max - min`）和 `average`。

### 3. 文本编码

条形码、制造商、电池型号及扩展参数中的文本字段使用 **GB2312** 字符集解码并裁剪首尾空白。
