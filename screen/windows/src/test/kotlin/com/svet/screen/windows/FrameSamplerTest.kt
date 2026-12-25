package com.svet.screen.windows

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FrameSamplerTest {

    // поверхность 3x2:
    // 1 2 3
    // 4 5 6
    private val surface = intArrayOf(1, 2, 3, 4, 5, 6)

    @Test
    fun mipLevelKeepsAtLeastRequestedWidth() {
        assertEquals(2, FrameSampler.mipLevel(1920, 384))
        assertEquals(2, FrameSampler.mipLevel(2560, 384))
        assertEquals(3, FrameSampler.mipLevel(3840, 384))
        assertEquals(0, FrameSampler.mipLevel(320, 384))
    }

    @Test
    fun rotatesSurfaceToScreenOrientation() {
        assertArrayEquals(surface, sample(1, 3, 2))
        assertArrayEquals(intArrayOf(4, 1, 5, 2, 6, 3), sample(FrameSampler.ROTATE_90, 2, 3))
        assertArrayEquals(intArrayOf(6, 5, 4, 3, 2, 1), sample(FrameSampler.ROTATE_180, 3, 2))
        assertArrayEquals(intArrayOf(3, 6, 2, 5, 1, 4), sample(FrameSampler.ROTATE_270, 2, 3))
    }

    @Test
    fun resizesByNearestPixel() {
        assertArrayEquals(
            intArrayOf(1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6),
            sample(1, 6, 2)
        )
    }

    private fun sample(rotation: Int, width: Int, height: Int): IntArray {
        val target = IntArray(width * height)
        FrameSampler.sample(surface, 3, 2, rotation, target, width, height)
        return target
    }
}
