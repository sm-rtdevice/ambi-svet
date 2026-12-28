package com.svet.config

import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ConfigsTest {

    @Test
    fun loadConfigTest() {
        Assertions.assertNotNull(SvetConfig.captureConfig())
        Assertions.assertNotNull(SvetConfig.connectConfig())
    }

    @Test
    fun loadByDefaultTest() {
        val config = ConfigHelper.load("config/capture-config.json", CaptureConfig::class.java)

        Assertions.assertNull(config)
    }

    @Test
    fun portIsSearchedByDefault() {
        Assertions.assertTrue(ConnectConfig().usesAutoPort())
    }

    @Test
    fun autoPortSurvivesSaving(@TempDir directory: Path) {
        val file = directory.resolve("connect-config.json").toString()
        ConfigHelper.save(file, ConnectConfig().apply { portNumber = "AUTO" })

        val config = requireNotNull(ConfigHelper.load(file, ConnectConfig::class.java))

        Assertions.assertTrue(config.usesAutoPort())
    }

    @Test
    fun oldConnectConfigGetsDefaultSpeed(@TempDir directory: Path) {
        val file = directory.resolve("connect-config.json")
        Files.writeString(file, """{"portNumber":"COM3","detectPorts":false,"arduinoRebootTimeout":1500}""")

        val config = requireNotNull(ConfigHelper.load(file.toString(), ConnectConfig::class.java))

        Assertions.assertEquals("COM3", config.portNumber)
        Assertions.assertEquals(115_200, config.baudRate)
        Assertions.assertNull(config.fps)
    }

    @Test
    fun fpsIsReadFromConnectConfig(@TempDir directory: Path) {
        val file = directory.resolve("connect-config.json")
        Files.writeString(file, """{"fps":45}""")

        val config = requireNotNull(ConfigHelper.load(file.toString(), ConnectConfig::class.java))

        Assertions.assertEquals(45, config.fps)
    }

}
