package com.svet.transport

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PortSearchTest {

    @Test
    fun baudRateOrderDependsOnBridge() {
        val ports = listOf(
            PortInfo("COM3", 0x1A86, 0x7523, "USB"),
            PortInfo("COM4", 0x1A86, 0x55D3, "USB"),
            PortInfo("COM5", 0x0403, 0x6001, "USB")
        )

        assertEquals(
            listOf(
                PortCandidate("COM3", listOf(115_200, 460_800)),
                PortCandidate("COM4", listOf(460_800, 115_200)),
                PortCandidate("COM5", listOf(115_200, 460_800))
            ),
            PortSearch.candidates(ports, "")
        )
    }

    @Test
    fun foreignPortsAreSkipped() {
        val ports = listOf(
            PortInfo("COM1", -1, -1, "Communications Port"),
            PortInfo("COM2", 0x10C4, 0xEA60, "CP2102")
        )

        assertEquals(emptyList<PortCandidate>(), PortSearch.candidates(ports, "COM1"))
    }

    @Test
    fun bridgeIsRecognizedByDescription() {
        val ports = listOf(PortInfo("COM9", -1, -1, "USB-SERIAL CH340 (COM9)"))

        assertEquals(listOf("COM9"), PortSearch.candidates(ports, "").map { it.path })
    }

    @Test
    fun lastPortIsFirst() {
        val ports = listOf(
            PortInfo("/dev/ttyUSB0", 0x1A86, 0x7523, "USB Serial"),
            PortInfo("/dev/ttyUSB1", 0x1A86, 0x7523, "USB Serial")
        )

        assertEquals(
            listOf("/dev/ttyUSB1", "/dev/ttyUSB0"),
            PortSearch.candidates(ports, "/dev/ttyUSB1").map { it.path }
        )
    }

    @Test
    fun macOsDeviceIsCheckedOnce() {
        val ports = listOf(
            PortInfo("/dev/tty.usbserial-10", 0x1A86, 0x7523, "USB Serial"),
            PortInfo("/dev/cu.usbserial-10", 0x1A86, 0x7523, "USB Serial")
        )

        assertEquals(listOf("/dev/cu.usbserial-10"), PortSearch.candidates(ports, "").map { it.path })
    }
}
