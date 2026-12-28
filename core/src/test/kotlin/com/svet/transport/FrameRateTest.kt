package com.svet.transport

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FrameRateTest {

    @Test
    fun portLimitDependsOnSpeedAndFrameSize() {
        assertEquals(40, FrameRate.portLimit(115_200, 94))
        assertEquals(160, FrameRate.portLimit(460_800, 94))
        assertEquals(1, FrameRate.portLimit(115_200, 10_000))
    }

    @Test
    fun controllerLimitIsUsedWhenFpsIsNotSet() {
        assertEquals(60, FrameRate.resolve(null, 60, 160))
    }

    @Test
    fun configuredFpsBelowControllerLimitIsUsed() {
        assertEquals(45, FrameRate.resolve(45, 60, 160))
    }

    @Test
    fun configuredFpsIsCappedByController() {
        assertEquals(30, FrameRate.resolve(60, 30, 40))
    }

    @Test
    fun configuredFpsIsUsedWhenControllerIsSilent() {
        assertEquals(35, FrameRate.resolve(35, null, 40))
        assertEquals(40, FrameRate.resolve(60, null, 40))
    }

    @Test
    fun defaultFpsIsUsedWhenNothingIsKnown() {
        assertEquals(30, FrameRate.resolve(null, null, 40))
        assertEquals(12, FrameRate.resolve(null, null, 12))
    }
}
