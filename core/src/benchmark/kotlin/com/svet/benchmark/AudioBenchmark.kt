package com.svet.benchmark

import com.svet.capture.FilterConst.SAMPLE_RATE
import com.svet.engine.AudioAnalyzer
import com.svet.engine.SpectrumVisualizer
import com.svet.processor.AudioProcessor
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Обработка звука без микрофона: преобразование PCM, спектр, раскладка по ленте.
 *
 * Чтение с микрофона не измеряется: оно ждёт заполнения блока, и его время задано частотой дискретизации.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
class AudioBenchmark {

    private val pcm = ByteArray(BLOCK_SIZE * 2)
    private val samples = DoubleArray(BLOCK_SIZE)
    private val frame = IntArray(LEDS_COUNT)

    private lateinit var analyzer: AudioAnalyzer
    private lateinit var visualizer: SpectrumVisualizer
    private lateinit var levels: FloatArray

    @Setup
    fun setup() {
        val random = Random(SEED)
        for (i in 0 until BLOCK_SIZE) {
            val tone = 0.1 * sin(2 * PI * TONE_HZ * i / SAMPLE_RATE)
            val noise = 0.02 * (random.nextDouble() - 0.5)
            val value = ((tone + noise) * Short.MAX_VALUE).toInt()
            pcm[2 * i] = value.toByte()
            pcm[2 * i + 1] = (value shr 8).toByte()
        }
        AudioProcessor.pcm16ToDouble(pcm, samples)
        analyzer = AudioAnalyzer(BLOCK_SIZE)
        visualizer = SpectrumVisualizer(LEDS_COUNT)
        levels = FloatArray(AudioAnalyzer.bands.size) { random.nextFloat() }
    }

    @Benchmark
    fun pcmToSamples(): DoubleArray {
        AudioProcessor.pcm16ToDouble(pcm, samples)
        return samples
    }

    @Benchmark
    fun analyzeSpectrum(): FloatArray = analyzer.analyze(samples)

    @Benchmark
    fun renderSpectrum(): IntArray {
        visualizer.render(levels, frame)
        return frame
    }

    private companion object {
        const val BLOCK_SIZE = 1024
        const val LEDS_COUNT = 94
        const val TONE_HZ = 875.0
        const val SEED = 42
    }
}
