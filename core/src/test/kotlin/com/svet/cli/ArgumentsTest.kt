package com.svet.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ArgumentsTest {

    @Test
    fun defaultCommandIsAdded() {
        assertEquals(listOf("capture"), withDefaultCommand(emptyArray(), "capture"))
        assertEquals(listOf("capture", "--fps=30"), withDefaultCommand(arrayOf("--fps=30"), "capture"))
    }

    @Test
    fun commandAndHelpAreKept() {
        assertEquals(listOf("music", "--fps", "30"), withDefaultCommand(arrayOf("music", "--fps", "30"), "capture"))
        assertEquals(listOf("--help"), withDefaultCommand(arrayOf("--help"), "capture"))
    }

}
