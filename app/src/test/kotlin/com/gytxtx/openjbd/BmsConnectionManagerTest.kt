package com.gytxtx.openjbd

import com.gytxtx.openjbd.protocol.JbdFrame
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.ArrayDeque

class BmsConnectionManagerTest {
    @Test
    fun firstPoll_enqueuesOfficialRatingsRequest() {
        val commandQueue = ArrayDeque<BmsConnectionManager.CommandRequest>()
        BmsConnectionManager.enqueuePollCycle(commandQueue, includeExtendedInfo = true)

        val ratings = commandQueue.single { it.kind == BmsConnectionManager.CommandKind.EXT_RATINGS }
        assertArrayEquals(
            byteArrayOf(
                0xDD.toByte(), 0xA5.toByte(), 0xFA.toByte(), 0x03, 0x00, 0x75, 0x04,
                0xFE.toByte(), 0x8A.toByte(), 0x77
            ),
            ratings.command
        )
    }

    @Test
    fun discardingOptionalReadsKeepsFactoryCloseAndRegularTelemetry() {
        val queue = ArrayDeque<BmsConnectionManager.CommandRequest>()
        BmsConnectionManager.enqueuePollCycle(queue, includeExtendedInfo = true)
        BmsConnectionManager.enqueuePollCycle(queue, includeExtendedInfo = false)
        repeat(4) { queue.removeFirst() } // Initial readings, factory open, and one optional read.

        BmsConnectionManager.discardOptionalReads(queue)

        assertEquals(
            listOf(
                BmsConnectionManager.CommandKind.CLOSE_FACTORY_MODE,
                BmsConnectionManager.CommandKind.BASIC_INFO,
                BmsConnectionManager.CommandKind.CELL_VOLTAGES
            ),
            queue.map { it.kind }
        )
    }

    @Test
    fun extendedRequest_acceptsOnlyItsOwnOffset() {
        val queue = ArrayDeque<BmsConnectionManager.CommandRequest>()
        BmsConnectionManager.enqueuePollCycle(queue, includeExtendedInfo = true)
        val address = queue.single { it.kind == BmsConnectionManager.CommandKind.EXT_BMS_ADDRESS }

        val ratings = JbdFrame.parse(byteArrayOf(
            0xDD.toByte(), 0xFA.toByte(), 0, 0x0B, 0, 0x75, 4,
            2, 0xCA.toByte(), 0, 0x3C, 0, 0x3C, 7, 0x5F, 0xFD.toByte(), 0xD2.toByte(), 0x77
        ))
        val addressResponse = JbdFrame.parse(byteArrayOf(
            0xDD.toByte(), 0xFA.toByte(), 0, 4, 0, 0xAA.toByte(), 1, 1, 0xFF.toByte(), 0x50, 0x77
        ))
        assertFalse(address.matches(ratings))
        assertTrue(address.matches(addressResponse))
    }
}
