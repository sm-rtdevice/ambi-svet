package com.svet

import com.svet.config.CaptureConfig
import com.svet.config.SvetConfig
import com.svet.engine.ColorMusicGenerator
import com.svet.engine.FrameGenerator
import com.svet.engine.ScreenAmbilightGenerator
import com.svet.enums.CaptureBackend
import com.svet.frame.CaptureConfigFrame
import com.svet.frame.CaptureConfigPanel
import com.svet.frame.MusicLayout
import com.svet.frame.MusicPreviewWindows
import com.svet.frame.PreviewTransport
import com.svet.pipeline.OutputPipeline
import com.svet.source.AudioCapturer
import com.svet.source.ScreenSources
import io.github.oshai.kotlinlogging.KotlinLogging
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private val log = KotlinLogging.logger {}

private const val CAPTURE_MODE = "capture"
private const val MUSIC_MODE = "music"
private const val ON_TOP_FLAG = "--on-top"

/**
 * Отладка без ленты. Аргументы запуска: `capture` (по умолчанию) или `music [чувствительность, дБ] [--on-top]`.
 *
 * `--on-top` держит окна режима music поверх всех остальных.
 * `--capture=auto|native|robot` выбирает способ захвата экрана в режиме capture.
 */
fun main(args: Array<String>) {
    log.info {
        if (args.isNotEmpty()) { "Ambient svet configurator started with arguments: ${args.joinToString()}" }
        else { "Ambient svet configurator started" }
    }

    val params = args.filterNot { CaptureBackend.isFlag(it) }
    val mode = params.firstOrNull()?.lowercase() ?: CAPTURE_MODE
    if (mode != CAPTURE_MODE && mode != MUSIC_MODE) {
        log.warn { "Unknown mode '$mode'. Available: $CAPTURE_MODE, $MUSIC_MODE" }
        exitProcess(1)
    }

    val options = params.drop(1)
    val alwaysOnTop = options.any { it.equals(ON_TOP_FLAG, ignoreCase = true) }
    val sensitivityDb = options.firstNotNullOfOrNull { it.toDoubleOrNull() } ?: 0.0

    SwingUtilities.invokeLater {
        try {
            startPreview(mode, args, SvetConfig.captureConfig(), sensitivityDb, alwaysOnTop)
        } catch (ex: Exception) {
            log.error(ex) { "Failed to start preview" }
            exitProcess(1)
        }
    }
}

private fun startPreview(
    mode: String,
    args: Array<String>,
    config: CaptureConfig,
    sensitivityDb: Double,
    alwaysOnTop: Boolean
) {
    val ledsCount = config.positions.size
    val music =
        if (mode == MUSIC_MODE) ColorMusicGenerator(AudioCapturer().apply { open() }, ledsCount, sensitivityDb)
        else null
    val generator = TimedGenerator(
        music ?: ScreenAmbilightGenerator(
            ScreenSources.open(CaptureBackend.resolve(args, config.captureBackend), config.captureFrameWidth),
            config
        )
    )

    val layout = if (mode == MUSIC_MODE) createMusicLayout(config) else null
    // в режиме music по панели на каждое окно, в режиме захвата одна на весь экран
    val panels = List(layout?.strips?.size ?: 1) { CaptureConfigPanel(config, layout) }

    val label = if (mode == MUSIC_MODE) "audio" else "capture"
    val pipeline = OutputPipeline(
        generator = generator,
        transport = PreviewTransport(panels),
        ledsCount = ledsCount,
        onStats = { _, generated ->
            // все показатели одной строкой, чтобы надписи не перетирали друг друга
            val input = music?.let { " | input: ${it.inputLevelDb.roundToInt()} dB" } ?: ""
            val repaintTime = panels.sumOf { it.repaintTime }
            print("\r$label: ${generator.generateTime} ms | repaint: $repaintTime ms | FPS: $generated$input".padEnd(80))
        }
    )

    val closed = AtomicBoolean()
    val onClose = {
        if (closed.compareAndSet(false, true)) {
            pipeline.stop()
            generator.close()
        }
    }
    // Ctrl+C и SIGTERM: захват экрана нужно освободить и без закрытия окна
    Runtime.getRuntime().addShutdownHook(Thread(onClose))
    if (layout != null) {
        MusicPreviewWindows(layout.strips, panels, alwaysOnTop, onClose)
    } else {
        CaptureConfigFrame(panels.single(), onClose)
    }
    pipeline.start()
}

private fun createMusicLayout(config: CaptureConfig): MusicLayout {
    val area = MusicLayout.usableScreenArea()
    log.info { "Usable screen area: x=${area.x}, y=${area.y}, ${area.width}x${area.height}" }
    return MusicLayout(config, area)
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
