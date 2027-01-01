package com.svet.program

import com.svet.config.SvetConfig
import com.svet.engine.BlinkGenerator
import com.svet.engine.ColorMusicGenerator
import com.svet.engine.FrameGenerator
import com.svet.engine.GradientGenerator
import com.svet.engine.RandomColorGenerator
import com.svet.engine.ScreenAmbilightGenerator
import com.svet.engine.TestLedsGenerator
import com.svet.enums.ExitStatus
import com.svet.layout.CaptureLayout
import com.svet.pipeline.OutputPipeline
import com.svet.pipeline.PostProcessor
import com.svet.source.AudioCapturer
import com.svet.source.ScreenSource
import com.svet.source.ScreenSources
import com.svet.transport.AdaPacket
import com.svet.transport.SerialLedTransport
import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.Color
import java.awt.Toolkit
import kotlin.system.exitProcess

private val log = KotlinLogging.logger {}

/**
 * Режимы программы и управление их жизненным циклом. Аргументы запуска разбирают команды пакета `com.svet.cli`.
 *
 * @param config конфигурация с наложенными аргументами запуска
 */
class Svet(private val config: SvetConfig) {

    private val ledsCount = config.strip.ledsCount

    /** Подсветка по содержимому экрана. */
    fun captureScreen() {
        // ошибки раскладки видны до подключения к контроллеру
        val layout = captureLayout()
        runPipeline(ledsCount) { fps ->
            ScreenAmbilightGenerator(openScreenSource(fps), layout)
        }
    }

    /**
     * Цветомузыка с микрофона.
     *
     * @param sensitivityDb поправка чувствительности, дБ
     */
    fun music(sensitivityDb: Double) = runPipeline(ledsCount) {
        ColorMusicGenerator(AudioCapturer().apply { open() }, ledsCount, sensitivityDb)
    }

    /** Случайные цвета минимальной яркости. */
    fun random() = runPipeline(ledsCount) { RandomColorGenerator() }

    /** Мерцание. */
    fun blink() = runPipeline(ledsCount) { BlinkGenerator() }

    /** Градиент. */
    fun gradient() = runPipeline(ledsCount) { GradientGenerator() }

    /**
     * Проверка ленты зелёным.
     *
     * @param count количество светодиодов
     */
    fun testLeds(count: Int) = runPipeline(count) { TestLedsGenerator() }

    /**
     * Сплошной цвет подсветки.
     *
     * @param red красный, 0..255
     * @param green зелёный, 0..255
     * @param blue синий, 0..255
     * @param save запомнить цвет в контроллере
     */
    fun solidColor(red: Int, green: Int, blue: Int, save: Boolean) {
        // служебные команды идут мимо конвейера, лента после выхода не гасится
        val sent = openTransport(ledsCount).use {
            it.sendCommand(AdaPacket.setSolidColor(Color(red, green, blue), save))
        }
        if (sent) log.info { "Set solid color is done" }
    }

    /**
     * Показ запомненного цвета при включении контроллера.
     *
     * @param on включить
     */
    fun startupMode(on: Boolean) {
        val state = if (on) 1 else 0
        val sent = openTransport(ledsCount).use {
            it.sendCommand(AdaPacket.setStartupMode(state.toByte()))
        }
        if (sent) log.info { "Set startup mode '$state' is done" }
    }

    /**
     * Плавный переход между кадрами.
     *
     * @param on включить
     */
    fun smoothMode(on: Boolean) {
        val state = if (on) 1 else 0
        openTransport(ledsCount).use {
            if (!it.sendCommand(AdaPacket.setSmoothMode(state.toByte()))) return
            // ответ устройства показывает, применилась ли настройка
            val info = it.identify()
            when {
                info == null -> log.warn { "Smooth mode '$state' is sent, but the device did not confirm it" }
                info.smoothMode == null -> log.warn { "Smooth mode is not supported by ${info.board}" }
                info.smoothMode != on -> log.warn { "Smooth mode '$state' was not applied by ${info.board}" }
                else -> log.info { "Set smooth mode '$state' is done" }
            }
        }
    }

    /** Сведения о контроллере. */
    fun deviceInfo() {
        val info = openTransport(ledsCount).use { it.identify() }
        if (info == null) {
            log.warn { "Device did not respond. Check port, baudRate and firmware version" }
            return
        }

        val smooth = when (info.smoothMode) {
            null -> "not supported"
            true -> "on"
            false -> "off"
        }
        log.info {
            "Device: board ${info.board}, firmware ${info.firmware}, LEDs ${info.ledsCount}, " +
                "smooth mode $smooth, startup color ${if (info.startupMode) "on" else "off"}, " +
                "max fps ${info.maxFps}, id ${info.id}"
        }
        if (info.ledsCount != ledsCount) {
            log.warn { "LEDs count differs: device ${info.ledsCount}, configuration $ledsCount" }
        }
    }

    private fun captureLayout(): CaptureLayout {
        val screen = Toolkit.getDefaultToolkit().screenSize
        return try {
            CaptureLayout.create(config.strip, config.capture, screen.width, screen.height)
        } catch (ex: IllegalArgumentException) {
            log.error { "Invalid capture configuration: ${ex.message}" }
            exitProcess(ExitStatus.INVALID_PARAM.status)
        }
    }

    private fun openScreenSource(fps: Int): ScreenSource {
        return try {
            ScreenSources.open(config.capture.method, config.capture.frameWidth, fps)
        } catch (ex: IllegalArgumentException) {
            log.warn { ex.message }
            exitProcess(ExitStatus.INVALID_PARAM.status)
        } catch (ex: IllegalStateException) {
            log.warn { ex.message }
            exitProcess(ExitStatus.NOT_SUPPORTED.status)
        }
    }

    private fun runPipeline(ledsCount: Int, createGenerator: (fps: Int) -> FrameGenerator) {
        val transport = openTransport(ledsCount)
        // источник открывается после порта: частота кадров известна только после опроса контроллера
        val generator = createGenerator(transport.fps)
        val postProcessor = PostProcessor(ledsCount, config.output)
        val pipeline = OutputPipeline(generator, transport, ledsCount, postProcessor, transport.fps)

        val lock = Any()
        var stopped = false
        fun shutdown() {
            synchronized(lock) {
                if (stopped) return@synchronized
                stopped = true
                pipeline.stop()
                transport.sendBlack()
                transport.close()
                (generator as? AutoCloseable)?.close()
            }
        }
        // SIGINT (Ctrl+C) и SIGTERM; обычный Runtime-хук мог бы опоздать: библиотека сама закрывает порты
        SerialLedTransport.addShutdownHook(Thread { shutdown() })

        pipeline.start()
        val exitCommand = readlnOrNull()

        shutdown()
        log.info { "End program with command: $exitCommand" }
    }

    private fun openTransport(ledsCount: Int): SerialLedTransport {
        val transport = SerialLedTransport(config.connect, ledsCount, config.output.requestedFps)
        if (!transport.open()) {
            transport.close()
            exitProcess(ExitStatus.NOT_SUPPORTED.status)
        }
        return transport
    }
}
