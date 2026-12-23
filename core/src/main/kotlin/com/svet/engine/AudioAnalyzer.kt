package com.svet.engine

import com.svet.capture.AudioState
import com.svet.capture.FilterConst.SAMPLE_RATE
import com.svet.processor.AudioProcessor
import org.jtransforms.fft.DoubleFFT_1D
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Расчёт уровней частотных полос из блока отсчётов. Не зависит от микрофона и вывода.
 *
 * @param sampleCount количество отсчётов в блоке, степень двойки
 */
class AudioAnalyzer(private val sampleCount: Int) {

    private val window = AudioProcessor.initHammingWindow(sampleCount)
    private val state = AudioState(bands.size)
    private val fft = DoubleFFT_1D(sampleCount.toLong())
    private val fftData = DoubleArray(sampleCount * 2)
    private val magnitudes = DoubleArray(sampleCount / 2)
    private val levels = IntArray(bands.size)

    /**
     * Анализирует блок отсчётов.
     *
     * @param samples отсчёты; изменяются наложением оконной функции
     * @return уровни полос; массив действителен до следующего вызова
     */
    fun analyze(samples: DoubleArray): IntArray {
        AudioProcessor.applyWindowFunc(window, samples)

        val inputDb = AudioProcessor.toDecibels(samples)
        val agcGain = AudioProcessor.automaticGainControl(inputDb, state)
        val gateGain = AudioProcessor.noiseGate(inputDb, state)

        for (i in 0 until sampleCount) {
            fftData[2 * i] = samples[i] * agcGain * gateGain
            fftData[2 * i + 1] = 0.0
        }
        fft.complexForward(fftData)

        for (i in magnitudes.indices) {
            val re = fftData[2 * i]
            val im = fftData[2 * i + 1]
            magnitudes[i] = sqrt(re * re + im * im)
        }

        for (i in bands.indices) {
            val lowFrequency = if (i == 0) 0 else bands[i - 1]
            val lowIndex = ((lowFrequency / SAMPLE_RATE) * sampleCount).toInt()
            val highIndex = ((bands[i] / SAMPLE_RATE) * sampleCount).toInt()

            var sumSquares = 0.0
            var count = 0
            for (k in lowIndex until min(highIndex, magnitudes.size)) {
                sumSquares += magnitudes[k] * magnitudes[k]
                count++
            }
            levels[i] = if (count == 0) 0 else (20 * log10(sqrt(sumSquares / count) + 1e-9)).toInt()
        }

        AudioProcessor.filterNoiseByFrequency(levels, noiseLevels)
        return levels
    }

    /**
     * @property bands верхние границы частотных полос, Гц
     * @property noiseLevels уровень шума каждой полосы, вычитаемый из результата
     */
    companion object {
        val bands = intArrayOf(
            63, 125, 250, 500, 750, 1000, 1500, 2000, 3000, 4000, 6000, 8000, 11000, 14000, 17000, 20000
        )
        val noiseLevels = intArrayOf(
            50, 50, 47, 45, 40, 36, 33, 28, 23, 22, 19, 17, 16, 14, 13, 12
        )
    }
}
