package com.svet.engine

import com.svet.audio.AudioProcessor
import com.svet.audio.FilterConst.SAMPLE_RATE
import com.svet.config.AudioConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumTest {

    private val hopSize = 1024

    @Test
    fun pcmSamplesAreNormalized() {
        val samples = DoubleArray(2)

        AudioProcessor.pcm16ToDouble(byteArrayOf(0x00, 0x80.toByte(), 0x00, 0x40), samples)

        assertEquals(-1.0, samples[0])
        assertEquals(0.5, samples[1])
    }

    @Test
    fun silenceGivesZeroLevels() {
        val analyzer = AudioAnalyzer(hopSize)
        val samples = DoubleArray(hopSize)

        repeat(20) { analyzer.analyze(samples) }

        assertTrue(analyzer.analyze(samples).all { it == 0f })
    }

    @Test
    fun toneRaisesItsBand() {
        assertToneRaisesItsBand(AudioAnalyzer(hopSize))
    }

    @Test
    fun toneRaisesItsBandWithHannWindow() {
        assertToneRaisesItsBand(AudioAnalyzer(hopSize, AudioProcessor::initHannWindow))
    }

    @Test
    fun levelRangeComesFromConfig() {
        // тон намного ниже floorDb: полоса остаётся погашенной
        val analyzer = AudioAnalyzer(hopSize, config = AudioConfig(floorDb = 20.0, ceilDb = 40.0))
        val samples = DoubleArray(hopSize) { 0.1 * sin(2 * PI * 875.0 * it / SAMPLE_RATE) }

        repeat(20) { analyzer.analyze(samples) }

        assertTrue(analyzer.analyze(samples).all { it == 0f })
    }

    private fun assertToneRaisesItsBand(analyzer: AudioAnalyzer) {
        val samples = DoubleArray(hopSize)
        var phase = 0
        var levels = FloatArray(0)

        repeat(50) {
            for (i in samples.indices) {
                samples[i] = 0.1 * sin(2 * PI * 875.0 * phase++ / SAMPLE_RATE)
            }
            levels = analyzer.analyze(samples)
        }

        val toneBand = AudioAnalyzer.bands.indexOf(1000)
        assertTrue(levels[toneBand] > 0.6f)
        assertEquals(toneBand, levels.indices.maxBy { levels[it] })
        assertTrue(levels[AudioAnalyzer.bands.indexOf(11000)] < 0.1f)
    }

    @Test
    fun bassIsAtBottomAndTrebleAtTop() {
        val ledsCount = 94
        val visualizer = SpectrumVisualizer(ledsCount)
        val frame = IntArray(ledsCount)
        val levels = FloatArray(AudioAnalyzer.bands.size)

        levels[0] = 1f
        visualizer.render(levels, frame)
        assertEquals(0xFF0000, frame[0])
        assertEquals(0xFF0000, frame[ledsCount - 1])
        assertEquals(0, frame[ledsCount / 2])

        levels[0] = 0f
        levels[levels.size - 1] = 1f
        visualizer.render(levels, frame)
        assertEquals(0, frame[0])
        assertTrue(frame[ledsCount / 2 - 1] != 0)
        for (i in 0 until ledsCount) {
            assertEquals(frame[i], frame[ledsCount - 1 - i])
        }
    }
}
