package com.gytxtx.openjbd

import com.gytxtx.openjbd.protocol.JbdBasicInfo
import com.gytxtx.openjbd.protocol.JbdCommands
import com.gytxtx.openjbd.protocol.JbdFrame
import com.gytxtx.openjbd.protocol.JbdParser

// Basic-info response with 88% SOC, cell 1 balancing, and one 25 °C probe.
internal fun sampleBmsBasicInfo(protectionState: Int = 0): JbdBasicInfo {
    val payload = byteArrayOf(
        0x14, 0x72, 0xfb.toByte(), 0x2e, 0x03, 0xe8.toByte(), 0x07, 0xd0.toByte(), 0, 42, 0x30, 0xac.toByte(),
        0, 1, 0, 0, (protectionState ushr 8).toByte(), protectionState.toByte(), 0x21, 88, 3, 4, 1, 0x0b, 0xa5.toByte()
    )
    val checksum = JbdCommands.checksum(0, payload.size, payload)
    val frame = byteArrayOf(0xdd.toByte(), 0x03, 0, payload.size.toByte()) + payload +
        byteArrayOf((checksum ushr 8).toByte(), checksum.toByte(), 0x77)
    return JbdParser.parseBasicInfo(JbdFrame.parse(frame))
}
