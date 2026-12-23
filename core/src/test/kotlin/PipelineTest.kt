import com.svet.config.CaptureConfig
import com.svet.engine.AmbilightEngine
import com.svet.pipeline.FrameBuffer
import com.svet.pipeline.PostProcessor
import com.svet.transport.AdaFrameEncoder
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PipelineTest {

    @Test
    fun frameBufferKeepsOnlyLatestFrame() {
        val buffer = FrameBuffer(1)
        assertNull(buffer.latest())

        for (value in 1..3) {
            buffer.backBuffer()[0] = value
            buffer.publish()
        }

        assertEquals(3, buffer.latest()!![0])
        assertEquals(3, buffer.latest()!![0])
    }

    @Test
    fun postProcessorIsNeutralByDefault() {
        val frame = intArrayOf(0x000000, 0x123456, 0xFFFFFF)

        assertArrayEquals(frame, PostProcessor(frame.size).process(frame))
    }

    @Test
    fun postProcessorSmoothsAndDims() {
        val smoothed = PostProcessor(1, smoothing = 0.5f).process(intArrayOf(0x640000))
        val dimmed = PostProcessor(1, brightness = 0.5).process(intArrayOf(0x006400))

        assertEquals(0x320000, smoothed[0])
        assertEquals(0x003200, dimmed[0])
    }

    @Test
    fun ambilightEngineAveragesRegions() {
        val config = CaptureConfig().apply {
            width = 4
            height = 2
            captureRegionWidth = 2
            captureRegionHeight = 2
            positions = mutableListOf(CaptureConfig.Position(0, 0), CaptureConfig.Position(2, 0))
        }
        val pixels = intArrayOf(
            0x100000, 0x300000, 0x00FF00, 0x00FF00,
            0x100000, 0x300000, 0x00FF00, 0x00FF00
        )
        val frame = IntArray(2)

        AmbilightEngine(config).process(pixels, frame)

        assertArrayEquals(intArrayOf(0x200000, 0x00FF00), frame)
    }

    @Test
    fun encoderBuildsAdaPacket() {
        val packet = AdaFrameEncoder(1).encode(intArrayOf(0x0A0B0C))

        assertArrayEquals(byteArrayOf(65, 100, 97, 0, 3, 0x56, 10, 11, 12), packet)
    }
}
