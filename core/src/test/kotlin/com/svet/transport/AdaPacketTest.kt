package com.svet.transport

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Test
import java.awt.Color

class AdaPacketTest {

    @Test
    fun solidColor() {
        assertArrayEquals(
            packet(0x00, 0x05, 0x50, 0x01, 0x80, 0x5C, 0x1E, 0x01),
            AdaPacket.setSolidColor(Color(128, 92, 30), save = true)
        )
    }

    @Test
    fun startupMode() {
        assertArrayEquals(packet(0x00, 0x02, 0x57, 0x02, 0x01), AdaPacket.setStartupMode(1))
    }

    @Test
    fun smoothMode() {
        assertArrayEquals(packet(0x00, 0x02, 0x57, 0x03, 0x01), AdaPacket.setSmoothMode(1))
        assertArrayEquals(packet(0x00, 0x02, 0x57, 0x03, 0x00), AdaPacket.setSmoothMode(0))
    }

    @Test
    fun identify() {
        assertArrayEquals(packet(0x00, 0x01, 0x54, 0x04), AdaPacket.identify())
    }

    private fun packet(vararg tail: Int): ByteArray {
        return "cmd".toByteArray() + ByteArray(tail.size) { tail[it].toByte() }
    }
}
