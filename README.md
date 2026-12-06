# OpenJBD

[English](README.en.md) | 简体中文

OpenJBD 是一个面向**嘉佰达（JBD / Jiabaida / 小象电动）** BMS 的本地 Android BLE 监控应用。项目定位非常明确：打开应用、连接电池、快速查看关键状态——不要求账号、不接入云端、不上传数据，也不暴露高风险的参数修改入口。

<p>
  <img src="docs/screenshots/overview-zh-cn.png" width="240" alt="已连接 BMS 的总览，显示剩余电量、电压、电流、功率和保护状态">
  <img src="docs/screenshots/cell-voltages-zh-cn.png" width="240" alt="单体电压网格，显示各节电芯电压以及最低、最高、压差和平均电压">
</p>

## 设计取舍

原版“小象电动”客户端功能全面，但同时也包含了账号体系、云端接口、设备绑定、扫码、固件 OTA 与大量参数校准/修改界面。OpenJBD 选择了一条更轻量的路线：

| 维度 | OpenJBD | 原版小象 / 嘉佰达 App |
| --- | --- | --- |
| 产品定位 | 轻量本地 BLE 状态查看工具 | 完整厂商配置与维护工具 |
| 账号与云端 | 无账号、无网络接口、不上传数据 | 包含登录注册、云端权限与设备绑定 |
| 网络权限 | 不声明 `INTERNET` 权限 | 需要网络与相关后台权限 |
| 参数写入与 OTA | 不提供用户可操作的阈值修改、校准与 OTA | 包含保护参数、均衡、校准与固件升级 |
| 界面设计 | 100% Jetpack Compose Material 3 | 传统多页面维护流程 |
| 适用场景 | 日常电池状态监控与车载/平板仪表盘 | 设备调试、售后维护与参数配置 |

> [!NOTE]
> 为读取序列号、制造商、电池型号等只读扩展信息，OpenJBD 会在连接后的首个轮询周期发送进入/退出扩展读取模式所需的协议命令；但应用不提供任何修改保护阈值、校准参数或开关 MOS 的用户入口。

## 核心功能

### 设备扫描与连接

- 基于 JBD BLE Service UUID 过滤附近设备，单次扫描窗口为 8 秒。扫描中可点选已发现的设备，扫描结束后可下拉或点顶部刷新。
- 电池与显示屏分组展示，组内按发现顺序排列。每项显示完整 BLE 地址和信号强度，上次选择的设备带有标记。
- 针对权限拒绝、蓝牙关闭及 Android 6–11 定位服务关闭提供内联恢复按钮（重新请求权限或直达对应系统设置）。
- 支持**启动时自动连接**上一次手动选择的设备；意外断线后按 5 秒起步、最高 30 秒的间隔自动重连，手动断开或点击取消重连会立即终止本轮重连。

### 实时总览（Overview）

- **首屏读数**包括电量百分比（SOC）、充放电状态、总电压、电流和实时功率。保护触发时，电量上方显示具体原因。
- **BMS 状态**展示充电和放电 MOS、单体均衡摘要及全部保护明细。首屏的「查看全部」可跳到这里。
- **容量**展示剩余容量、学习或标称容量、循环次数和充满或放空时间估算。
- **电池组与温度**：电芯串数、NTC 数量、固件版本、MOS 与各路温度探头网格、温差计算，支持摄氏度（℃）与华氏度（℉）实时切换。
- **单体电压**：最低/最高/压差/平均电压汇总，以及逐节电芯电压与进度条（标出最高、最低与均衡状态）；单体显示方式可在设置中选择列表或网格。

### 只读参数（Parameters）

按 **连接、电池信息、容量、电气参数、状态保护** 5 个分组展示 30 项只读参数，涵盖蓝牙名称、BLE 地址、BMS 版本、生产日期、BMS/电池型号、BMS 地址、额定充放电电流和额定放电功率、制造商、序列号、条形码、各类容量、充放电 MOS 状态、扩展标记、Alter 值、均衡电流及完整均衡/保护状态文本。

开始连接时即可核对已知的蓝牙名称和 BLE 地址。基础信息到达后，可用分组快捷入口直达明细。电池型号和序列号排在电池信息组前面，长值可换行查看。

