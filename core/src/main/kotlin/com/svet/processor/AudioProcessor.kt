package com.svet.processor

import com.svet.capture.AudioState
import com.svet.capture.FilterConst.AGC_ATTACK
import com.svet.capture.FilterConst.AGC_MAX_GAIN_DB
import com.svet.capture.FilterConst.AGC_MIN_GAIN_DB
import com.svet.capture.FilterConst.AGC_RELEASE
import com.svet.capture.FilterConst.AGC_TARGET_DB
import com.svet.capture.FilterConst.GATE_ATTACK
import com.svet.capture.FilterConst.GATE_RANGE_DB
import com.svet.capture.FilterConst.GATE_RELEASE
import com.svet.capture.FilterConst.GATE_THRESHOLD_DB
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Математика обработки звука.
 */
object AudioProcessor {

    private const val PCM16_FULL_SCALE = 32768.0

    /** Преобразует PCM 16 бит little-endian в отсчёты диапазона [-1, 1). */
    fun pcm16ToDouble(buffer: ByteArray, samples: DoubleArray) {
        for (i in 0 until buffer.size step 2) {
            val low = buffer[i].toInt() and 0xFF
            val high = buffer[i + 1].toInt()
            samples[i / 2] = ((high shl 8) or low) / PCM16_FULL_SCALE
        }
    }

    // Оконная функция Хэмминга
    fun initHammingWindow(size: Int): DoubleArray {
        val hamming = DoubleArray(size)
        for (i in 0 until size) {
            hamming[i] = 0.54 - 0.46 * cos(2 * Math.PI * i / (size - 1))
        }
        return hamming
    }

    // Оконная функция Ханна
    fun initHannWindow(size: Int): DoubleArray {
        val hann = DoubleArray(size)
        for (i in 0 until size) {
            hann[i] = 0.5 * (1 - cos(2 * Math.PI * i / (size - 1)))
        }
        return hann
    }

    // Уровень сигнала (RMS) в dBFS
    fun toDecibels(samples: DoubleArray): Double {
        var sumSq = 0.0
        for (sample in samples) {
            sumSq += sample * sample
        }
        val rms = sqrt(sumSq / samples.size)
        return 20 * log10(rms + 1e-9)
    }

    fun toGain(decibels: Double): Double = 10.0.pow(decibels / 20.0)

    // Automatic Gain Control (AGC) — автоматическое регулирование усиления
    fun automaticGainControl(inputDb: Double, state: AudioState): Double {
        val diff = AGC_TARGET_DB - inputDb
        val speed = if (diff < state.agc.gainDb) AGC_ATTACK else AGC_RELEASE
        state.agc.gainDb += (diff - state.agc.gainDb) * speed
        state.agc.gainDb = state.agc.gainDb.coerceIn(AGC_MIN_GAIN_DB, AGC_MAX_GAIN_DB)
        return toGain(state.agc.gainDb)
    }

    // Шумоподавление
    fun noiseGate(inputDb: Double, state: AudioState): Double {
        val gateTargetDb =
            if (inputDb < GATE_THRESHOLD_DB) -((GATE_THRESHOLD_DB - inputDb).coerceAtMost(GATE_RANGE_DB)) else 0.0
        val gateSpeed = if (gateTargetDb < state.gate.attenuationDb) GATE_ATTACK else GATE_RELEASE
        state.gate.attenuationDb += (gateTargetDb - state.gate.attenuationDb) * gateSpeed
        return toGain(state.gate.attenuationDb)
    }
}
