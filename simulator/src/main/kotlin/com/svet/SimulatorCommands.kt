package com.svet

import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.CoreCliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.check
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.double
import com.github.ajalt.clikt.parameters.types.enum
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import com.svet.config.ConfigFile
import com.svet.config.SvetConfig
import com.svet.enums.CaptureMethod

/** @return корневая команда симулятора со всеми подкомандами */
internal fun simulatorCommand(): CoreCliktCommand = RootCommand().subcommands(
    CapturePreviewCommand(),
    MusicPreviewCommand(MUSIC_MODE, "LED strip around the screen"),
    MusicPreviewCommand(EQUALIZER_MODE, "16-band equalizer over the whole screen")
)

private class RootCommand : CoreCliktCommand("simulator") {

    override fun help(context: Context) =
        "On-screen preview without the LED strip. Default command: $CAPTURE_MODE."

    override fun run() = Unit
}

/**
 * Режим предпросмотра. Имя команды равно имени режима.
 *
 * @param mode режим
 * @param description строка справки
 */
private abstract class PreviewCommand(
    protected val mode: String,
    private val description: String
) : CoreCliktCommand(mode) {

    private val fps by option("--fps", help = "Frames per second, 0 - default")
        .int()
        .restrictTo(min = 0)

    override fun help(context: Context) = description

    /** Читает конфигурацию и накладывает на неё аргументы запуска. */
    protected fun config(captureMethod: CaptureMethod? = null): SvetConfig =
        ConfigFile.load().withArguments(fps = fps, captureMethod = captureMethod)
}

private class CapturePreviewCommand : PreviewCommand(CAPTURE_MODE, "Capture regions and LED colors") {

    private val captureMethod by option("--capture", help = "Screen capture method")
        .enum<CaptureMethod> { it.name.lowercase() }

    override fun run() = showPreview(mode, config(captureMethod))
}

private class MusicPreviewCommand(mode: String, description: String) : PreviewCommand(mode, description) {

    private val sensitivityDb by option("--sensitivity", help = "Sensitivity correction, dB")
        .double()
        .default(0.0)
        .check("must be a finite number") { it.isFinite() }

    private val alwaysOnTop by option("--on-top", help = "Keep windows above all others").flag()

    override fun run() = showPreview(mode, config(), sensitivityDb, alwaysOnTop)
}