### 横屏仪表盘（Dashboard）

连接设备后可通过顶部栏进入全屏沉浸式横屏仪表盘：保持屏幕常亮、采用高对比度深色遥测配色与自适应大字号显示 SOC、总电压、电流与功率，适合车载屏、平板或远距离监视。

![深色横屏仪表盘，显示剩余电量、总电压、电流、功率、单体电压和温度](docs/screenshots/dashboard-zh-cn.png)

### 个性化与本地化

- **主题**支持跟随系统、浅色和深色。
- **语言**：跟随系统 / 简体中文 / English，并配置 `locales_config.xml` 支持 Android 13+ 系统级每应用语言设置。
- **刷新间隔**可设为 1 秒、2 秒、5 秒或 10 秒，默认 2 秒。
- **关于与许可证**：展示版本号、仓库链接以及所有运行时依赖的完整开源许可证原文。

## 权限与隐私

OpenJBD 在 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 中仅声明了 BLE 扫描与连接所必需的最小权限集合，并显式禁用了系统备份（`allowBackup="false"`）且**不声明 `INTERNET` 权限**：

- **Android 12+（API 31 及以上）**：
  - `BLUETOOTH_SCAN`（声明 `usesPermissionFlags="neverForLocation"`）
  - `BLUETOOTH_CONNECT`
- **Android 6–11（API 23–30，已设置 `maxSdkVersion="30"`）**：
  - `BLUETOOTH`、`BLUETOOTH_ADMIN`
  - `ACCESS_COARSE_LOCATION`、`ACCESS_FINE_LOCATION`（仅用于满足旧版 Android 系统 BLE 扫描要求，应用不读取、保存或上传位置信息）

## 使用指南

1. 打开 OpenJBD，在“总览”页点击**选择设备**（或顶部栏蓝牙图标）。
2. 在设备列表中选择目标 BMS，等待建立连接与服务发现。
3. 在**总览**页查看实时电量、电气参数、温度与逐节单体电压；切换到**参数**页查看只读扩展参数。
4. 已连接状态下，可在总览页顶部栏点击全屏图标进入**横屏仪表盘**，或点击断开图标主动断开连接。
5. 如需在启动时连接上次使用的电池，并在意外断开后恢复连接，可在**设置**页开启「自动连接与重连」。

## 架构与文档

- **开发语言与工具链**：100% Kotlin（`2.3.21`）、AGP `9.0.1`、Gradle `9.1.0`（Kotlin DSL + Version Catalog）、JDK `17`。
- **界面与导航**：Jetpack Compose Material 3（Compose BOM `2026.06.00`）+ Navigation Compose `2.9.8`，宽屏设备（宽度 `>= 600dp` 且高度 `>= 280dp`）自动切换为侧边 `NavigationRail`；平板宽度（`>= 840dp`，`>= 1180dp` 更多列）将总览、参数、设置页重排为多栏信息面板，页面限宽随视口放宽至 `900dp` / `1180dp`。
- **图标资源**：使用本地 [Material Symbols Rounded](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/symbols/web) 矢量图标（24 dp 基准，主导航选中态实心、未选中态线框）。
- **依赖注入与状态流**：Hilt `2.60.1`（KSP）管理单例依赖；`BmsConnectionManager` 负责 BLE GATT 队列调度并将状态写入 `BmsRepository` 的 `StateFlow<BmsUiState>`，界面通过 `collectAsStateWithLifecycle()` 响应更新。

更多技术细节请查阅项目文档：

- [文档目录](docs/README.md)
- [应用架构文档](docs/architecture.md)
- [JBD BLE 协议说明](docs/protocol.md)
- [开发者 / AI 协作指南](AGENTS.md)

## 项目结构

