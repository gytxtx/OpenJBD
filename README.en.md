# OpenJBD

> English | [简体中文](README.md)

OpenJBD is a local Android BLE monitoring app for **JBD (Jiabaida / 嘉佰达 / Xiaoxiang Electric / 小象电动)** BMS units. Its scope is deliberately narrow: open the app, connect to your battery, and quickly see its key status — no accounts, no cloud, no data uploads, and no entry points for high-risk parameter modification.

<p>
  <img src="docs/screenshots/overview-en.png" width="240" alt="Connected BMS overview showing state of charge, voltage, current, power, and protection status">
  <img src="docs/screenshots/cell-voltages-en.png" width="240" alt="Cell voltage grid showing individual readings and the minimum, maximum, delta, and average voltages">
</p>

## Design Trade-offs

The original "Xiaoxiang Electric" (小象电动) client is a full-featured app, but it also includes accounts, cloud APIs, device binding, QR scanning, firmware OTA, and extensive parameter calibration/modification screens. OpenJBD takes a lighter route:

| Dimension | OpenJBD | Original Xiaoxiang / JBD App |
| --- | --- | --- |
| Product positioning | Lightweight local BLE status viewer | Full vendor configuration & maintenance tool |
| Accounts & cloud | No accounts, no network APIs, no data uploads | Login/registration, cloud permissions, device binding |
| Network permission | No `INTERNET` permission declared | Network & related background permissions required |
| Parameter writes & OTA | No user-facing threshold changes, calibration, or OTA | Protection parameters, balancing, calibration, firmware upgrades |
| UI design | 100% Jetpack Compose Material 3 | Traditional multi-page maintenance flows |
| Target use cases | Everyday battery monitoring & in-vehicle/tablet dashboards | Device debugging, after-sales maintenance, parameter configuration |

> [!NOTE]
> To read read-only extended info such as serial number, manufacturer, and battery model, OpenJBD sends protocol commands to enter/exit extended read mode during the first polling cycle after connecting; however, the app provides no user entry point for modifying protection thresholds, calibration parameters, or MOS switches.

## Core Features

### Device Scanning & Connection

- Filters nearby devices by JBD BLE Service UUID. Each scan lasts up to 8 seconds, and discovered devices can be selected as they appear. Refresh from the toolbar or pull down once the scan ends.
- Groups batteries and displays in discovery order within each group. Each row shows the full BLE address and signal strength, with a label for the last selected device.
- Inline recovery buttons for denied permissions, disabled Bluetooth, and (on Android 6–11) disabled location services (re-request permission or jump straight to the relevant system settings).
- **Auto-connect on launch** to the last manually selected device; auto-reconnect after unexpected disconnection with a 5-second initial backoff up to 30 seconds; manual disconnect or tapping cancel reconnect stops the current reconnect round.

### Real-time Overview

- **Key readings** show state of charge, charging status, total voltage, current, and instantaneous power. Active protection reasons appear above the charge reading.
- **BMS status** shows the charge and discharge MOS switches, cell balancing, and full protection details. Select **View all** on the protection notice to jump to this section.
- **Capacity** shows remaining and learned or nominal capacity, cycle count, and time-to-full or time-to-empty estimates.
- **Battery pack & temperature**: cell count, NTC count, firmware version, MOS & per-probe temperature grid, temperature-delta calculation, switchable between Celsius (℃) and Fahrenheit (℉).
- **Cell voltages**: min / max / delta / average summary, plus per-cell voltage with progress bars (marking highest, lowest, and balancing cells); choose list or grid layout for individual cells in Settings.

### Read-only Parameters

30 read-only parameters in **5 groups: Connection, Battery Info, Capacity, Electrical Parameters, Status & Protection**, covering BLE name, BLE address, BMS version, production date, BMS/battery model, BMS address, rated charge and discharge current, rated discharge power, manufacturer, serial number, barcode, various capacities, charge/discharge MOS state, extended flags, Alter value, balancing current, and full balancing/protection status text.

