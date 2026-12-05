# OpenJBD 架构文档

本文档描述 OpenJBD 当前的客户端架构、状态流、BLE 通信调度以及 Jetpack Compose Material 3 界面组织方式。

## 技术栈概览

- **语言**：100% Kotlin（JVM 17，Kotlin 2.3.21）
- **构建系统**：Gradle 9.1.0（Kotlin DSL + `gradle/libs.versions.toml`）与 AGP 9.0.1
- **SDK 目标**：`minSdk 23`、`compileSdk 36`、`targetSdk 36`
- **依赖注入**：Hilt 2.60.1（KSP 编译期处理）
- **界面框架**：Jetpack Compose（Compose BOM 2026.06.00）Material 3 + Navigation Compose 2.9.8
- **状态管理**：`StateFlow<BmsUiState>` + `collectAsStateWithLifecycle()`
- **测试**：JUnit 4、`kotlinx-coroutines-test`、`compose-ui-test-junit4`

## 分层与包结构

```text
com.gytxtx.openjbd
├── OpenJbdApplication.kt          Hilt Application 入口
├── ble/
│   └── BleConstants.kt            JBD GATT Service / Characteristic / CCCD UUID 常量
├── data/
│   └── BmsRepository.kt           全局单例状态仓库、BmsUiState 与 ConnectionState
├── protocol/
│   ├── JbdCommands.kt             指令帧构造与校验和计算
│   ├── JbdFrame.kt                帧边界、长度与校验和校验
│   ├── JbdFrameAssembler.kt       BLE 分片通知流的粘包/拆包重组器
│   ├── JbdParser.kt               基础信息、单体电压与扩展参数解析
│   ├── JbdBasicInfo.kt            实时基础数据不可变快照
│   ├── JbdCellVoltages.kt         单体电压及最值/压差/均值汇总
│   ├── JbdDeviceInfo.kt           厂商与设备扩展信息不可变快照
│   └── JbdParseException.kt       协议解析异常
├── BmsConnectionManager.kt        BLE GATT 生命周期、命令队列、轮询与自动重连
├── AppSettings.kt                 SharedPreferences 配置读写、旧值迁移与本地化上下文
├── MainActivity.kt / MainScreen.kt
├── OverviewScreen.kt
├── ParametersScreen.kt
├── SettingsScreen.kt
├── DeviceListActivity.kt / DeviceListScreen.kt
├── DashboardActivity.kt / DashboardScreen.kt
├── AboutActivity.kt / AboutScreen.kt
├── LicensesActivity.kt / LicensesScreen.kt
├── OpenJbdTheme.kt                Material 3 主题、排版、圆角与动效规格
├── ComposePageContent.kt          共享页面排版组件、卡片与徽章原语
├── SystemBars.kt                  Dashboard 全屏沉浸式系统栏控制
└── Ext.kt                         均衡/保护文本格式化等扩展函数
```

## 状态管理与线程模型

OpenJBD 采用单一可信状态源替代传统的每个页面 ViewModel：

1. **`BmsRepository`**（`@Singleton`）持有 `MutableStateFlow<BmsUiState>` 并对外暴露只读 `StateFlow<BmsUiState>`。
2. **`BmsConnectionManager`**（`@Singleton`）是唯一的状态写入方（通过 `repository.update(...)`）。
3. **主线程串行化**：`connectGatt` 未传 `Handler`，GATT 回调运行在 Binder 线程。`BmsConnectionManager.updateState` 会检查当前是否在主线程 Looper；若不在主线程则 `handler.post` 到主线程执行 read-modify-write，避免并发写入导致旧快照覆盖新状态。
4. **不可变快照与强制重发**：`BmsUiState` 及领域模型均为不可变对象，每次状态变更通过 `with*` 方法生成新实例。由于 `StateFlow` 会过滤相等值，每次 `with*` 都会更新 `updatedAtMillis`，确保切换语言等场景调用 `refreshLocalizedStatus()` 时 UI 仍能收到更新。
5. **界面订阅**：`MainScreen` 和 `DashboardScreen` 通过 `collectAsStateWithLifecycle()` 收集 `uiState`，在生命周期低于 `STARTED` 时自动停止收集。