```text
app/src/
  main/kotlin/com/gytxtx/openjbd/
    OpenJbdApplication.kt          Hilt Application 入口
    MainActivity.kt                主界面宿主、权限结果与设置动作处理
    MainScreen.kt                  顶部栏、自适应 NavigationBar / NavigationRail 与 NavHost
    OverviewScreen.kt              实时总览页面 (Compose)
    ParametersScreen.kt            30 项分组只读参数页 (Compose)
    SettingsScreen.kt              设置页与选项弹窗 (Compose)
    DeviceListActivity.kt          BLE 扫描、权限恢复与设备类型识别
    DeviceListScreen.kt            设备列表与下拉刷新界面 (Compose)
    DashboardActivity.kt           横屏常亮全屏仪表盘宿主
    DashboardScreen.kt             自适应大字遥测仪表盘 (Compose)
    AboutActivity.kt               关于页面宿主
    AboutScreen.kt                 关于页面 (Compose)
    LicensesActivity.kt            开源许可证页面宿主
    LicensesScreen.kt              许可证列表与原文弹窗 (Compose)
    OpenJbdTheme.kt                Material 3 主题、排版、圆角与动效规格
    ComposePageContent.kt          共享页面排版与卡片/徽章组件
    BmsConnectionManager.kt        BLE GATT 生命周期、命令队列、轮询与自动重连
    AppSettings.kt                 SharedPreferences 配置存储与本地化上下文
    SystemBars.kt                  Dashboard 全屏沉浸式系统栏控制
    Ext.kt                         均衡与保护状态文案格式化扩展
    data/
      BmsRepository.kt             BmsUiState、ConnectionState 与 StateFlow 仓库
    ble/
      BleConstants.kt              JBD BLE Service / Characteristic / CCCD UUID
    protocol/
      JbdCommands.kt               JBD 请求帧构造与校验和计算
      JbdFrame.kt                  JBD 响应帧解析与校验
      JbdFrameAssembler.kt         BLE 通知字节流重组器
      JbdParser.kt                 基础信息、单体电压与扩展参数解码
      JbdBasicInfo.kt              基础遥测数据模型
      JbdCellVoltages.kt           单体电压及统计汇总模型
      JbdDeviceInfo.kt             厂商与设备扩展信息模型
      JbdParseException.kt         协议解析异常
  test/kotlin/com/gytxtx/openjbd/
    PermissionRecoveryTest.kt      权限恢复逻辑单元测试
    protocol/                      协议帧解析、重组与命令校验单元测试
    ui/Material3ResourceTest.kt    WCAG 对比度、主题角色与中英文字符串一致性测试
  androidTest/kotlin/com/gytxtx/openjbd/
    *Test.kt                       基于 compose-ui-test-junit4 的界面回归测试
tests/
  deploy-debug.Tests.ps1           本地部署脚本回归检查
```

## 构建与测试

### 环境要求

- JDK 17
- Android SDK：`compileSdk 36`、`targetSdk 36`、`minSdk 23`

### 常用命令（Windows PowerShell）

```powershell
# 构建 Debug APK（输出至 app/build/outputs/apk/debug/app-debug.apk）
.\gradlew.bat assembleDebug

# 构建并安装到已连接设备
.\gradlew.bat installDebug

# 离线模式构建并部署到设备
.\deploy-debug.ps1

# 运行 JVM 单元测试（JUnit 4 + kotlinx-coroutines-test）
.\gradlew.bat testDebugUnitTest

# 在已连接设备或模拟器上运行 Compose UI 测试
.\gradlew.bat connectedDebugAndroidTest
```

GitHub Actions 持续集成配置位于 [.github/workflows/android-debug.yml](.github/workflows/android-debug.yml)，会在推送或 PR 到 `main` 分支时自动执行 `testDebugUnitTest` 与 `assembleDebug` 并上传 Debug APK 产物。

## 当前限制

- 不支持写入或修改 BMS 保护参数、均衡阈值与校准数据。
- 不支持固件 OTA、二维码扫描、设备绑定或账号/云端同步。
- 不支持历史数据曲线记录与导出。
- 协议兼容性主要围绕已测试的 JBD / 嘉佰达 BLE 模块；其他厂商或定制固件可能需要调整 UUID、指令偏移或解析规则。
- 自动重连依赖系统蓝牙栈回调；若系统关闭蓝牙、权限被回收或 BMS 处于深度休眠状态，需恢复条件或唤醒 BMS 后再行连接。

## 参考资料

- 原版“小象电动”APK 协议行为参考
- JBD BMS 通信协议资料：<https://shishir-dey.github.io/open_battery/>

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
