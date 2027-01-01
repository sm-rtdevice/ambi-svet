package com.svet.cli

import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.CoreCliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.check
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.double
import com.github.ajalt.clikt.parameters.types.enum
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import com.svet.config.ConfigFile
import com.svet.enums.CaptureMethod
import com.svet.enums.ExitStatus
import com.svet.program.Svet
import io.github.oshai.kotlinlogging.KotlinLogging
import java.io.IOException
import kotlin.system.exitProcess

private val log = KotlinLogging.logger {}

/** Команда, выполняемая при запуске без имени команды. */
const val DEFAULT_COMMAND = "capture"

private const val MAX_TEST_LEDS = 0xFFFF / 3

/** @return корневая команда приложения со всеми подкомандами */
fun ambiSvetCommand(): CoreCliktCommand = RootCommand().subcommands(
    CaptureCommand(),
    MusicCommand(),
    RandomCommand(),
    BlinkCommand(),
    GradientCommand(),
    TestCommand(),
    ColorCommand(),
    StartupCommand(),
    SmoothCommand(),
    InfoCommand(),
    ConfigCommand().subcommands(ConfigInitCommand())
)

private class RootCommand : CoreCliktCommand("ambi-svet") {

    override fun help(context: Context) =
        "Ambient light and color music for an addressable LED strip. Default command: $DEFAULT_COMMAND."

    override fun run() = Unit
}

/**
 * Команда, работающая с контроллером.
 *
 * @param name имя команды
 * @param description строка справки
 */
private abstract class DeviceCommand(name: String, private val description: String) : CoreCliktCommand(name) {

    private val port by option("--port", help = "Serial port name or 'auto'")
        .check("must not be empty") { it.isNotBlank() }

    override fun help(context: Context) = description

    /** Читает конфигурацию и накладывает на неё аргументы запуска. */
    protected fun svet(
        fps: Int? = null,
        captureMethod: CaptureMethod? = null,
        sensitivityDb: Double? = null
    ): Svet = Svet(ConfigFile.load().withArguments(port, fps, captureMethod, sensitivityDb))
}

/** Команда, выводящая кадры с заданной частотой. */
private abstract class PipelineCommand(name: String, description: String) : DeviceCommand(name, description) {

    protected val fps by option("--fps", help = "Frames per second, 0 - controller limit")
        .int()
        .restrictTo(min = 0)
}

private class CaptureCommand : PipelineCommand("capture", "Ambient light from the screen") {

    private val captureMethod by option("--capture", help = "Screen capture method")
        .enum<CaptureMethod> { it.name.lowercase() }

    override fun run() = svet(fps, captureMethod).captureScreen()
}

private class MusicCommand : PipelineCommand("music", "Color music from the microphone") {

    private val sensitivityDb by option("--sensitivity", help = "Sensitivity correction, dB")
        .double()
        .check("must be a finite number") { it.isFinite() }

    override fun run() = svet(fps, sensitivityDb = sensitivityDb).music()
}

private class RandomCommand : PipelineCommand("random", "Random colors of minimal brightness") {

    override fun run() = svet(fps).random()
}

private class BlinkCommand : PipelineCommand("blink", "Blinking") {

    override fun run() = svet(fps).blink()
}

private class GradientCommand : PipelineCommand("gradient", "Color gradient") {

    override fun run() = svet(fps).gradient()
}

private class TestCommand : PipelineCommand("test", "Light COUNT LEDs green to check the strip") {

    private val count by argument("COUNT")
        .int()
        .restrictTo(min = 1, max = MAX_TEST_LEDS)

    override fun run() = svet(fps).testLeds(count)
}

private class ColorCommand : DeviceCommand("color", "Set a solid color: R G B, 0..255") {

    private val red by argument("R").int().restrictTo(0..255)
    private val green by argument("G").int().restrictTo(0..255)
    private val blue by argument("B").int().restrictTo(0..255)
    private val save by option("--save", help = "Store the color in the controller").flag()

    override fun run() = svet().solidColor(red, green, blue, save)
}

private class StartupCommand : DeviceCommand("startup", "Show the stored color when the controller starts: on|off") {

    private val on by argument("STATE").choice("on" to true, "off" to false)

    override fun run() = svet().startupMode(on)
}

private class SmoothCommand : DeviceCommand("smooth", "Smooth transition between frames (ESP32-C3): on|off") {

    private val on by argument("STATE").choice("on" to true, "off" to false)

    override fun run() = svet().smoothMode(on)
}

private class InfoCommand : DeviceCommand("info", "Show controller details") {

    override fun run() = svet().deviceInfo()
}

private class ConfigCommand : CoreCliktCommand("config") {

    override fun help(context: Context) = "Configuration file"

    override fun run() = Unit
}

/** Конфигурацию не читает, поэтому работает и при ошибках в файле. */
private class ConfigInitCommand : CoreCliktCommand("init") {

    override fun help(context: Context) = "Create ${ConfigFile.defaultPath} with default values if it is missing"

    override fun run() {
        val path = ConfigFile.defaultPath.toAbsolutePath()
        val created = try {
            ConfigFile.createDefault(path)
        } catch (ex: IOException) {
            log.error { "Cannot create configuration $path: $ex" }
            exitProcess(ExitStatus.INVALID_PARAM.status)
        }
        if (created) log.info { "Configuration with default values is created: $path" }
        else log.info { "Configuration already exists, not changed: $path" }
    }
}
