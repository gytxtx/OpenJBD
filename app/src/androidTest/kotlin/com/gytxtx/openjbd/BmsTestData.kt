package com.gytxtx.openjbd

import com.gytxtx.openjbd.protocol.JbdFrame
import com.gytxtx.openjbd.protocol.JbdParser

// Basic-info response with 88% SOC, cell 1 balancing, and one 25 °C probe.
internal fun sampleBmsBasicInfo() = JbdParser.parseBasicInfo(JbdFrame.parse(byteArrayOf(
    0xdd.toByte(), 0x03, 0x00, 0x19,
    0x14, 0x72, 0xfb.toByte(), 0x2e, 0x03, 0xe8.toByte(), 0x07, 0xd0.toByte(), 0, 42, 0x30, 0xac.toByte(),
    0, 1, 0, 0, 0, 0, 0x21, 88, 3, 4, 1, 0x0b, 0xa5.toByte(), 0xfa.toByte(), 0x3e, 0x77
)))
