package com.svet.source

import com.svet.config.CaptureConfig
import com.svet.engine.AmbilightEngine
import com.svet.enums.CaptureBackend
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ScreenSourceTest {

    @Test
    fun flagOverridesConfiguration() {
        assertEquals(CaptureBackend.ROBOT, CaptureBackend.resolve(arrayOf("0", "--capture=Robot"), "native"))
        assertEquals(CaptureBackend.NATIVE, CaptureBackend.resolve(emptyArray(), "native"))
        assertEquals(CaptureBackend.AUTO, CaptureBackend.resolve(emptyArray(), "unknown"))
        assertThrows(IllegalArgumentException::class.java) {
            CaptureBackend.resolve(arrayOf("--capture"), "auto")
        }
    }

    @Test
    fun autoPrefersNativeAndFallsBackToRobot() {
        val native = provider("native") { FakeSource("native") }
        val broken = provider("broken") { error("no permission") }

        assertEquals("native", open(CaptureBackend.AUTO, native).name)
        assertEquals("robot", open(CaptureBackend.AUTO, broken).name)
        assertEquals("robot", open(CaptureBackend.AUTO).name)
        assertEquals("robot", open(CaptureBackend.ROBOT, native).name)
    }

    @Test
    fun nativeDoesNotFallBackToRobot() {
        assertThrows(IllegalStateException::class.java) { open(CaptureBackend.NATIVE) }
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

        config.adaptTo(3840, 2160)

        assertEquals(100, config.captureRegionWidth)
        assertEquals(100, config.captureRegionHeight)
        assertEquals(400, config.bottomCutout)
        assertEquals(CaptureConfig.Position(position.x * 2, position.y * 2), config.positions[40])
    }

    private fun open(backend: CaptureBackend, vararg providers: ScreenSourceProvider): ScreenSource =
        ScreenSources.open(backend, providers = providers.asList()) { FakeSource("robot") }

    private fun provider(providerName: String, factory: () -> ScreenSource) = object : ScreenSourceProvider {
        override val name = providerName

        override fun isSupported() = true

        override fun create(frameWidth: Int, fps: Int) = factory()
    }

    private class FakeSource(override val name: String) : ScreenSource {
        override val width = 1
        override val height = 1

        override fun capture() = IntArray(1)
    }
}
