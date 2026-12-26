package com.svet.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EqualizerTest {

    private val rows = 9
    private val visualizer = EqualizerVisualizer(rows)
    private val levels = FloatArray(AudioAnalyzer.bands.size)
    private val frame = IntArray(levels.size * rows)

    @Test
    fun fullColumnGoesFromGreenToRed() {
        levels[0] = 1f

        visualizer.render(levels, frame)

        assertEquals(0x00FF00, frame[0])
        assertEquals(0xFF0000, frame[rows - 1])
        assertEquals(rows, frame.count { it != 0 })
    }

    @Test
    fun columnHeightFollowsLevelFromBottom() {
        levels[levels.size - 1] = 0.5f

        visualizer.render(levels, frame)

        val offset = (levels.size - 1) * rows
        for (i in frame.indices) {
            assertEquals(i in offset until offset + 5, frame[i] != 0)
        }
    }

    @Test
    fun silenceClearsPreviousFrame() {
        frame.fill(0xFFFFFF)

        visualizer.render(levels, frame)

        assertEquals(0, frame.count { it != 0 })
    }
}
