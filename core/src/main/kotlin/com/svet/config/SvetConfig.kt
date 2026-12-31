package com.svet.config

import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.Toolkit
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths

private val log = KotlinLogging.logger {}

/**
 * Конфигурация приложения.
 **/
object SvetConfig {

    private const val CONFIG_DIRECTORY = "config"
    private const val CONNECT_CONFIG_FILE_NAME = "connect-config.json"
    private const val CAPTURE_CONFIG_FILE_NAME = "capture-config.json"
    private const val SCREEN_CAST_TOKEN_FILE_NAME = "screencast-token"
    private const val LAST_PORT_FILE_NAME = "last-port"

    fun connectConfig(): ConnectConfig {
        log.debug { "Loading connect configuration..." }
        val config = ConfigHelper.load(
            resolveConfigFileName(CONNECT_CONFIG_FILE_NAME),
            ConnectConfig::class.java
        ) ?: ConnectConfig()

        if (config.baudRate <= 0) {
            log.warn { "Invalid baudRate ${config.baudRate}, using ${ConnectConfig.DEFAULT_BAUD_RATE}" }
            config.baudRate = ConnectConfig.DEFAULT_BAUD_RATE
        }
        config.fps?.let {
            if (it <= 0) {
                log.warn { "Invalid fps $it, ignored" }
                config.fps = null
            }
        }

        log.debug { "Loading connect configuration done" }
        return config
    }

    fun connectConfig(config: ConnectConfig) {
        Files.createDirectories(Paths.get(CONFIG_DIRECTORY))
        ConfigHelper.save(resolveConfigFileName(CONNECT_CONFIG_FILE_NAME), config)
    }

    fun captureConfig(): CaptureConfig {
        log.debug { "Loading capture configuration..." }
        val screenSize = Toolkit.getDefaultToolkit().screenSize
        val config = ConfigHelper.load(
            resolveConfigFileName(CAPTURE_CONFIG_FILE_NAME),
            CaptureConfig::class.java
        ) ?: CaptureConfig()

        // заданные вручную области масштабируются, отсутствующие рассчитываются
        if (config.positions.isEmpty()) {
            config.buildPositions(screenSize.width, screenSize.height)
        } else {
            config.adaptTo(screenSize.width, screenSize.height)
        }

        log.debug { "Loading capture configuration done" }
        return config
    }

    fun captureConfig(config: CaptureConfig) {
        Files.createDirectories(Paths.get(CONFIG_DIRECTORY))
        ConfigHelper.save(resolveConfigFileName(CAPTURE_CONFIG_FILE_NAME), config)
    }

    /** Токен восстановления доступа к экрану (Linux, Wayland); пустая строка, если его нет. */
    fun screenCastToken(): String {
        val file = Paths.get(CONFIG_DIRECTORY, SCREEN_CAST_TOKEN_FILE_NAME)
        return try {
            if (Files.exists(file)) Files.readString(file).trim() else ""
        } catch (ex: IOException) {
            log.warn(ex) { "Error during loading screen cast token" }
            ""
        }
    }

    /** Сохраняет новый токен восстановления доступа к экрану. */
    fun screenCastToken(token: String) {
        try {
            Files.createDirectories(Paths.get(CONFIG_DIRECTORY))
            Files.writeString(Paths.get(CONFIG_DIRECTORY, SCREEN_CAST_TOKEN_FILE_NAME), token)
        } catch (ex: IOException) {
            log.error(ex) { "Error during saving screen cast token" }
        }
    }

    /** Порт, на котором контроллер был найден в прошлый раз; пустая строка, если его нет. */
    fun lastPort(): String {
        val file = Paths.get(CONFIG_DIRECTORY, LAST_PORT_FILE_NAME)
        return try {
            if (Files.exists(file)) Files.readString(file).trim() else ""
        } catch (ex: IOException) {
            log.warn(ex) { "Error during loading last port" }
            ""
        }
    }

    /** Запоминает порт найденного контроллера. */
    fun lastPort(port: String) {
        try {
            Files.createDirectories(Paths.get(CONFIG_DIRECTORY))
            Files.writeString(Paths.get(CONFIG_DIRECTORY, LAST_PORT_FILE_NAME), port)
        } catch (ex: IOException) {
            log.warn(ex) { "Error during saving last port" }
        }
    }

    private fun resolveConfigFileName(fileName: String): String {
        return Paths.get(CONFIG_DIRECTORY, fileName).toString()
    }

}
