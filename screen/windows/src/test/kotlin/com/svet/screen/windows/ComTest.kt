package com.svet.screen.windows

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Test
import java.lang.foreign.Arena
import java.lang.foreign.ValueLayout.JAVA_BYTE

class ComTest {

    @Test
    fun guidHasWindowsMemoryLayout() {
        Arena.ofConfined().use { arena ->
            val guid = Com.guid("770aae78-f26f-4dba-a829-253c83d1b387", arena)
            val expected = intArrayOf(
                0x78, 0xAE, 0x0A, 0x77, 0x6F, 0xF2, 0xBA, 0x4D, 0xA8, 0x29, 0x25, 0x3C, 0x83, 0xD1, 0xB3, 0x87
            )
            assertArrayEquals(expected, IntArray(16) { guid.get(JAVA_BYTE, it.toLong()).toInt() and 0xFF })
        }
    }
}
