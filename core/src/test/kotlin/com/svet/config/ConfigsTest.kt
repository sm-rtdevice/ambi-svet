package com.svet.config

import com.svet.enums.CaptureMethod
import com.svet.enums.OutputDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ConfigsTest {

    @Test
    fun missingFileGivesDefaults(@TempDir directory: Path) {
        val config = ConfigFile.load(directory.resolve("svet-config.json"))

        assertEquals(SvetConfig(), config)
        assertEquals(94, config.strip.ledsCount)
        assertTrue(config.connect.usesAutoPort())
    }

    @Test
    fun partialFileKeepsDefaults(@TempDir directory: Path) {
        val config = load(directory, """{"connect":{"port":"COM3"},"output":{"fps":45}}""")

        assertEquals("COM3", config.connect.port)
        assertEquals(115_200, config.connect.baudRate)
        assertEquals(45, config.output.requestedFps)
        assertEquals(StripConfig(), config.strip)
    }

    @Test
    fun savedConfigIsReadBack(@TempDir directory: Path) {
        val file = directory.resolve("config").resolve("svet-config.json")
        val config = SvetConfig(
            strip = StripConfig(topCount = 2, leftCount = 0, rightCount = 0, bottomCountL = 0, bottomCountR = 0),
            capture = CaptureConfig(
                screenWidth = 100,
                screenHeight = 50,
                positions = listOf(CaptureConfig.Position(0, 0), CaptureConfig.Position(50, 0))
            )
        )

        ConfigFile.save(config, file)

        assertEquals(config, ConfigFile.load(file))
    }

    @Test
    fun defaultFileIsCreatedOnce(@TempDir directory: Path) {
        val file = directory.resolve("config").resolve("svet-config.json")

        assertTrue(ConfigFile.createDefault(file))
        assertEquals(SvetConfig(), ConfigFile.load(file))

        Files.writeString(file, "{")

        assertFalse(ConfigFile.createDefault(file))
        assertEquals("{", Files.readString(file))
    }

    @Test
    fun enumsIgnoreCase(@TempDir directory: Path) {
        val config = load(
            directory,
            """{"capture":{"method":"Robot"},"strip":{"outputDirection":"counterclockwise"}}"""
        )

        assertEquals(CaptureMethod.ROBOT, config.capture.method)
        assertEquals(OutputDirection.COUNTERCLOCKWISE, config.strip.outputDirection)
    }

    @Test
    fun outputSettingsAreRead(@TempDir directory: Path) {
        val output = load(directory, """{"output":{"brightness":0.5,"gamma":2.2,"smoothing":0.3}}""").output

        assertEquals(OutputConfig(brightness = 0.5, gamma = 2.2, smoothing = 0.3), output)
    }

    @Test
    fun audioSettingsAreRead(@TempDir directory: Path) {
        val file = load(
            directory,
            """{"audio":{"sensitivityDb":6,"floorDb":-70,"ceilDb":-30,"gateThresholdDb":-55}}"""
        )

        assertEquals(AudioConfig(6.0, -70.0, -30.0, -55.0), file.audio)
        assertEquals(6.0, file.withArguments().audio.sensitivityDb)
        assertEquals(0.0, file.withArguments(sensitivityDb = 0.0).audio.sensitivityDb)
    }

    @Test
    fun argumentsOverrideFile(@TempDir directory: Path) {
        val file = load(directory, """{"connect":{"port":"COM3"},"output":{"fps":45}}""")

        assertEquals(file, file.withArguments())

        val config = file.withArguments(port = "auto", fps = 0, captureMethod = CaptureMethod.ROBOT)

        assertTrue(config.connect.usesAutoPort())
        assertNull(config.output.requestedFps)
        assertEquals(CaptureMethod.ROBOT, config.capture.method)
    }

    @Test
    fun zeroFpsMeansNotSet(@TempDir directory: Path) {
        assertNull(load(directory, """{"output":{"fps":0}}""").output.requestedFps)
    }

    @Test
    fun brokenFilesAreRejected(@TempDir directory: Path) {
        val broken = listOf(
            "",
            "null",
            "{",
            """{} {}""",
            """{"connect":{"portNumber":"COM3"}}""",
            """{"connect":{"baudRate":0}}""",
            """{"connect":{"baudRate":null}}""",
            """{"connect":null}""",
            """{"output":{"fps":-1}}""",
            """{"output":{"fps":30.5}}""",
            """{"output":{"brightness":1.5}}""",
            """{"output":{"brightness":null}}""",
            """{"output":{"gamma":0}}""",
            """{"output":{"smoothing":0}}""",
            """{"audio":{"floorDb":-25,"ceilDb":-60}}""",
            """{"audio":{"ceilDb":-60}}""",
            """{"audio":{"sensitivityDb":1e999}}""",
            """{"audio":{"gateThresholdDb":null}}""",
            """{"capture":{"method":"fast"}}""",
            """{"strip":{"topCount":-1}}""",
            """{"capture":{"positions":[{"x":0,"y":0}]}}""",
            """{"capture":{"screenWidth":100,"screenHeight":50,"positions":[{"x":0}]}}"""
        )

        for (json in broken) {
            assertThrows(ConfigException::class.java, { load(directory, json) }, "accepted: $json")
        }
    }

    private fun load(directory: Path, json: String): SvetConfig {
        val file = directory.resolve("svet-config.json")
        Files.writeString(file, json)
        return ConfigFile.load(file)
    }

}
