package com.gytxtx.openjbd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.gytxtx.openjbd.ble.BleConstants
import com.gytxtx.openjbd.ble.GattSession
import com.gytxtx.openjbd.data.BmsRepository
import com.gytxtx.openjbd.data.BmsStatusMessage
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdCommands
import com.gytxtx.openjbd.protocol.JbdDeviceInfo
import com.gytxtx.openjbd.protocol.JbdFrame
import com.gytxtx.openjbd.protocol.JbdFrameAssembler
import com.gytxtx.openjbd.protocol.JbdParseException
import com.gytxtx.openjbd.protocol.JbdParser
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BmsConnectionManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: BmsRepository
) : DefaultLifecycleObserver {
    // All session and command state is confined to the main looper.
    private val handler = Handler(Looper.getMainLooper())
    private val session = GattSession<BluetoothGatt>(
        post = { handler.post(it) },
        postDelayed = { callback, delay -> handler.postDelayed(callback, delay) },
        removeCallbacks = handler::removeCallbacks,
        commandTimeoutMs = COMMAND_TIMEOUT_MS,
        onCommandTimeout = ::handleCommandTimeout
    )
    private val frameAssembler = JbdFrameAssembler()
    private val commandQueue = ArrayDeque<CommandRequest>()

    private var adapter: BluetoothAdapter? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var connected = false
    private var notificationsEnabled = false
    private var pollingActive = false
    private var pendingResponse: JbdFrame? = null
    private var currentCommand: CommandRequest? = null
    private var connectedDeviceName: String? = null
    private var connectedDeviceAddress: String? = null
    private var autoReconnectEnabled = false
    private var intentionalDisconnect = false
    private var reconnectScheduled = false
    private var autoReconnectAddress: String? = null
    private var autoReconnectName: String? = null
    private var reconnectAttempts = 0
    @get:VisibleForTesting
    internal var refreshIntervalMs = 2000L
        private set
    private var extendedInfoRequested = false
    private var extendedReadDeadlineMillis: Long? = null

    private val pollRunnable = Runnable {
        if (!canPoll()) return@Runnable
        enqueuePollCycle(commandQueue, includeExtendedInfo = !extendedInfoRequested)
        extendedInfoRequested = true
        drainCommandQueue()
    }

    private fun handleCommandTimeout(waitingForWrite: Boolean) {
        val request = currentCommand ?: return
        if (waitingForWrite) {
            failConnection(ConnectionState.CONNECTION_FAILED, message(R.string.status_write_timeout))
        } else {
            frameAssembler.reset()
            failCommand(request, responseTimedOut = true)
        }
    }

    private val setupTimeoutRunnable = Runnable {
        when (repository.getSnapshot().connectionState) {
            ConnectionState.CONNECTING ->
                failConnection(ConnectionState.CONNECTION_FAILED, message(R.string.status_connect_timeout))
            ConnectionState.DISCOVERING_SERVICES ->
                failConnection(ConnectionState.SERVICE_DISCOVERY_FAILED, message(R.string.status_discovery_timeout))
            ConnectionState.ENABLING_NOTIFICATIONS ->
                failConnection(ConnectionState.NOTIFICATIONS_FAILED, message(R.string.status_notifications_timeout))
            else -> Unit
        }
    }

    private val reconnectRunnable = Runnable {
        reconnectScheduled = false
        if (!shouldAutoReconnect() || connected) return@Runnable
        connectInternal(autoReconnectAddress, autoReconnectName, true)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) =
            withCurrentGatt(gatt) { handleConnectionStateChange(gatt, status, newState) }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) =
            withCurrentGatt(gatt) { handleServicesDiscovered(gatt, status) }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (characteristic.uuid == BleConstants.NOTIFY_UUID) {
                val value = characteristic.value?.copyOf() ?: return
                withCurrentGatt(gatt) { handleIncoming(value) }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == BleConstants.NOTIFY_UUID) {
                withCurrentGatt(gatt) { handleIncoming(value) }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) = withCurrentGatt(gatt) {
            if (characteristic.uuid == BleConstants.WRITE_UUID) handleCharacteristicWrite(status)
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
            withCurrentGatt(gatt) {
                if (repository.getSnapshot().connectionState == ConnectionState.ENABLING_NOTIFICATIONS &&
                    descriptor.uuid == BleConstants.CLIENT_CONFIG_UUID &&
                    descriptor.characteristic.uuid == BleConstants.NOTIFY_UUID
                ) {
                    if (status == BluetoothGatt.GATT_SUCCESS) startReading()
                    else failConnection(ConnectionState.NOTIFICATIONS_FAILED, message(R.string.status_notifications_failed))
                }
            }
    }

    private fun withCurrentGatt(source: BluetoothGatt, action: () -> Unit) {
        session.postCallback(source) {
            try {
                action()
            } catch (_: SecurityException) {
                failConnection(ConnectionState.PERMISSION_REQUIRED, message(R.string.status_auto_connect_permission_required))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_DISCONNECTED) {
            failConnection(ConnectionState.CONNECTION_FAILED, message(R.string.status_connection_failed, status))
            return
        }
        if (newState == BluetoothProfile.STATE_CONNECTED) {
            if (repository.getSnapshot().connectionState != ConnectionState.CONNECTING) return
            if (!hasConnectPermission()) {
                failConnection(ConnectionState.PERMISSION_REQUIRED, message(R.string.status_auto_connect_permission_required))
                return
            }
            connected = true
            updateStatus(ConnectionState.DISCOVERING_SERVICES, true, message(R.string.status_connected_discovering))
            scheduleSetupTimeout()
            if (!gatt.discoverServices()) {
                failConnection(ConnectionState.SERVICE_DISCOVERY_FAILED, message(R.string.status_service_discovery_start_failed))
            }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
            clearSession(disconnect = false)
            if (!intentionalDisconnect && shouldAutoReconnect()) {
                scheduleReconnect(message(R.string.status_connection_lost))
            } else if (!intentionalDisconnect) {
                publishDisconnected(ConnectionState.CONNECTION_FAILED, message(R.string.status_connection_lost), true)
            } else {
                publishDisconnected(ConnectionState.DISCONNECTED, message(R.string.status_select_bms))
            }
        }
    }

    private fun handleServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (repository.getSnapshot().connectionState != ConnectionState.DISCOVERING_SERVICES) return
        if (status != BluetoothGatt.GATT_SUCCESS) {
            failConnection(ConnectionState.SERVICE_DISCOVERY_FAILED, message(R.string.status_service_discovery_failed, status))
            return
        }
        val service = gatt.getService(BleConstants.SERVICE_UUID)
        if (service == null) {
            failConnection(ConnectionState.SERVICE_NOT_FOUND, message(R.string.status_jbd_service_not_found))
            return
        }
        val write = service.getCharacteristic(BleConstants.WRITE_UUID)
        val notify = service.getCharacteristic(BleConstants.NOTIFY_UUID)
        if (write == null || notify == null) {
            failConnection(ConnectionState.CHARACTERISTICS_NOT_FOUND, message(R.string.status_jbd_characteristics_not_found))
            return
        }
        writeCharacteristic = write
        updateStatus(ConnectionState.ENABLING_NOTIFICATIONS, true, message(R.string.status_enabling_notifications))
        scheduleSetupTimeout()
        if (!enableNotifications(gatt, notify)) {
            failConnection(ConnectionState.NOTIFICATIONS_FAILED, message(R.string.status_notifications_failed))
        }
    }

    private fun handleCharacteristicWrite(status: Int) {
        val request = currentCommand ?: return
        if (!session.waitingForWrite) return
        if (status != BluetoothGatt.GATT_SUCCESS) {
            failCommand(request)
            return
        }
        val response = pendingResponse
        if (response != null) {
            processResponse(request, response)
        } else {
            val remaining = if (request.kind.isOptionalRead) extendedReadTimeLeft() else null
            session.awaitResponse(remaining ?: COMMAND_TIMEOUT_MS)
        }
    }

    private fun scheduleSetupTimeout() {
        handler.removeCallbacks(setupTimeoutRunnable)
        handler.postDelayed(setupTimeoutRunnable, SETUP_TIMEOUT_MS)
    }

    init {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        adapter = manager?.adapter
    }

    @MainThread
    fun refreshLocalizedStatus() {
        updateState { snapshot ->
            val status = snapshot.statusMessage
                ?: message(R.string.status_select_bms).takeIf {
                    snapshot.connectionState == ConnectionState.DISCONNECTED && snapshot.status.isNullOrEmpty()
                }
            if (status != null) snapshot.withConnectionState(snapshot.connectionState, snapshot.connected, localized(status), status)
            else snapshot
        }
    }

    @MainThread
    internal fun reportMissingSavedDevice() {
        publishDisconnected(ConnectionState.INVALID_DEVICE, message(R.string.status_auto_connect_no_device))
    }

    fun isConnected(): Boolean = repository.getSnapshot().connected

    fun connectedDeviceName(): String? = repository.getSnapshot().deviceName

    @MainThread
    fun setRefreshInterval(intervalMs: Long) {
        val interval = maxOf(1000L, intervalMs)
        if (refreshIntervalMs == interval) return
        refreshIntervalMs = interval
        schedulePoll(0L)
    }

    override fun onStart(owner: LifecycleOwner) {
        pollingActive = true
        if (notificationsEnabled) {
            updateState { state ->
                val basic = if (state.basicInfo == null) state else state.withStaleBasicInfo()
                if (basic.cellVoltages == null) basic else basic.withStaleCellVoltages()
            }
        }
        schedulePoll(0L)
    }

    override fun onStop(owner: LifecycleOwner) {
        pollingActive = false
        handler.removeCallbacks(pollRunnable)
    }

    @MainThread
    fun setAutoReconnect(enabled: Boolean, address: String?, name: String?) {
        autoReconnectEnabled = enabled
        autoReconnectAddress = address
        autoReconnectName = if (name.isNullOrEmpty()) address else name
        if (!shouldAutoReconnect()) {
            handler.removeCallbacks(reconnectRunnable)
            val wasWaiting = reconnectScheduled
            reconnectScheduled = false
            reconnectAttempts = 0
            if (wasWaiting) {
                publishDisconnected(ConnectionState.DISCONNECTED, message(R.string.status_reconnect_cancelled))
            }
        }
    }

    @MainThread
    internal fun canStartSavedConnection(): Boolean {
        val snapshot = repository.getSnapshot()
        return !snapshot.connected && snapshot.connectionState != ConnectionState.CONNECTING &&
            snapshot.connectionState != ConnectionState.WAITING_RECONNECT
    }

    @MainThread
    internal fun canAutoConnectOnLaunch(): Boolean = !intentionalDisconnect && canStartSavedConnection()

    @MainThread
    fun connect(address: String, name: String?) = connectInternal(address, name, false)

    @SuppressLint("MissingPermission")
    private fun connectInternal(address: String?, name: String?, reconnect: Boolean) {
        disconnectInternal(publishState = false)
        intentionalDisconnect = false
        if (!reconnect) reconnectAttempts = 0
        val adapter = adapter
        if (adapter == null) {
            handleConnectPrecheckFailure(ConnectionState.BLUETOOTH_UNAVAILABLE, message(R.string.status_bluetooth_unavailable), reconnect)
            return
        }
        if (!hasConnectPermission()) {
            handleConnectPrecheckFailure(ConnectionState.PERMISSION_REQUIRED, message(R.string.status_auto_connect_permission_required), reconnect)
            return
        }
        connectedDeviceAddress = address
        connectedDeviceName = name?.takeIf { it.isNotEmpty() } ?: address
        try {
            if (!adapter.isEnabled) {
                val resource = if (reconnect) R.string.status_auto_connect_bluetooth_off else R.string.status_bluetooth_off
                handleConnectPrecheckFailure(ConnectionState.BLUETOOTH_OFF, message(resource), reconnect)
                return
            }
            val device = adapter.getRemoteDevice(requireNotNull(address))
            publishSessionState(
                ConnectionState.CONNECTING, connectedDeviceName, address,
                message(R.string.status_connecting, connectedDeviceName)
            )
            session.current = device.connectGatt(context, false, gattCallback)
            if (session.current != null) {
                scheduleSetupTimeout()
            } else {
                failConnection(ConnectionState.CONNECTION_FAILED, message(R.string.status_connection_start_failed))
            }
        } catch (_: IllegalArgumentException) {
            publishDisconnected(ConnectionState.INVALID_DEVICE, message(R.string.status_auto_connect_invalid_device), true)
        } catch (_: SecurityException) {
            failConnection(ConnectionState.PERMISSION_REQUIRED, message(R.string.status_auto_connect_permission_required))
        }
    }

    @MainThread
    fun disconnect() = disconnectInternal(true)

    @MainThread
    fun cancelReconnect() {
        handler.removeCallbacks(reconnectRunnable)
        if (!reconnectScheduled && repository.getSnapshot().connectionState != ConnectionState.WAITING_RECONNECT) return
        intentionalDisconnect = true; reconnectScheduled = false; reconnectAttempts = 0
        publishDisconnected(ConnectionState.DISCONNECTED, message(R.string.status_reconnect_cancelled))
    }

    private fun disconnectInternal(publishState: Boolean) {
        if (publishState) intentionalDisconnect = true
        handler.removeCallbacks(reconnectRunnable)
        reconnectScheduled = false
        clearSession(disconnect = true)
        if (publishState) publishDisconnected(ConnectionState.DISCONNECTED, message(R.string.status_select_bms))
    }

    @SuppressLint("MissingPermission")
    private fun clearSession(disconnect: Boolean) {
        val previousGatt = session.detach()
        connected = false
        notificationsEnabled = false
        extendedInfoRequested = false
        extendedReadDeadlineMillis = null
        pendingResponse = null
        currentCommand = null
        commandQueue.clear()
        writeCharacteristic = null
        handler.removeCallbacks(pollRunnable)
        handler.removeCallbacks(setupTimeoutRunnable)
        frameAssembler.reset()
        if (previousGatt != null && hasConnectPermission()) {
            try {
                try {
                    if (disconnect) previousGatt.disconnect()
                } finally {
                    previousGatt.close()
                }
            } catch (_: SecurityException) {
                // BLE permission may have changed after the check.
            }
        }
    }

    private fun hasConnectPermission(): Boolean = Build.VERSION.SDK_INT < 31 || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun enableNotifications(bluetoothGatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic): Boolean {
        if (!hasConnectPermission()) return false
        if (!bluetoothGatt.setCharacteristicNotification(characteristic, true)) return false
        val descriptor = characteristic.getDescriptor(BleConstants.CLIENT_CONFIG_UUID) ?: return false
        if (Build.VERSION.SDK_INT >= 33) return bluetoothGatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return bluetoothGatt.writeDescriptor(descriptor)
    }

    private fun startReading() {
        handler.removeCallbacks(setupTimeoutRunnable)
        notificationsEnabled = true
        reconnectAttempts = 0
        updateStatus(ConnectionState.READY, true, message(R.string.status_ready_reading))
        schedulePoll(500L)
    }

    private fun canPoll(): Boolean =
        pollingActive && notificationsEnabled && currentCommand == null && commandQueue.isEmpty()

    private fun schedulePoll(delayMillis: Long) {
        if (!canPoll()) return
        handler.removeCallbacks(pollRunnable)
        handler.postDelayed(pollRunnable, delayMillis)
    }

    private fun extendedReadTimeLeft(): Long? =
        extendedReadDeadlineMillis?.let { (it - SystemClock.uptimeMillis()).coerceAtLeast(0L) }

    private fun drainCommandQueue() {
        if (!notificationsEnabled || currentCommand != null) return
        if (extendedReadTimeLeft() == 0L) {
            discardOptionalReads(commandQueue)
            extendedReadDeadlineMillis = null
        }
        val request = commandQueue.pollFirst()
        if (request != null) {
            sendCommand(request)
        } else {
            schedulePoll(refreshIntervalMs)
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun sendCommand(request: CommandRequest) {
        if (!hasConnectPermission()) {
            failConnection(ConnectionState.PERMISSION_REQUIRED, message(R.string.status_auto_connect_permission_required))
            return
        }
        val gatt = checkNotNull(session.current)
        val characteristic = checkNotNull(writeCharacteristic)
        currentCommand = request
        session.startWrite()
        val started = try {
            if (Build.VERSION.SDK_INT >= 33) {
                gatt.writeCharacteristic(characteristic, request.command, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                characteristic.value = request.command
                gatt.writeCharacteristic(characteristic)
            }
        } catch (_: SecurityException) {
            failConnection(ConnectionState.PERMISSION_REQUIRED, message(R.string.status_auto_connect_permission_required))
            return
        }
        if (!started) failCommand(request)
    }

    private fun handleIncoming(value: ByteArray) {
        if (!notificationsEnabled) return
        val frames = frameAssembler.append(value)
        val request = currentCommand ?: return
        val frame = frames.firstOrNull(request::matches) ?: return
        if (session.waitingForWrite) {
            if (pendingResponse == null) pendingResponse = frame
        } else {
            processResponse(request, frame)
        }
    }

    private fun processResponse(request: CommandRequest, frame: JbdFrame) {
        try {
            when (request.kind) {
                CommandKind.BASIC_INFO -> {
                    val info = JbdParser.parseBasicInfo(frame)
                    val status = message(R.string.status_ready_reading)
                    updateState { it.withBasicInfo(info, localized(status), status) }
                }
                CommandKind.CELL_VOLTAGES -> {
                    val voltages = JbdParser.parseCellVoltages(frame)
                    updateState { it.withCellVoltages(voltages, it.status) }
                }
                CommandKind.FACTORY_MODE, CommandKind.CLOSE_FACTORY_MODE -> {
                    if (frame.status != 0) {
                        failCommand(request)
                        return
                    }
                    extendedReadDeadlineMillis = if (request.kind == CommandKind.FACTORY_MODE) {
                        SystemClock.uptimeMillis() + EXTENDED_READ_BUDGET_MS
                    } else {
                        null
                    }
                }
                else -> handleDeviceInfoFrame(request.kind, frame)
            }
        } catch (error: JbdParseException) {
            if (markTelemetryStale(request)) {
                updateStatus(ConnectionState.PARSE_ERROR, connected, message(R.string.status_parse_error, error.message))
            }
        }
        completeCurrentCommand()
    }

    private fun failCommand(request: CommandRequest, responseTimedOut: Boolean = false) {
        when (request.kind) {
            CommandKind.FACTORY_MODE -> {
                // An acknowledged write with no response may have opened factory mode.
                // Keep the close command in this case, but skip the optional reads.
                discardOptionalReads(commandQueue)
                if (!responseTimedOut && commandQueue.peekFirst()?.kind == CommandKind.CLOSE_FACTORY_MODE) {
                    commandQueue.removeFirst()
                }
            }
            CommandKind.CLOSE_FACTORY_MODE -> {
                failConnection(ConnectionState.ERROR, message(R.string.status_factory_close_failed))
                return
            }
            else -> markTelemetryStale(request)
        }
        completeCurrentCommand()
    }

    private fun markTelemetryStale(request: CommandRequest): Boolean {
        when (request.kind) {
            CommandKind.BASIC_INFO -> updateState { it.withStaleBasicInfo() }
            CommandKind.CELL_VOLTAGES -> updateState { it.withStaleCellVoltages() }
            else -> return false
        }
        return true
    }

    @Throws(JbdParseException::class)
    private fun handleDeviceInfoFrame(kind: CommandKind, frame: JbdFrame) {
        updateState { snapshot ->
            val info = snapshot.deviceInfo ?: JbdDeviceInfo.EMPTY
            val updated = when (kind) {
                CommandKind.SERIAL_NUMBER -> info.withSerialNumber(JbdParser.parseSerialNumber(frame))
                CommandKind.BARCODE -> info.withBarcode(JbdParser.parseText(frame))
                CommandKind.MANUFACTURER -> info.withManufacturer(JbdParser.parseText(frame))
                CommandKind.BATTERY_MODEL -> info.withBatteryModel(JbdParser.parseText(frame))
                CommandKind.EXT_RATINGS, CommandKind.EXT_BMS_ADDRESS, CommandKind.EXT_BMS_MODEL ->
                    applyExtendedParams(info, JbdParser.parseExtendedParams(frame))
                else -> info
            }
            if (updated !== info && updated.hasAnyField()) snapshot.withDeviceInfo(updated, snapshot.status) else snapshot
        }
    }

    private fun applyExtendedParams(info: JbdDeviceInfo, params: JbdParser.ExtendedParams): JbdDeviceInfo {
        if (params.start == EXT_RATINGS_START && params.data.size >= 8) {
            val dischargeCurrent = JbdParser.u16(params.data, 2).toFloat()
            val chargeCurrent = JbdParser.u16(params.data, 4).toFloat()
            val dischargePower = JbdParser.u16(params.data, 6).toFloat()
            return info.withRatings(chargeCurrent, dischargeCurrent, dischargePower)
        }
        if (params.start == EXT_BMS_ADDRESS_START) return info.withBmsAddress(JbdParser.hexFromBytes(params.data))
        if (params.start == EXT_BMS_MODEL_START) return info.withBmsModel(JbdParser.textFromBytes(params.data))
        return info
    }

    private fun completeCurrentCommand() {
        session.clearCommand()
        currentCommand = null
        pendingResponse = null
        drainCommandQueue()
    }

    private fun failConnection(state: ConnectionState, message: BmsStatusMessage) {
        disconnectInternal(false)
        if (shouldAutoReconnect()) scheduleReconnect(message) else publishDisconnected(state, message, true)
    }

    private fun publishDisconnected(state: ConnectionState, status: BmsStatusMessage) = publishDisconnected(state, status, false)

    private fun publishDisconnected(state: ConnectionState, status: BmsStatusMessage, keepDevice: Boolean) {
        val deviceName = if (keepDevice) connectedDeviceName else null
        val deviceAddress = if (keepDevice) connectedDeviceAddress else null
        if (!keepDevice) { connectedDeviceName = null; connectedDeviceAddress = null }
        publishSessionState(state, deviceName, deviceAddress, status)
    }

    private fun handleConnectPrecheckFailure(state: ConnectionState, status: BmsStatusMessage, reconnect: Boolean) {
        if (reconnect && shouldAutoReconnect()) scheduleReconnect(status) else publishDisconnected(state, status)
    }

    private fun shouldAutoReconnect(): Boolean = autoReconnectEnabled && !autoReconnectAddress.isNullOrEmpty()

    private fun scheduleReconnect(reason: BmsStatusMessage) {
        if (reconnectScheduled) return
        reconnectAttempts++
        val delayMs = minOf(AUTO_RECONNECT_MAX_DELAY_MS, AUTO_RECONNECT_BASE_DELAY_MS * reconnectAttempts)
        reconnectScheduled = true
        connectedDeviceAddress = autoReconnectAddress
        connectedDeviceName = if (autoReconnectName.isNullOrEmpty()) autoReconnectAddress else autoReconnectName
        publishSessionState(ConnectionState.WAITING_RECONNECT, connectedDeviceName, connectedDeviceAddress,
            message(R.string.status_reconnecting, reason, delayMs / 1000L))
        handler.postDelayed(reconnectRunnable, delayMs)
    }

    private fun message(@StringRes resourceId: Int, vararg args: Any?): BmsStatusMessage =
        BmsStatusMessage(resourceId, args.toList())

    private fun localized(message: BmsStatusMessage): String {
        val localizedContext = AppSettings.preferredContext(context)
        return message.render { resourceId, args -> localizedContext.getString(resourceId, *args) }
    }

    private fun updateStatus(state: ConnectionState, connected: Boolean, message: BmsStatusMessage) {
        updateState { it.withConnectionState(state, connected, localized(message), message) }
    }

    private fun publishSessionState(
        state: ConnectionState,
        name: String?,
        address: String?,
        message: BmsStatusMessage
    ) {
        updateState(
            BmsUiState.withConnectionState(state, false, name, address, localized(message), null, null)
                .copy(statusMessage = message)
        )
    }

    private fun updateState(snapshot: BmsUiState) = repository.update(snapshot)

    private fun updateState(transform: (BmsUiState) -> BmsUiState) =
        repository.update(transform(repository.getSnapshot()))

    internal enum class CommandKind(val isOptionalRead: Boolean = false) {
        BASIC_INFO, CELL_VOLTAGES, FACTORY_MODE, CLOSE_FACTORY_MODE,
        SERIAL_NUMBER(true), BARCODE(true), MANUFACTURER(true), BATTERY_MODEL(true),
        EXT_RATINGS(true), EXT_BMS_ADDRESS(true), EXT_BMS_MODEL(true)
    }

    internal class CommandRequest(
        private val responseCommand: Byte,
        val kind: CommandKind,
        val command: ByteArray,
        private val extendedStart: Int? = null
    ) {
        fun matches(frame: JbdFrame): Boolean {
            if (frame.command != (responseCommand.toInt() and 0xFF)) return false
            val start = extendedStart ?: return true
            return frame.payload.size >= 2 && JbdParser.u16(frame.payload, 0) == start
        }

        companion object {
            fun read(command: Byte, kind: CommandKind) =
                CommandRequest(command, kind, JbdCommands.readCommand(command))

            fun extended(start: Int, length: Int, kind: CommandKind) =
                CommandRequest(JbdCommands.CMD_EXTENDED_PARAMS, kind, JbdCommands.readExtendedParams(start, length), start)
        }
    }

    companion object {
        private const val AUTO_RECONNECT_BASE_DELAY_MS = 5000L
        private const val AUTO_RECONNECT_MAX_DELAY_MS = 30000L
        private const val SETUP_TIMEOUT_MS = 10_000L
        private const val COMMAND_TIMEOUT_MS = 2200L
        private const val EXTENDED_READ_BUDGET_MS = 3000L
        private const val EXT_RATINGS_START = 117
        private const val EXT_BMS_ADDRESS_START = 170
        private const val EXT_BMS_MODEL_START = 176

        internal fun discardOptionalReads(commandQueue: ArrayDeque<CommandRequest>) {
            while (commandQueue.peekFirst()?.kind?.isOptionalRead == true) {
                commandQueue.removeFirst()
            }
        }

        internal fun enqueuePollCycle(commandQueue: ArrayDeque<CommandRequest>, includeExtendedInfo: Boolean) {
            commandQueue.addLast(CommandRequest.read(JbdCommands.CMD_BASIC_INFO, CommandKind.BASIC_INFO))
            commandQueue.addLast(CommandRequest.read(JbdCommands.CMD_CELL_VOLTAGE, CommandKind.CELL_VOLTAGES))
            if (!includeExtendedInfo) return

            commandQueue.addLast(CommandRequest(JbdCommands.CMD_FACTORY_MODE, CommandKind.FACTORY_MODE, JbdCommands.openFactoryMode()))
            commandQueue.addLast(CommandRequest.read(JbdCommands.CMD_SERIAL_NUMBER, CommandKind.SERIAL_NUMBER))
            commandQueue.addLast(CommandRequest.read(JbdCommands.CMD_BARCODE, CommandKind.BARCODE))
            commandQueue.addLast(CommandRequest.read(JbdCommands.CMD_MANUFACTURER, CommandKind.MANUFACTURER))
            commandQueue.addLast(CommandRequest.read(JbdCommands.CMD_BATTERY_MODEL, CommandKind.BATTERY_MODEL))
            commandQueue.addLast(CommandRequest.extended(EXT_RATINGS_START, 4, CommandKind.EXT_RATINGS))
            commandQueue.addLast(CommandRequest.extended(EXT_BMS_ADDRESS_START, 6, CommandKind.EXT_BMS_ADDRESS))
            commandQueue.addLast(CommandRequest.extended(EXT_BMS_MODEL_START, 8, CommandKind.EXT_BMS_MODEL))
            commandQueue.addLast(CommandRequest(JbdCommands.CMD_CLOSE_FACTORY_MODE, CommandKind.CLOSE_FACTORY_MODE, JbdCommands.closeFactoryMode()))
        }
    }
}
