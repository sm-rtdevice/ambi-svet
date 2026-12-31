package com.svet.source

import com.svet.config.CaptureConfig
import com.svet.engine.AmbilightEngine
import com.svet.enums.CaptureMethod
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ScreenSourceTest {

    @Test
    fun flagOverridesConfiguration() {
        assertEquals(CaptureMethod.ROBOT, CaptureMethod.resolve(arrayOf("0", "--capture=Robot"), "native"))
        assertEquals(CaptureMethod.NATIVE, CaptureMethod.resolve(emptyArray(), "native"))
        assertEquals(CaptureMethod.AUTO, CaptureMethod.resolve(emptyArray(), "unknown"))
        assertThrows(IllegalArgumentException::class.java) {
            CaptureMethod.resolve(arrayOf("--capture"), "auto")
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
        val config = CaptureConfig().apply {
            width = 40
            height = 20
            captureRegionWidth = 20
            captureRegionHeight = 20
            positions = mutableListOf(CaptureConfig.Position(0, 0), CaptureConfig.Position(20, 0))
        }
        // кадр в 10 раз меньше экрана
        val pixels = intArrayOf(
            0x100000, 0x300000, 0x00FF00, 0x00FF00,
            0x100000, 0x300000, 0x00FF00, 0x00FF00
        )
        val frame = IntArray(2)

        AmbilightEngine(config, 4, 2).process(pixels, frame)

        assertArrayEquals(intArrayOf(0x200000, 0x00FF00), frame)
    }

    @Test
    fun adaptToScalesPositionsAndSizes() {
        val config = CaptureConfig.defaultConfig(1920, 1080)
        val position = config.positions[40].copy()
        val regionWidth = config.captureRegionWidth
        val regionHeight = config.captureRegionHeight

        config.adaptTo(3840, 2160)

        assertEquals(regionWidth * 2, config.captureRegionWidth)
        assertEquals(regionHeight * 2, config.captureRegionHeight)
        assertEquals(CaptureConfig.Position(position.x * 2, position.y * 2), config.positions[40])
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
