package com.svet.screen.linux

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class LinuxScreenSourceTest {

    private var time = 0L
    private var started = 0
    private var closedSessions = 0
    private var lost = false
    private var failure: IllegalStateException? = null

    @Test
    fun keepsLastFrameAndReopensAfterLoss() {
        val source = source()
        assertEquals(1, source.capture()[0])

        lost = true
        assertEquals(1, source.capture()[0])
        assertEquals(1, closedSessions)

        // до конца паузы новых попыток нет
        lost = false
        source.capture()
        assertEquals(1, started)

        // неудачная попытка увеличивает паузу
        failure = IllegalStateException("locked")
        time += 2_000_000_000L
        source.capture()
        assertEquals(2, closedSessions)
        failure = null
        time += 2_000_000_000L
        source.capture()
        assertEquals(1, started)

        time += 2_000_000_000L
        source.capture()
        assertEquals(2, source.capture()[0])

        source.close()
        source.close()
        assertEquals(3, closedSessions)
        assertThrows(IllegalStateException::class.java) { source.capture() }
    }

    @Test
    fun stopsReopeningAfterUserCancel() {
        val source = source()
        source.capture()
        lost = true
        source.capture()
        lost = false
        failure = CaptureCancelledException("cancelled")
        time += 2_000_000_000L
        source.capture()

        failure = null
        time += 60_000_000_000L
        assertEquals(1, source.capture()[0])
        assertEquals(1, started)
    }

    @Test
    fun closesSessionWhenFirstStartFails() {
        failure = CaptureCancelledException("cancelled")
        assertThrows(CaptureCancelledException::class.java) { source() }
        assertEquals(1, closedSessions)
    }

    private fun source() = LinuxScreenSource(::session, 1, { time }) { it() }

    private fun session(): CaptureSession = object : CaptureSession {
        override val width = 1
        override val height = 1
        private var number = 0

        override fun start(frameWidth: Int, frameHeight: Int, timeoutMillis: Int) {
            failure?.let { throw it }
            number = ++started
        }

        override fun grab(target: IntArray): Boolean {
            check(!lost) { "lost" }
            target[0] = number
            return true
        }

        override fun cancel() = Unit

        override fun close() {
            closedSessions++
        }
    }
}
