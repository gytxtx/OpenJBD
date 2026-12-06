package com.gytxtx.openjbd.ble

/** Tracks callbacks and the command deadline on the same looper as the connection manager. */
internal class GattSession<Gatt : Any>(
    private val post: (Runnable) -> Unit,
    private val postDelayed: (Runnable, Long) -> Unit,
    private val removeCallbacks: (Runnable) -> Unit,
    private val commandTimeoutMs: Long,
    onCommandTimeout: (waitingForWrite: Boolean) -> Unit
) {
    var current: Gatt? = null
    var waitingForWrite = false
        private set

    private val commandDeadline = Runnable { onCommandTimeout(waitingForWrite) }

    fun postCallback(source: Gatt, action: () -> Unit) {
        // Validate when the callback runs so a queued event cannot cross a session change.
        post(Runnable { if (current === source) action() })
    }

    fun startWrite() {
        waitingForWrite = true
        scheduleDeadline()
    }

    fun awaitResponse(maxDelayMs: Long = commandTimeoutMs) {
        waitingForWrite = false
        scheduleDeadline(minOf(commandTimeoutMs, maxDelayMs))
    }

    fun clearCommand() {
        waitingForWrite = false
        removeCallbacks(commandDeadline)
    }

    fun detach(): Gatt? {
        val previous = current
        current = null
        clearCommand()
        return previous
    }

    private fun scheduleDeadline(delayMs: Long = commandTimeoutMs) {
        removeCallbacks(commandDeadline)
        postDelayed(commandDeadline, delayMs)
    }
}
