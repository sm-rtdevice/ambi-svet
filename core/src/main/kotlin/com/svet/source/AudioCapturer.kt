package com.svet.source

import com.svet.capture.FilterConst.SAMPLE_RATE
import com.svet.processor.AudioProcessor
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

/**
 * Источник аудиосигнала с микрофона (16 бит, моно, 44.1 кГц).
 *
 * @param sampleCount количество отсчётов в одном блоке, степень двойки
 */
class AudioCapturer(val sampleCount: Int = 1024) : AutoCloseable {

    private val buffer = ByteArray(sampleCount * 2)
    private val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
    private val microphone = AudioSystem.getLine(DataLine.Info(TargetDataLine::class.java, format)) as TargetDataLine

    fun open() {
        // запас на несколько блоков, чтобы отсчёты не терялись между кадрами
        microphone.open(format, buffer.size * BUFFERED_BLOCKS)
        microphone.start()
    }

    /**
     * @return true, если следующий [read] не будет ждать
     */
    fun hasBlock(): Boolean = microphone.available() >= buffer.size

    /**
     * Читает очередной блок отсчётов, блокируя поток до его заполнения.
     *
     * @param samples массив длиной [sampleCount], значения в диапазоне [-1, 1)
     * @return false, если блок прочитан не полностью
     */
    fun read(samples: DoubleArray): Boolean {
        if (microphone.read(buffer, 0, buffer.size) < buffer.size) return false
        AudioProcessor.pcm16ToDouble(buffer, samples)
        return true
    }

    override fun close() {
        microphone.stop()
        microphone.close()
    }

    private companion object {
        const val BUFFERED_BLOCKS = 8
    }
}
