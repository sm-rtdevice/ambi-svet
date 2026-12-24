package com.svet.transport

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UtilsTest {

    @Test
    fun lengthIsSplitIntoBytes() {
        assertEquals(0x01.toByte(), Utils.getHi(0x011A))
        assertEquals(0x1A.toByte(), Utils.getLo(0x011A))
    }

    @Test
    fun checksumIsXorOfLengthBytesAndSalt() {
        assertEquals(0x55.toByte(), Utils.getChk(0, 0))
        // 282 байта: 94 светодиода по 3 байта
        assertEquals(Triple(0x01.toByte(), 0x1A.toByte(), 0x4E.toByte()), Utils.hiLoChk(282))
    }
}