See the available Bluetooth name and BLE address as soon as the connection starts. Group links appear when the first basic reading arrives. Battery model and serial number lead the Battery Info group, and long values wrap onto multiple lines.

### Landscape Dashboard

When connected, enter a fullscreen immersive landscape dashboard from the top bar: keep-screen-on, high-contrast dark telemetry palette, adaptive large type showing SOC, total voltage, current, and power — suited for in-vehicle screens, tablets, or distance monitoring.

![Dark landscape dashboard showing state of charge, pack voltage, current, power, cell voltages, and temperature](docs/screenshots/dashboard-en.png)

### Personalization & Localization

- **Theme**: follow system / always dark / always light.
- **Language**: follow system / Simplified Chinese / English; `locales_config.xml` configured for Android 13+ per-app system language settings.
- **Refresh interval** can be set to 1, 2, 5, or 10 seconds. The default is 2 seconds.
- **About & licenses**: shows version info, repository link, and full open-source license texts for all runtime dependencies.

## Permissions & Privacy

OpenJBD declares only the minimal permission set required for BLE scanning and connection in [AndroidManifest.xml](app/src/main/AndroidManifest.xml), explicitly disables system backup (`allowBackup="false"`), and **does not declare the `INTERNET` permission**:

- **Android 12+ (API 31+)**:
  - `BLUETOOTH_SCAN` (with `usesPermissionFlags="neverForLocation"`)
  - `BLUETOOTH_CONNECT`
- **Android 6–11 (API 23–30, `maxSdkVersion="30"`)**:
  - `BLUETOOTH`, `BLUETOOTH_ADMIN`
  - `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` (only to satisfy legacy Android BLE scanning requirements; the app does not read, store, or upload location data)

## Usage Guide

1. Open OpenJBD and tap **Select Device** on the Overview tab (or the Bluetooth icon in the top bar).
2. Pick the target BMS from the device list and wait for connection and service discovery.
3. On the **Overview** tab, view real-time capacity, electrical parameters, temperature, and per-cell voltages; switch to the **Parameters** tab for read-only extended parameters.
4. While connected, tap the fullscreen icon in the top bar of the Overview tab to enter the **landscape dashboard**, or tap the disconnect icon to disconnect.
5. To connect to the last device on launch and reconnect after an unexpected disconnect, enable **Auto-connect and reconnect** in Settings.

## Architecture & Documentation

- **Language & toolchain**: 100% Kotlin (`2.3.21`), AGP `9.0.1`, Gradle `9.1.0` (Kotlin DSL + Version Catalog), JDK `17`.
- **UI & navigation**: Jetpack Compose Material 3 (Compose BOM `2026.06.00`) + Navigation Compose `2.9.8`; on large screens (width `>= 600dp` and height `>= 280dp`) a side `NavigationRail` is used automatically. Tablet widths (`>= 840dp`, more columns at `>= 1180dp`) reflow Overview, Parameters and Settings into multi-column panels, with the page measure widening to `900dp` / `1180dp`.
- **Icons**: local [Material Symbols Rounded](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/symbols/web) vector icons (24 dp baseline; filled when selected, outlined otherwise for main navigation).
- **Dependency injection & state flow**: Hilt `2.60.1` (KSP) manages singletons; `BmsConnectionManager` schedules the BLE GATT queue and writes state into `BmsRepository`'s `StateFlow<BmsUiState>`; UI reacts via `collectAsStateWithLifecycle()`.

More technical details in the project docs (currently in Chinese):

- [Docs index](docs/README.md)
- [App architecture](docs/architecture.md)
- [JBD BLE protocol](docs/protocol.md)
- [Developer / AI collaboration guide](AGENTS.md)

## Project Structure

