package com.svet.source

import com.svet.config.CaptureConfig.Position
import com.svet.engine.AmbilightEngine
import com.svet.enums.CaptureMethod
import com.svet.layout.CaptureLayout
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ScreenSourceTest {

    @Test
    fun flagOverridesConfiguration() {
        assertEquals(CaptureMethod.ROBOT, CaptureMethod.resolve(arrayOf("0", "--capture=Robot"), CaptureMethod.NATIVE))
        assertEquals(CaptureMethod.NATIVE, CaptureMethod.resolve(emptyArray(), CaptureMethod.NATIVE))
        assertThrows(IllegalArgumentException::class.java) {
            CaptureMethod.resolve(arrayOf("--capture"), CaptureMethod.AUTO)
        }
    }

    @Test
    fun autoPrefersNativeAndFallsBackToRobot() {
        val native = provider("native") { FakeSource("native") }
        val broken = provider("broken") { error("no permission") }

        assertEquals("native", open(CaptureMethod.AUTO, native).name)
        assertEquals("robot", open(CaptureMethod.AUTO, broken).name)
        assertEquals("robot", open(CaptureMethod.AUTO).name)
        assertEquals("robot", open(CaptureMethod.ROBOT, native).name)
    }

    @Test
    fun nativeDoesNotFallBackToRobot() {
        assertThrows(IllegalStateException::class.java) { open(CaptureMethod.NATIVE) }
    }

    @Test
    fun engineScalesRegionsToFrame() {
        val layout = CaptureLayout(40, 20, 20, 20, listOf(Position(0, 0), Position(20, 0)))
        // кадр в 10 раз меньше экрана
        val pixels = intArrayOf(
            0x100000, 0x300000, 0x00FF00, 0x00FF00,
            0x100000, 0x300000, 0x00FF00, 0x00FF00
        )
        val frame = IntArray(2)

        AmbilightEngine(layout, 4, 2).process(pixels, frame)

        assertArrayEquals(intArrayOf(0x200000, 0x00FF00), frame)
    }

    private fun open(method: CaptureMethod, vararg providers: ScreenSourceProvider): ScreenSource =
        ScreenSources.open(method, providers = providers.asList()) { FakeSource("robot") }

    private fun provider(providerName: String, factory: () -> ScreenSource) = object : ScreenSourceProvider {
        override val name = providerName

        override fun isSupported() = true

        override fun create(frameWidth: Int, fps: Int) = factory()
    }

    private class FakeSource(override val name: String) : ScreenSource {
        override val width = 1
        override val height = 1
        override val frameNumber = 0L

        override fun capture() = IntArray(1)
    }
}
