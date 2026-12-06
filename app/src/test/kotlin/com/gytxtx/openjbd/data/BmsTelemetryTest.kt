package com.gytxtx.openjbd.data

import com.gytxtx.openjbd.protocol.JbdCellVoltages
import com.gytxtx.openjbd.protocol.JbdCommands
import com.gytxtx.openjbd.protocol.JbdFrame
import com.gytxtx.openjbd.protocol.JbdFrameTest
import com.gytxtx.openjbd.protocol.JbdParser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BmsTelemetryTest {
    @Test
    fun successfulReadsClearOnlyTheirOwnStaleFlag() {
        val basic = JbdParser.parseBasicInfo(
            JbdFrame.parse(JbdFrameTest.responseFrame(JbdCommands.CMD_BASIC_INFO, 0, ByteArray(23)))
        )
        val cells = JbdCellVoltages(listOf(3.3f))
        val live = BmsUiState.withConnectionState(ConnectionState.READING, true, null, null, null, basic, cells)

        val stale = live.withStaleBasicInfo().withStaleCellVoltages()
        assertSame(basic, stale.basicInfo)
        assertSame(cells, stale.cellVoltages)

        val refreshedCells = stale.withCellVoltages(cells, null)
        assertTrue(refreshedCells.basicInfoStale)
        assertFalse(refreshedCells.cellVoltagesStale)

        val refreshedBasic = stale.withBasicInfo(basic, null)
        assertFalse(refreshedBasic.basicInfoStale)
        assertTrue(refreshedBasic.cellVoltagesStale)
    }
}
