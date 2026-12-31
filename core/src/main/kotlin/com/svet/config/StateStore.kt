package com.svet.config

import io.github.oshai.kotlinlogging.KotlinLogging
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

private val log = KotlinLogging.logger {}

/**
 * Состояние, которое программа сохраняет между запусками. Это не настройки: файлы пишет сама программа.
 *
 * @property directory каталог файлов состояния относительно рабочего каталога
 */
object StateStore {

    private val directory: Path = Paths.get("config")
    private const val SCREEN_CAST_TOKEN_FILE_NAME = "screencast-token"
    private const val LAST_PORT_FILE_NAME = "last-port"

    /** Токен восстановления доступа к экрану (Linux, Wayland); пустая строка, если его нет. */
    fun screenCastToken(): String = read(SCREEN_CAST_TOKEN_FILE_NAME)

    /** Сохраняет новый токен восстановления доступа к экрану. */
    fun screenCastToken(token: String) = write(SCREEN_CAST_TOKEN_FILE_NAME, token)

    /** Порт, на котором контроллер был найден в прошлый раз; пустая строка, если его нет. */
    fun lastPort(): String = read(LAST_PORT_FILE_NAME)

    /** Запоминает порт найденного контроллера. */
    fun lastPort(port: String) = write(LAST_PORT_FILE_NAME, port)

    private fun read(fileName: String): String {
        val file = directory.resolve(fileName)
        return try {
            if (Files.exists(file)) Files.readString(file).trim() else ""
        } catch (ex: IOException) {
            log.warn(ex) { "Error during loading $file" }
            ""
        }
    }

    private fun write(fileName: String, value: String) {
        val file = directory.resolve(fileName)
        try {
            Files.createDirectories(directory)
            Files.writeString(file, value)
        } catch (ex: IOException) {
            log.warn(ex) { "Error during saving $file" }
        }
    }
}
