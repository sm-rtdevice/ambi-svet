package com.svet.engine

import com.svet.source.AudioCapturer

/**
 * Цветомузыка: микрофон -> [AudioAnalyzer] -> [SpectrumVisualizer].
 *
 * @param capturer открытый источник звука
 * @param ledsCount количество светодиодов
 */
class ColorMusicGenerator(
    private val capturer: AudioCapturer,
    ledsCount: Int
) : FrameGenerator {

    private val analyzer = AudioAnalyzer(capturer.sampleCount)
    private val visualizer = SpectrumVisualizer(ledsCount)
    private val samples = DoubleArray(capturer.sampleCount)
    private var levels = FloatArray(AudioAnalyzer.bands.size)

    override val name = "Color music"

    override fun generate(frame: IntArray) {
        // разбираются все накопленные блоки, иначе задержка растёт: звук идёт чаще, чем кадры
        while (capturer.hasBlock() && capturer.read(samples)) {
            levels = analyzer.analyze(samples)
        }
        visualizer.render(levels, frame)
    }
}
