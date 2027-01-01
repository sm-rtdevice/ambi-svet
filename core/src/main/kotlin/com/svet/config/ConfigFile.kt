package com.svet.config

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonMappingException
import com.fasterxml.jackson.databind.MapperFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonMapperBuilder
import io.github.oshai.kotlinlogging.KotlinLogging
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

private val log = KotlinLogging.logger {}

/**
 * Чтение, проверка и запись файла конфигурации.
 *
 * @property defaultPath файл конфигурации относительно рабочего каталога
 * @property maxLedsCount наибольшее количество светодиодов: длина данных кадра передаётся двумя байтами
 */
object ConfigFile {

    val defaultPath: Path = Paths.get("config", "svet-config.json")

    private const val MAX_LEDS_COUNT = 0xFFFF / 3

    private val mapper: ObjectMapper = jacksonMapperBuilder()
        .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
        .build()

    /**
     * @param path файл конфигурации
     * @return конфигурация из файла; если файла нет - значения по умолчанию
     * @throws ConfigException файл не читается или содержит недопустимые значения
     */
    fun load(path: Path = defaultPath): SvetConfig {
        if (!Files.exists(path)) {
            log.info { "Configuration file $path not found, using defaults" }
            return SvetConfig()
        }

        val config: SvetConfig? = try {
            mapper.readValue(path.toFile(), SvetConfig::class.java)
        } catch (ex: IOException) {
            throw ConfigException("Cannot read configuration $path: ${describe(ex)}", ex)
        }
        if (config == null) {
            throw ConfigException("Invalid configuration $path: a JSON object is expected")
        }

        val errors = validate(config)
        if (errors.isNotEmpty()) {
            throw ConfigException("Invalid configuration $path: ${errors.joinToString("; ")}")
        }
        log.info { "Configuration loaded from $path" }
        return config
    }

    /**
     * Создаёт файл со значениями по умолчанию, если его ещё нет. Существующий файл не изменяется и не проверяется.
     *
     * @param path файл конфигурации
     * @return true, если файл создан
     * @throws IOException файл не записан
     */
    fun createDefault(path: Path = defaultPath): Boolean {
        if (Files.exists(path)) return false
        save(SvetConfig(), path)
        return true
    }

    /**
     * Записывает конфигурацию, создавая каталог при необходимости.
     *
     * @param config конфигурация
     * @param path файл конфигурации
     * @throws IOException файл не записан
     */
    fun save(config: SvetConfig, path: Path = defaultPath) {
        path.parent?.let { Files.createDirectories(it) }
        mapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), config)
    }

    private fun describe(ex: IOException): String {
        if (ex !is JsonProcessingException) return ex.message ?: ex.javaClass.simpleName

        val field = (ex as? JsonMappingException)?.path
            ?.joinToString(".") { it.fieldName ?: it.index.toString() }
            .orEmpty()
        val place = ex.location?.let { "line ${it.lineNr}, column ${it.columnNr}" }
        return listOfNotNull(place, field.ifEmpty { null }, ex.originalMessage).joinToString(": ")
    }

    private fun validate(config: SvetConfig): List<String> {
        val errors = ArrayList<String>()

        fun check(valid: Boolean, message: () -> String) {
            if (!valid) errors.add(message())
        }

        with(config.connect) {
            check(port.isNotBlank()) { "connect.port must not be empty" }
            check(baudRate > 0) { "connect.baudRate must be positive: $baudRate" }
            check(controllerRebootTimeout >= 0) {
                "connect.controllerRebootTimeout must not be negative: $controllerRebootTimeout"
            }
        }

        with(config.strip) {
            val counts = listOf(topCount, leftCount, rightCount, bottomCountL, bottomCountR)
            check(counts.all { it in 0..MAX_LEDS_COUNT } && ledsCount in 1..MAX_LEDS_COUNT) {
                "strip: LED counts must not be negative, total must be 1..$MAX_LEDS_COUNT"
            }
        }

        with(config.capture) {
            check(frameWidth > 0) { "capture.frameWidth must be positive: $frameWidth" }
            check(edgeMargin >= 0) { "capture.edgeMargin must not be negative: $edgeMargin" }
            check(regionWidth == null || regionWidth > 0) { "capture.regionWidth must be positive: $regionWidth" }
            check(regionHeight == null || regionHeight > 0) { "capture.regionHeight must be positive: $regionHeight" }
            check(screenWidth == null || screenWidth > 0) { "capture.screenWidth must be positive: $screenWidth" }
            check(screenHeight == null || screenHeight > 0) { "capture.screenHeight must be positive: $screenHeight" }
            if (positions.isNotEmpty()) {
                check(screenWidth != null && screenHeight != null) {
                    "capture.positions require capture.screenWidth and capture.screenHeight"
                }
                check(positions.size == config.strip.ledsCount) {
                    "capture.positions count ${positions.size} differs from LEDs count ${config.strip.ledsCount}"
                }
            }
        }

        with(config.output) {
            check(fps == null || fps >= 0) { "output.fps must not be negative: $fps" }
            check(brightness in 0.0..1.0) { "output.brightness must be 0..1: $brightness" }
            check(gamma > 0 && gamma.isFinite()) { "output.gamma must be positive: $gamma" }
            check(smoothing > 0 && smoothing <= 1) { "output.smoothing must be greater than 0 and not above 1: $smoothing" }
        }

        with(config.audio) {
            check(sensitivityDb.isFinite()) { "audio.sensitivityDb must be a finite number: $sensitivityDb" }
            check(gateThresholdDb.isFinite()) { "audio.gateThresholdDb must be a finite number: $gateThresholdDb" }
            check(floorDb.isFinite() && ceilDb.isFinite() && floorDb < ceilDb) {
                "audio.floorDb must be below audio.ceilDb: $floorDb, $ceilDb"
            }
        }

        return errors
    }
}
