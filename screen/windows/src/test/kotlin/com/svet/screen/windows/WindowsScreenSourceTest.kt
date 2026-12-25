package com.svet.screen.windows

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class WindowsScreenSourceTest {

    private var time = 0L
    private var opened = 0
    private var closedSessions = 0
    private var lost = false
    private var unavailable = false

    @Test
    fun keepsLastFrameAndReopensAfterAccessLoss() {
        val source = WindowsScreenSource(::open) { time }
        assertEquals(1, source.capture()[0])

        lost = true
        unavailable = true
        assertEquals(1, source.capture()[0])
        assertEquals(1, closedSessions)

        // до конца паузы новых попыток нет
        lost = false
        unavailable = false
        assertEquals(1, source.capture()[0])
        assertEquals(1, opened)

        time += 1_000_000_000L
        assertEquals(2, source.capture()[0])
        assertEquals(2, opened)

        source.close()
        source.close()
        assertEquals(2, closedSessions)
        assertThrows(IllegalStateException::class.java) { source.capture() }
    }

    private fun open(timeout: Int): DesktopSession {
        check(!unavailable) { "no access" }
        val number = ++opened
        return object : DesktopSession {
            override val width = 1
            override val height = 1

            override fun grab(target: IntArray, targetWidth: Int, targetHeight: Int): Boolean {
                check(!lost) { "access lost" }
                target[0] = number
                return true
            }

            override fun close() {
                closedSessions++
            }
        }
    }
}
