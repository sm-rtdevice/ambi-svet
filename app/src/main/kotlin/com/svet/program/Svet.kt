package com.svet.program

import com.svet.config.SvetConfig
import com.svet.engine.BlinkGenerator
import com.svet.engine.ColorMusicGenerator
import com.svet.engine.FrameGenerator
import com.svet.engine.GradientGenerator
import com.svet.engine.RandomColorGenerator
import com.svet.engine.ScreenAmbilightGenerator
import com.svet.engine.TestLedsGenerator
import com.svet.enums.CaptureMethod
import com.svet.enums.ExitStatus
import com.svet.enums.ProgramMode
import com.svet.enums.ProgramMode.AUDIO_CAPTURE
import com.svet.enums.ProgramMode.BLINK
import com.svet.enums.ProgramMode.CAPTURE
import com.svet.enums.ProgramMode.CONNECT
import com.svet.enums.ProgramMode.DEVICE_INFO
import com.svet.enums.ProgramMode.DISCONNECT
import com.svet.enums.ProgramMode.EXIT_PROGRAM
import com.svet.enums.ProgramMode.GRADIENT
import com.svet.enums.ProgramMode.INIT
import com.svet.enums.ProgramMode.RANDOM_SCENE
import com.svet.enums.ProgramMode.RECONNECT
import com.svet.enums.ProgramMode.SET_SMOOTH_MODE
import com.svet.enums.ProgramMode.SET_SOLID_COLOR
import com.svet.enums.ProgramMode.SET_STARTUP_MODE
import com.svet.enums.ProgramMode.TEST_LEDS
import com.svet.enums.ProgramMode.TEST_MODE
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
 * Выбор режима по аргументам запуска и управление жизненным циклом программы.
 *
 * Режим и его параметры задаются по порядку, флаг `--capture=auto|native|robot` может стоять в любом месте.
 *
 * @param config конфигурация приложения
 */
class Svet(private val config: SvetConfig) {

    fun run(args: Array<String>) {
        val ledsCount = config.strip.ledsCount
        // флаги убираются, чтобы не сдвигать позиционные параметры режимов
        val params = args.filterNot { CaptureMethod.isFlag(it) }.toTypedArray()

        when (ProgramMode.from(ParamParser.parseOptional(params, 0))) {
            CAPTURE -> {
                // ошибки раскладки видны до подключения к контроллеру
                val layout = captureLayout()
                runPipeline(ledsCount) { fps ->
                    ScreenAmbilightGenerator(openScreenSource(args, fps), layout)
                }
            }
            RANDOM_SCENE -> runPipeline(ledsCount) { RandomColorGenerator() }
            BLINK -> runPipeline(ledsCount) { BlinkGenerator() }
            GRADIENT -> runPipeline(ledsCount) { GradientGenerator() }
            TEST_LEDS -> {
                val testCount = ParamParser.parse(params, 1)
                if (testCount <= 0) {
                    log.warn { "Invalid LEDs count" }
                    exitProcess(ExitStatus.INVALID_PARAM.status)
                }
                runPipeline(testCount) { TestLedsGenerator() }
            }
            SET_SOLID_COLOR -> setSolidColor(params)
            SET_STARTUP_MODE -> setStartupMode(params)
            SET_SMOOTH_MODE -> setSmoothMode(params)
            DEVICE_INFO -> showDeviceInfo()
            EXIT_PROGRAM, DISCONNECT -> exitProcess(ExitStatus.OK.status)
            AUDIO_CAPTURE -> runPipeline(ledsCount) {
                ColorMusicGenerator(AudioCapturer().apply { open() }, ledsCount)
            }
            INIT, CONNECT, RECONNECT, TEST_MODE -> {
                log.warn { "Command not supported yet" }
                exitProcess(ExitStatus.NOT_SUPPORTED.status)
            }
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

    private fun openScreenSource(args: Array<String>, fps: Int): ScreenSource {
        return try {
            ScreenSources.open(
                CaptureMethod.resolve(args, config.capture.method),
                config.capture.frameWidth,
                fps
            )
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

    // запомнить цвет подсветки, for example program arguments: 1 128 92 30 1
    private fun setSolidColor(args: Array<String>) {
        val r = ParamParser.parse(args, 1)
        val g = ParamParser.parse(args, 2)
        val b = ParamParser.parse(args, 3)
        val save = ParamParser.parse(args, 4)
        if (r !in 0..255 || g !in 0..255 || b !in 0..255) {
            log.warn { "Invalid RGB params" }
            exitProcess(ExitStatus.INVALID_PARAM.status)
        }

        // служебные команды идут мимо конвейера, лента после выхода не гасится
        val sent = openTransport(config.strip.ledsCount).use {
            it.sendCommand(AdaPacket.setSolidColor(Color(r, g, b), save == 1))
        }
        if (sent) log.info { "Set solid color is done" }
    }

    // включение монотонной подсветки при старте, for example program arguments: 2 1
    private fun setStartupMode(args: Array<String>) {
        val on = ParamParser.parse(args, 1)
        if (on != 0 && on != 1) {
            log.warn { "Unknown startup mode '$on' not set. Available: 0 (off) or 1 (on)" }
            exitProcess(ExitStatus.INVALID_PARAM.status)
        }

        val sent = openTransport(config.strip.ledsCount).use {
            it.sendCommand(AdaPacket.setStartupMode(on.toByte()))
        }
        if (sent) log.info { "Set startup mode '$on' is done" }
    }

    // плавный переход между кадрами, for example program arguments: 13 1
    private fun setSmoothMode(args: Array<String>) {
        val on = ParamParser.parse(args, 1)
        if (on != 0 && on != 1) {
            log.warn { "Unknown smooth mode '$on' not set. Available: 0 (off) or 1 (on)" }
            exitProcess(ExitStatus.INVALID_PARAM.status)
        }

        openTransport(config.strip.ledsCount).use {
            if (!it.sendCommand(AdaPacket.setSmoothMode(on.toByte()))) return
            // ответ устройства показывает, применилась ли настройка
            val info = it.identify()
            when {
                info == null -> log.warn { "Smooth mode '$on' is sent, but the device did not confirm it" }
                info.smoothMode == null -> log.warn { "Smooth mode is not supported by ${info.board}" }
                info.smoothMode != (on == 1) -> log.warn { "Smooth mode '$on' was not applied by ${info.board}" }
                else -> log.info { "Set smooth mode '$on' is done" }
            }
        }
    }

    // сведения об устройстве, program arguments: 14
    private fun showDeviceInfo() {
        val ledsCount = config.strip.ledsCount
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

    private fun openTransport(ledsCount: Int): SerialLedTransport {
        val transport = SerialLedTransport(config.connect, ledsCount, config.output.requestedFps)
        if (!transport.open()) {
            transport.close()
            exitProcess(ExitStatus.NOT_SUPPORTED.status)
        }
        return transport
    }
}
