package com.svet.engine

import com.svet.capture.AudioState
import com.svet.capture.FilterConst.CEIL_DB
import com.svet.capture.FilterConst.EMA_ATTACK
import com.svet.capture.FilterConst.EMA_RELEASE
import com.svet.capture.FilterConst.FLOOR_DB
import com.svet.capture.FilterConst.GATE_THRESHOLD_DB
import com.svet.capture.FilterConst.HIGH_TILT_DB_PER_OCTAVE
import com.svet.capture.FilterConst.SAMPLE_RATE
import com.svet.processor.AudioProcessor
import org.jtransforms.fft.DoubleFFT_1D
import kotlin.math.log2
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * Расчёт уровней частотных полос по потоку отсчётов. Не зависит от микрофона и вывода.
 *
 * Спектр считается по скользящему окну из двух блоков (перекрытие 50%).
 *
 * @param hopSize количество новых отсчётов на один вызов [analyze]; окно вдвое больше и равно степени двойки
 * @param windowFunction оконная функция по размеру окна, например [AudioProcessor.initHannWindow]
 * @param sensitivityDb дополнительный подъём уровней полос, дБ: больше - чувствительнее
 * @property inputLevelDb уровень последнего блока с микрофона, dBFS (до усиления)
 */
class AudioAnalyzer(
    private val hopSize: Int,
    windowFunction: (Int) -> DoubleArray = AudioProcessor::initHammingWindow,
    private val sensitivityDb: Double = 0.0
) {

    @Volatile
    var inputLevelDb = 0.0
        private set

    private val windowSize = hopSize * 2
    private val window = windowFunction(windowSize)
    private val history = DoubleArray(windowSize)
    private val fft = DoubleFFT_1D(windowSize.toLong())
    private val fftData = DoubleArray(windowSize * 2)
    private val state = AudioState()
    private val levels = FloatArray(bands.size)

    /** Множитель, приводящий модуль спектра к амплитуде сигнала. */
    private val amplitudeScale = 2.0 / window.sum()

    private val lowBins = IntArray(bands.size) { i ->
        val frequency = if (i == 0) 0 else bands[i - 1]
        // нулевая гармоника (постоянная составляющая) не учитывается
        max(1, toBin(frequency))
    }
    private val highBins = IntArray(bands.size) { i ->
        min(windowSize / 2, max(lowBins[i] + 1, toBin(bands[i])))
    }
    private val tiltDb = DoubleArray(bands.size) { i ->
        val lower = if (i == 0) 0 else bands[i - 1]
        val center = (lower + bands[i]) / 2.0
        max(0.0, log2(center / 1000.0)) * HIGH_TILT_DB_PER_OCTAVE
    }

    /**
     * Анализирует очередной блок отсчётов.
     *
     * @param samples [hopSize] новых отсчётов в диапазоне [-1, 1), не изменяются
     * @return уровни полос 0..1; массив действителен до следующего вызова
     */
    fun analyze(samples: DoubleArray): FloatArray {
        history.copyInto(history, 0, hopSize, windowSize)
        samples.copyInto(history, windowSize - hopSize, 0, hopSize)

        val inputDb = AudioProcessor.toDecibels(samples)
        inputLevelDb = inputDb
        // в тишине усиление не растёт, иначе AGC поднимает шум микрофона
        val agcGain =
            if (inputDb < GATE_THRESHOLD_DB) AudioProcessor.toGain(state.agc.gainDb)
            else AudioProcessor.automaticGainControl(inputDb, state)
        val gain = agcGain * AudioProcessor.noiseGate(inputDb, state)

        for (i in 0 until windowSize) {
            fftData[2 * i] = history[i] * window[i] * gain
            fftData[2 * i + 1] = 0.0
        }
        fft.complexForward(fftData)

        for (i in bands.indices) {
            var power = 0.0
            for (k in lowBins[i] until highBins[i]) {
                val re = fftData[2 * k] * amplitudeScale
                val im = fftData[2 * k + 1] * amplitudeScale
                power += re * re + im * im
            }
            val bandDb = 10 * log10(power + 1e-12) + tiltDb[i] + sensitivityDb
            val target = ((bandDb - FLOOR_DB) / (CEIL_DB - FLOOR_DB)).coerceIn(0.0, 1.0).toFloat()
            val alpha = if (target > levels[i]) EMA_ATTACK else EMA_RELEASE
            levels[i] += (target - levels[i]) * alpha.toFloat()
        }
        return levels
    }

    private fun toBin(frequency: Int): Int = (frequency * windowSize / SAMPLE_RATE).toInt()

    /**
     * @property bands верхние границы частотных полос, Гц
     */
    companion object {
        val bands = intArrayOf(
            63, 125, 250, 500, 750, 1000, 1500, 2000, 3000, 4000, 6000, 8000, 11000, 14000, 17000, 20000
        )
    }
}
