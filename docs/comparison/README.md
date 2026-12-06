# OpenJBD 与原版 JBD/小象 App 差异对比

本文档集对比原版反编译源码与现有 `OpenJBD` 项目，只整理**差异**，不记录本机路径、账号、环境、硬件、模型或其它机器信息。

## 术语

- **原版**：`com.jiabaida.little_elephant`，应用名 `XiaoXiangElectric`，从反编译源码静态阅读得到的 Android App。原版不是完整源码；部分方法体未反编译，未运行验证。
- **OpenJBD**：`com.gytxtx.openjbd`，应用名 `OpenJBD MVP`，单模块 Android 项目，Kotlin + Jetpack Compose + Hilt。
- **只读**：OpenJBD 不发送用户级写命令；只读取 BMS 数据。工厂模式 `0x00/0x01` 仅用于读取扩展只读信息。

## 文档索引

| 文档 | 内容 |
|---|---|
| [01-architecture-differences.md](01-architecture-differences.md) | 技术栈、DI、状态管理、线程模型、持久化、网络、测试 |
| [02-protocol-differences.md](02-protocol-differences.md) | BLE GATT、帧格式、checksum、命令集、工厂模式、字段解析、协议差异 |
| [03-behavior-differences.md](03-behavior-differences.md) | 连接流程、命令队列、轮询、工厂扩展读取、自动重连、错误处理 |
| [04-ui-differences.md](04-ui-differences.md) | UI 框架、Tabs、实时页、参数页、设置页、设备列表、全屏仪表盘、历史/控制/云功能差异 |
| [05-feature-differences.md](05-feature-differences.md) | 功能矩阵：原版完整管理/配置/云/OTA vs OpenJBD 只读本地监视 |
| [06-settings-permissions-differences.md](06-settings-permissions-differences.md) | 设置键、本地化、主题、权限、Manifest、打包差异 |
| [07-notable-differences-and-open-questions.md](07-notable-differences-and-open-questions.md) | 需要确认的协议/实现差异、原版特殊点、潜在缺口 |
| [08-protocol-verification.md](08-protocol-verification.md) | 小象电动 Android 3.2.052 的协议复核、厂家样帧和验证范围 |

## 总体结论

1. **基础监控协议一致**。两边采用 BLE `FF00/FF01/FF02`、`CCCD 0x2902`、`0xDD/0x77` 帧和相同的 `0x03/0x04` 基础读取。`0xFA` 额定参数请求已对齐，扩展信息的读取时机和部分字段处理仍有差异。[协议复核](08-protocol-verification.md)
2. **能力收缩**：OpenJBD 不发送 `0x5A` 用户级写命令，不做参数修改、校准、OTA、BLE 密码、原始透传；原版具备完整读写 BMS。
3. **无云无账号**：OpenJBD 无 `INTERNET`, 无登录/云/Umeng/网络框架；原版 `cloud.jiabaida.com`, `Netty`, `Retrofit/OkHttp`, 登录、绑定、云权限、历史同步。
4. **UI 完全不同**：原版 AppCompat + XML + `ViewPager` 五 Tab + 大量配置/控制页面；OpenJBD Compose Material 3 三 Tab + 全屏仪表盘，不展示全部原版页面。
5. **状态更严谨**：OpenJBD `@Singleton BmsRepository`, immutable `BmsUiState`, 18 `ConnectionState`, main-looper 串行更新, `JbdFrameAssembler`, `PARSE_ERROR`, `WAITING_RECONNECT`, 2200ms timeout; 原版 `BluetoothUtil` + EventBus + `readContent/readState` + `responseTimeout=2000` + retry=3。
