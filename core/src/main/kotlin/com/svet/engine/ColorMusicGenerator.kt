package com.svet.engine

import com.svet.config.AudioConfig
import com.svet.source.AudioCapturer

/**
 * Цветомузыка: микрофон -> [AudioAnalyzer] -> [SpectrumRenderer].
 *
 * [close] освобождает микрофон, вызывать после остановки конвейера.
 *
 * @param capturer открытый источник звука
 * @param ledsCount количество светодиодов
 * @param config настройки обработки звука
 * @param visualizer раскладка спектра по кадру
 * @property inputLevelDb уровень сигнала с микрофона, dBFS
 */
class ColorMusicGenerator(
    private val capturer: AudioCapturer,
    ledsCount: Int,
    config: AudioConfig = AudioConfig(),
    private val visualizer: SpectrumRenderer = SpectrumVisualizer(ledsCount)
) : FrameGenerator, AutoCloseable {

    private val analyzer = AudioAnalyzer(capturer.sampleCount, config = config)
    private val samples = DoubleArray(capturer.sampleCount)
    private var levels = FloatArray(AudioAnalyzer.bands.size)

    override val name = "Color music"

    val inputLevelDb: Double
        get() = analyzer.inputLevelDb

    override fun generate(frame: IntArray) {
        // разбираются все накопленные блоки, иначе задержка растёт: звук идёт чаще, чем кадры
        while (capturer.hasBlock() && capturer.read(samples)) {
            levels = analyzer.analyze(samples)
        }
        visualizer.render(levels, frame)
    }

    override fun close() {
        capturer.close()
    }
}