## BLE 连接与轮询生命周期

### 连接状态机

`ConnectionState` 枚举定义了 18 种连接与错误状态：

- 正常推进：`DISCONNECTED` → `CONNECTING` → `DISCOVERING_SERVICES` → `ENABLING_NOTIFICATIONS` → `READY` → `READING`
- 自动重连：`WAITING_RECONNECT`
- 异常与前置失败：`BLUETOOTH_UNAVAILABLE`、`BLUETOOTH_OFF`、`PERMISSION_REQUIRED`、`INVALID_DEVICE`、`CONNECTION_FAILED`、`SERVICE_DISCOVERY_FAILED`、`SERVICE_NOT_FOUND`、`CHARACTERISTICS_NOT_FOUND`、`NOTIFICATIONS_FAILED`、`ERROR`、`PARSE_ERROR`

### 命令队列与轮询调度

1. 启用 `NOTIFY_UUID` 的 CCCD 描述符成功后，延迟 `500 ms` 触发首轮轮询。
2. 所有读写命令通过单条顺序队列 `ArrayDeque<CommandRequest>` 发送，由 `writeInFlight` 标记和 `2200 ms` 单命令超时定时器协调，保证同一时刻只有一条命令在途。
3. **首个轮询周期**除了基础信息（`0x03`）和单体电压（`0x04`）外，还会一次性进入工厂模式并读取设备序列号、条码、制造商、电池型号及扩展参数（额定功率/电流、BMS 地址、BMS 型号），最后退出工厂模式；后续轮询周期仅周期性读取 `0x03` 与 `0x04`。
4. 轮询间隔由用户在设置中选择（`1s`、`2s`、`5s`、`10s`，默认 `2s`），并在整轮队列排空后按间隔调度下一轮。

### 自动连接与指数退避重连

- **启动自动连接**。开启「自动连接与重连」后，`MainActivity` 启动时会尝试连接上次使用的设备。切换主题或语言时，已有连接、连接尝试和等待重连状态会跨重建保留。
- **断线自动重连**：当连接意外断开或连接失败且自动连接已开启并存在有效设备地址时，调度 `WAITING_RECONNECT`。重连延迟从 `5 s` 起按尝试次数线性递增（`5s * attempts`），上限为 `30 s`。
- **手动停止**：用户点击断开连接或取消重连会设置 `intentionalDisconnect = true` 并清空待执行的重连任务。

## Jetpack Compose Material 3 界面结构

所有页面均采用 Jetpack Compose 与 Material 3：

- **自适应导航（`MainScreen`）**：
  - 常规屏幕使用底部 `NavigationBar`；当可用宽度 `>= 600dp` 且高度 `>= 280dp` 时切换为左侧 `NavigationRail`。
  - 三个主标签（总览 `overview`、参数 `parameters`、设置 `settings`）由 `NavHost` 管理，切换时使用 `saveState` / `restoreState` 与 `popUpTo(..., inclusive = true)`，既保留各页滚动位置，又保证按系统返回键直接退出主界面。
- **平板与宽屏分栏（`ComposePageContent`）**：
  - 断点集中在 `pageMeasure(width)`（页面有效限宽 `720dp` / `900dp` / `1180dp`，永不超过可用宽度）、`contentColumns(width)`（`< 840dp` 单列、`840–1180dp` 两列、`>= 1180dp` 三列）与 `sideRailUsable(width)`（`>= 1000dp` 才使用侧栏锚点）。三者都以 `BoxWithConstraints` 的实际布局宽度为依据，不读 `LocalConfiguration`，因此 `ForcedSize` 测试与真机行为一致；只有没有自身约束的页面（设备列表）使用 `viewportPageWidth()`。
  - `distributeSections(...)` 把内容区块均衡切成连续区段，`ResponsivePanels(...)` 在单列时纵向堆叠、多列时以 `Row + weight(1f)` 并排等宽面板。面板内部不使用 `height(IntrinsicSize.Min)`：`BoxWithConstraints`、`FlowRow` 等 `SubcomposeLayout` 不支持固有尺寸测量，一旦作为固有测量的子节点会直接抛异常。
