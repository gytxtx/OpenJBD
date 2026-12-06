package com.gytxtx.openjbd

import org.junit.Assert.assertArrayEquals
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
}
