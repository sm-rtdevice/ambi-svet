package com.svet

import com.svet.config.CaptureConfig
import com.svet.config.SvetConfig
import com.svet.engine.ColorMusicGenerator
import com.svet.engine.FrameGenerator
import com.svet.engine.ScreenAmbilightGenerator
import com.svet.frame.CaptureConfigFrame
import com.svet.frame.CaptureConfigPanel
import com.svet.frame.PreviewTransport
import com.svet.pipeline.OutputPipeline
import com.svet.source.AudioCapturer
import com.svet.source.ScreenCapturer
import io.github.oshai.kotlinlogging.KotlinLogging
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private val log = KotlinLogging.logger {}

private const val CAPTURE_MODE = "capture"
private const val MUSIC_MODE = "music"

/**
 * Отладка без ленты. Аргументы запуска: `capture` (по умолчанию) или `music [чувствительность, дБ]`.
 */
fun main(args: Array<String>) {
    log.info {
        if (args.isNotEmpty()) { "Ambient svet configurator started with arguments: ${args.joinToString()}" }
        else { "Ambient svet configurator started" }
    }

    val mode = args.firstOrNull()?.lowercase() ?: CAPTURE_MODE
    if (mode != CAPTURE_MODE && mode != MUSIC_MODE) {
        log.warn { "Unknown mode '$mode'. Available: $CAPTURE_MODE, $MUSIC_MODE" }
        exitProcess(1)
    }

    val sensitivityDb = args.getOrNull(1)?.toDoubleOrNull() ?: 0.0

    SwingUtilities.invokeLater {
        try {
            startPreview(mode, SvetConfig.captureConfig(), sensitivityDb)
        } catch (ex: Exception) {
            log.error(ex) { "Failed to start preview" }
            exitProcess(1)
        }
    }
}

private fun startPreview(mode: String, config: CaptureConfig, sensitivityDb: Double) {
    val ledsCount = config.positions.size
    val music =
        if (mode == MUSIC_MODE) ColorMusicGenerator(AudioCapturer().apply { open() }, ledsCount, sensitivityDb)
        else null
    val generator = TimedGenerator(music ?: ScreenAmbilightGenerator(ScreenCapturer(), config))

    val panel = CaptureConfigPanel(config, showCaptureRegions = mode == CAPTURE_MODE)
    val label = if (mode == MUSIC_MODE) "audio" else "capture"
    val pipeline = OutputPipeline(
        generator = generator,
        transport = PreviewTransport(panel),
        ledsCount = ledsCount,
        onStats = { _, generated ->
            // все показатели одной строкой, чтобы надписи не перетирали друг друга
            val input = music?.let { " | input: ${it.inputLevelDb.roundToInt()} dB" } ?: ""
            print("\r$label: ${generator.generateTime} ms | repaint: ${panel.repaintTime} ms | FPS: $generated$input".padEnd(80))
        }
    )

    CaptureConfigFrame(panel) {
        pipeline.stop()
        generator.close()
    }
    pipeline.start()
}

/**
 * Замер длительности создания кадра.
 *
 * @param delegate измеряемый движок
 */
private class TimedGenerator(private val delegate: FrameGenerator) : FrameGenerator, AutoCloseable {

    @Volatile
    var generateTime = 0L
        private set

    override val name = delegate.name

    override fun generate(frame: IntArray) {
        val start = System.currentTimeMillis()
        delegate.generate(frame)
        generateTime = System.currentTimeMillis() - start
    }

    override fun close() {
        (delegate as? AutoCloseable)?.close()
    }
}
