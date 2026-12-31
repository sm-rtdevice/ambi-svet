package com.svet

import com.svet.config.ConfigException
import com.svet.config.ConfigFile
import com.svet.config.OutputConfig
import com.svet.config.SvetConfig
import com.svet.engine.AudioAnalyzer
import com.svet.engine.ColorMusicGenerator
import com.svet.engine.EqualizerVisualizer
import com.svet.engine.FrameGenerator
import com.svet.engine.ScreenAmbilightGenerator
import com.svet.enums.CaptureMethod
import com.svet.frame.CaptureConfigFrame
import com.svet.frame.CaptureConfigPanel
import com.svet.frame.EqualizerLayout
import com.svet.frame.EqualizerPanel
import com.svet.frame.MusicLayout
import com.svet.frame.MusicPreviewWindows
import com.svet.frame.PreviewTransport
import com.svet.layout.CaptureLayout
import com.svet.pipeline.OutputPipeline
import com.svet.pipeline.PostProcessor
import com.svet.source.AudioCapturer
import com.svet.source.ScreenSources
import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.Rectangle
import java.awt.Toolkit
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private val log = KotlinLogging.logger {}

private const val CAPTURE_MODE = "capture"
private const val MUSIC_MODE = "music"
private const val EQUALIZER_MODE = "equalizer"
private const val ON_TOP_FLAG = "--on-top"

/**
 * Отладка без ленты. Аргументы запуска: `capture` (по умолчанию), `music [чувствительность, дБ] [--on-top]`
 * или `equalizer [чувствительность, дБ] [--on-top]`.
 *
 * `--on-top` держит окна режимов music и equalizer поверх всех остальных.
 * `--capture=auto|native|robot` выбирает способ захвата экрана в режиме capture.
 */
fun main(args: Array<String>) {
    log.info {
        if (args.isNotEmpty()) { "Ambient svet simulator started with arguments: ${args.joinToString()}" }
        else { "Ambient svet simulator started" }
    }

    val params = args.filterNot { CaptureMethod.isFlag(it) }
    val mode = params.firstOrNull()?.lowercase() ?: CAPTURE_MODE
    if (mode != CAPTURE_MODE && mode != MUSIC_MODE && mode != EQUALIZER_MODE) {
        log.warn { "Unknown mode '$mode'. Available: $CAPTURE_MODE, $MUSIC_MODE, $EQUALIZER_MODE" }
        exitProcess(1)
    }

    val options = params.drop(1)
    val alwaysOnTop = options.any { it.equals(ON_TOP_FLAG, ignoreCase = true) }
    val sensitivityDb = options.firstNotNullOfOrNull { it.toDoubleOrNull() } ?: 0.0

    val config = try {
        ConfigFile.load()
    } catch (ex: ConfigException) {
        log.error { ex.message }
        exitProcess(1)
    }

    SwingUtilities.invokeLater {
        try {
            startPreview(mode, args, config, sensitivityDb, alwaysOnTop)
        } catch (ex: Exception) {
            log.error(ex) { "Failed to start preview" }
            exitProcess(1)
        }
    }
}

private fun startPreview(
    mode: String,
    args: Array<String>,
    config: SvetConfig,
    sensitivityDb: Double,
    alwaysOnTop: Boolean
) {
    val equalizerArea = if (mode == EQUALIZER_MODE) usableScreenArea() else null
    val equalizer = equalizerArea?.let { EqualizerLayout(AudioAnalyzer.bands.size, it) }
    // в режиме equalizer кадр содержит цвета квадратов, а не светодиодов ленты
    val frameSize = equalizer?.cells?.size ?: config.strip.ledsCount

    val music = when {
        equalizer != null -> ColorMusicGenerator(
            AudioCapturer().apply { open() }, frameSize, sensitivityDb, EqualizerVisualizer(equalizer.rows)
        )
        mode == MUSIC_MODE -> ColorMusicGenerator(AudioCapturer().apply { open() }, frameSize, sensitivityDb)
        else -> null
    }
    val captureLayout = if (mode == CAPTURE_MODE) {
        val screen = Toolkit.getDefaultToolkit().screenSize
        CaptureLayout.create(config.strip, config.capture, screen.width, screen.height)
    } else null
    // контроллера нет, поэтому частоту задаёт только конфигурация
    val fps = config.output.requestedFps ?: OutputConfig.DEFAULT_FPS
    val generator = TimedGenerator(
        music ?: ScreenAmbilightGenerator(
            ScreenSources.open(CaptureMethod.resolve(args, config.capture.method), config.capture.frameWidth, fps),
            requireNotNull(captureLayout)
        )
    )

    val layout = if (mode == MUSIC_MODE) MusicLayout(config.strip, usableScreenArea()) else null
    // в режиме music по панели на каждое окно, в остальных одна
    val panels =
        if (equalizer != null) listOf(EqualizerPanel(equalizer))
        else List(layout?.strips?.size ?: 1) { CaptureConfigPanel(config.strip, captureLayout, layout) }

    val label = if (music != null) "audio" else "capture"
    val pipeline = OutputPipeline(
        generator = generator,
        transport = PreviewTransport(panels),
        ledsCount = frameSize,
        postProcessor = PostProcessor(frameSize, config.output),
        fps = fps,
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
    when {
        equalizerArea != null -> MusicPreviewWindows(listOf(equalizerArea), panels, alwaysOnTop, onClose)
        layout != null -> MusicPreviewWindows(layout.strips, panels, alwaysOnTop, onClose)
        else -> CaptureConfigFrame(panels.single() as CaptureConfigPanel, onClose)
    }
    pipeline.start()
}

private fun usableScreenArea(): Rectangle {
    val area = MusicLayout.usableScreenArea()
    log.info { "Usable screen area: x=${area.x}, y=${area.y}, ${area.width}x${area.height}" }
    return area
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