- **总览页（`OverviewScreen`）**：
  - 顶部集中展示连接状态、保护触发原因、电量、充放电状态、总电压、电流和功率。保护原因较多时，「查看全部」滚动至同页的 BMS 状态区。
  - 首次读取时显示占位。解析异常时标注保留的最近读数，断线重连时显示倒计时与取消入口。
  - 下方展示 MOS 开关、均衡和保护明细、容量与时间估算、电池组信息、温度，以及单体电压统计和逐节列表或网格。
  - 平板宽度下内容按「行优先」网格排布：`packRows(sections, columns)` 把区块每 `columns` 个打包成一行，每行是一个懒加载列表项（因此列内仍可滚动定位），整宽区块（单体电压）单独成行并在行内按 `240dp`/`150dp` 与字体缩放自动流成 2–6 列；「查看全部」保护时滚动到包含 BMS 状态卡的那一行。
- **参数页（`ParametersScreen`）**：
  - 连接期间先显示已知设备身份和连接状态。基础信息到达后显示 26 项只读参数，并提供连接、电池信息、容量、电气参数和状态保护的跳转入口。
  - 缺值的扩展字段显示「暂未读取」，保留的读数在解析异常时有明确标注。长值可换行，自定义 `Saver` 跨配置变更保留滚动偏移。
  - 视口宽度 `>= 1000dp` 时，跳转入口变成左侧固定的锚点列表（`ParameterRail`），右列独立滚动并保留 `parameters_list` 标签与滚动偏移恢复逻辑。
- **设置页（`SettingsScreen`）**：
  - 「监控」组提供单体电压布局和温度单位的分段按钮，以及刷新间隔选项。「连接」组提供自动连接与重连开关。「外观与语言」组提供主题和语言选项，下方是独立的「关于」入口。
  - 修改刷新间隔时即时更新读取调度，未连接时设置的值也会应用到下一次连接。
  - 平板宽度下四个设置组按 `ResponsivePanels` 分为 2–3 列，整页仍由一个可滚动容器承载，滚动位置在标签切换与配置变更后保持不变。
- **设备列表页（`DeviceListActivity` + `DeviceListScreen`）**：
  - 使用 `ScanFilter` 过滤 JBD Service UUID，单次扫描窗口为 8 秒。结果按 BLE 地址去重，可在扫描中点选，结束后可用顶部按钮或下拉刷新。
  - 根据广播包内 MAC 地址后紧邻的 `0003` 区分显示屏和电池。电池组在前，组内按发现顺序排列，每行显示完整地址和信号强度，上次选择的设备带有标记。
  - 针对蓝牙关闭、Android 6–11 定位关闭、权限被拒绝（重新授权或跳转应用设置）提供内联恢复按钮。
- **横屏仪表盘（`DashboardActivity` + `DashboardScreen`）**：
  - 固定横屏、`FLAG_KEEP_SCREEN_ON`、隐藏系统栏的深色高对比度大字显示模式，使用 `TextAutoSize.StepBased` 自适应缩放 SOC、电压、电流、功率读数。
- **关于与许可证（`AboutActivity` / `LicensesActivity`）**：
  - 展示应用版本、GitHub 仓库链接，以及读取 `res/raw/license_mit.txt` 与 `res/raw/license_apache_20.txt` 的依赖许可证全文弹窗。

## 主题、本地化与配置存储

- **主题与对比度**：`OpenJbdTheme` 从 `values/colors.xml` 与 `values-night/colors.xml` 映射 Material 3 色彩角色，`DashboardTheme` 使用高对比度遥测配色；单元测试 `Material3ResourceTest` 校验明暗主题文本与表面对比度（WCAG 4.5:1 / 3.0:1）。
- **本地化**：支持英文（默认）和简体中文（`values-zh-rCN`），通过 `locales_config.xml` 支持 Android 13+ 系统级每应用语言设置；所有 Activity 均重写 `attachBaseContext` 应用 `AppSettings.preferredContext(newBase)`。
- **持久化**：`AppSettings` 使用私有 `SharedPreferences`（`openjbd_settings`）存储偏好，并对旧版本以字符串保存的 `refresh_interval_ms`、`auto_connect` 和 `auto` 值自动迁移。
