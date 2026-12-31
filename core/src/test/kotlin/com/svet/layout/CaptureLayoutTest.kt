package com.svet.layout

import com.svet.config.CaptureConfig
import com.svet.config.CaptureConfig.Position
import com.svet.config.StripConfig
import com.svet.enums.OutputDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CaptureLayoutTest {

    @Test
    fun positionsAreBuiltByLedCounts() {
        val strip = StripConfig(topCount = 10, leftCount = 5, rightCount = 5, bottomCountL = 3, bottomCountR = 3)

        val layout = CaptureLayout.create(strip, CaptureConfig(), 1920, 1080)

        assertEquals(26, layout.positions.size)
    }

    @Test
    fun counterClockwiseDirectionReversesPositions() {
        val clockwise = CaptureLayout.create(StripConfig(), CaptureConfig(), 1920, 1080)
        val strip = StripConfig(outputDirection = OutputDirection.COUNTERCLOCKWISE)

        val layout = CaptureLayout.create(strip, CaptureConfig(), 1920, 1080)

        assertEquals(clockwise.positions.reversed(), layout.positions)
    }

    @Test
    fun manualPositionsAreScaledToScreen() {
        val strip = StripConfig(topCount = 2, leftCount = 0, rightCount = 0, bottomCountL = 0, bottomCountR = 0)
        val capture = CaptureConfig(
            regionWidth = 50,
            regionHeight = 40,
            screenWidth = 1920,
            screenHeight = 1080,
            positions = listOf(Position(0, 0), Position(800, 500))
        )

        val layout = CaptureLayout.create(strip, capture, 3840, 2160)

        assertEquals(100, layout.regionWidth)
        assertEquals(80, layout.regionHeight)
        assertEquals(listOf(Position(0, 0), Position(1600, 1000)), layout.positions)
    }

}
