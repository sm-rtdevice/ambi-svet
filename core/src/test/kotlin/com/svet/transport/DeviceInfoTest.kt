package com.svet.transport

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DeviceInfoTest {

    @Test
    fun nanoReply() {
        val expected = DeviceInfo("NANO", "2.0", 94, smoothMode = null, startupMode = false, maxFps = 30, id = "0")

        assertEquals(expected, DeviceInfo.parse(NANO_REPLY))
    }

    @Test
    fun esp32Reply() {
        val line = "AMBISVET;board=ESP32-C3;fw=2.0;leds=94;smooth=1;startup=1;maxfps=60;id=0000A1B2C3D4"
        val expected = DeviceInfo("ESP32-C3", "2.0", 94, smoothMode = true, startupMode = true, maxFps = 60,
            id = "0000A1B2C3D4")

        assertEquals(expected, DeviceInfo.parse(line))
    }

    @Test
    fun replyIsFoundAfterGreetingAndGarbage() {
        val received = "Ada\n\u0000?x$NANO_REPLY\r\n"

        assertEquals("NANO", DeviceInfo.find(received)?.board)
    }

    @Test
    fun incompleteLineIsIgnored() {
        assertNull(DeviceInfo.find("Ada\n$NANO_REPLY"))
    }

    @Test
    fun otherAndBrokenLinesAreRejected() {
        assertNull(DeviceInfo.parse("Ada"))
        assertNull(DeviceInfo.parse("AMBISVET;board=NANO;fw=2.0"))
        assertNull(DeviceInfo.parse(NANO_REPLY.replace("leds=94", "leds=x")))
    }

    private companion object {
        const val NANO_REPLY = "AMBISVET;board=NANO;fw=2.0;leds=94;smooth=-1;startup=0;maxfps=30;id=0"
    }
}