```text
app/src/
  main/kotlin/com/gytxtx/openjbd/
    OpenJbdApplication.kt          Hilt Application entry point
    MainActivity.kt                Main screen host, permission results, settings actions
    MainScreen.kt                  Top bar, adaptive NavigationBar / NavigationRail, NavHost
    OverviewScreen.kt              Real-time overview page (Compose)
    ParametersScreen.kt            Grouped read-only parameters page, 30 rows (Compose)
    SettingsScreen.kt              Settings page & option dialogs (Compose)
    DeviceListActivity.kt          BLE scanning, permission recovery, device type detection
    DeviceListScreen.kt            Device list & pull-to-refresh UI (Compose)
    DashboardActivity.kt           Landscape keep-screen-on fullscreen dashboard host
    DashboardScreen.kt             Adaptive large-type telemetry dashboard (Compose)
    AboutActivity.kt               About page host
    AboutScreen.kt                 About page (Compose)
    LicensesActivity.kt            Open-source licenses page host
    LicensesScreen.kt              License list & full-text dialog (Compose)
    OpenJbdTheme.kt                Material 3 theme, typography, shapes, motion
    ComposePageContent.kt          Shared page layout, card & badge components
    BmsConnectionManager.kt        BLE GATT lifecycle, command queue, polling, auto-reconnect
    AppSettings.kt                 SharedPreferences storage & localized context
    SystemBars.kt                  Dashboard fullscreen immersive system bar control
    Ext.kt                         Balancing & protection status formatting extensions
    data/
      BmsRepository.kt             BmsUiState, ConnectionState, StateFlow repository
    ble/
      BleConstants.kt              JBD BLE Service / Characteristic / CCCD UUIDs
    protocol/
      JbdCommands.kt               JBD request frame construction & checksum
      JbdFrame.kt                  JBD response frame parsing & validation
      JbdFrameAssembler.kt         BLE notification byte-stream reassembler
      JbdParser.kt                 Basic info, cell voltage & extended parameter decoding
      JbdBasicInfo.kt              Basic telemetry data model
      JbdCellVoltages.kt           Cell voltage & statistics summary model
      JbdDeviceInfo.kt             Manufacturer & device extended info model
      JbdParseException.kt         Protocol parsing exception
  test/kotlin/com/gytxtx/openjbd/
    PermissionRecoveryTest.kt      Permission recovery logic unit tests
    protocol/                      Frame parsing, reassembly & command checksum unit tests
    ui/Material3ResourceTest.kt    WCAG contrast, theme roles, zh/en string parity tests
  androidTest/kotlin/com/gytxtx/openjbd/
    *Test.kt                       Compose UI regression tests (compose-ui-test-junit4)
tests/
  deploy-debug.Tests.ps1           Local deploy script regression checks
```

## Build & Test

### Requirements

- JDK 17
- Android SDK: `compileSdk 36`, `targetSdk 36`, `minSdk 23`

### Common Commands (Windows PowerShell)

```powershell
# Build debug APK (output to app/build/outputs/apk/debug/app-debug.apk)
.\gradlew.bat assembleDebug

# Build and install to a connected device
.\gradlew.bat installDebug

# Offline build + deploy to device
.\deploy-debug.ps1

# Run JVM unit tests (JUnit 4 + kotlinx-coroutines-test)
.\gradlew.bat testDebugUnitTest

# Run Compose UI tests on a connected device or emulator
.\gradlew.bat connectedDebugAndroidTest
```

GitHub Actions CI is configured at [.github/workflows/android-debug.yml](.github/workflows/android-debug.yml); on push or PR to `main` it runs `testDebugUnitTest` and `assembleDebug` and uploads the debug APK artifact.

## Current Limitations

- No writing or modifying BMS protection parameters, balancing thresholds, or calibration data.
- No firmware OTA, QR scanning, device binding, or account/cloud sync.
- No historical data logging or export.
- Protocol compatibility mainly targets tested JBD / Jiabaida BLE modules; other vendors or custom firmware may require adjusting UUIDs, command offsets, or parsing rules.
- Auto-reconnect relies on system Bluetooth stack callbacks; if Bluetooth is turned off, permissions are revoked, or the BMS is in deep sleep, restore the conditions or wake the BMS before reconnecting.

## References

- Original "Xiaoxiang Electric" (小象电动) APK protocol behavior reference
- JBD BMS communication protocol documentation: <https://shishir-dey.github.io/open_battery/>

## License

This project is open source under the [MIT License](LICENSE).
