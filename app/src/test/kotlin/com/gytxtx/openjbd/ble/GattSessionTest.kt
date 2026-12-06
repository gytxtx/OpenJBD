package com.gytxtx.openjbd.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GattSessionTest {
    private val callbacks = ArrayDeque<Runnable>()
    private val deadlines = mutableMapOf<Runnable, Long>()
    private val expired = mutableListOf<Boolean>()
    private var now = 0L
    private val session = GattSession<Any>(
        post = callbacks::addLast,
        postDelayed = { callback, delay -> deadlines[callback] = now + delay },
        removeCallbacks = { deadlines.remove(it) },
        commandTimeoutMs = 2200,
        onCommandTimeout = expired::add
    )

    @Test
    fun callbacksQueuedByPreviousConnectionAreIgnored() {
        val first = Any()
        val second = Any()
        val received = mutableListOf<String>()
        session.current = first
        session.postCallback(first) { received.add("queued before replacement") }

        session.detach()
        session.current = second
        session.postCallback(first) { received.add("arrived after replacement") }
        session.postCallback(second) { received.add("current connection") }
        callbacks.forEach(Runnable::run)

        assertEquals(listOf("current connection"), received)
    }

    @Test
    fun writeTimesOutWithoutItsCallback() {
        session.startWrite()

        assertEquals(listOf(2200L), deadlines.values.toList())
        deadlines.keys.single().run()

        assertEquals(listOf(true), expired)
    }

    @Test
    fun acknowledgeRestartsDeadlineInResponsePhase() {
        session.startWrite()
        now = 600
        session.awaitResponse()

        assertEquals(listOf(2800L), deadlines.values.toList())
        deadlines.keys.single().run()

        assertEquals(listOf(false), expired)
    }

    @Test
    fun optionalReadUsesRemainingResponseBudgetAfterWriteAcknowledgement() {
        session.startWrite()
        assertEquals(listOf(2200L), deadlines.values.toList())

        now = 650
        session.awaitResponse(maxDelayMs = 350)

        assertEquals(listOf(1000L), deadlines.values.toList())
        deadlines.keys.single().run()
        assertEquals(listOf(false), expired)
    }

    @Test
    fun disconnectClearsDeadlineAndQueuedCallbacks() {
        val connection = Any()
        session.current = connection
        session.startWrite()
        session.postCallback(connection) { error("detached connection") }
        session.detach()
        callbacks.forEach(Runnable::run)

        assertTrue(deadlines.isEmpty())
        assertTrue(expired.isEmpty())
    }
}
