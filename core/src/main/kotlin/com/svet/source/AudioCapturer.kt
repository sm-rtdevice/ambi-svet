package com.svet.source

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
    private val format = AudioFormat(44100f, 16, 1, true, false)
    private val microphone = AudioSystem.getLine(DataLine.Info(TargetDataLine::class.java, format)) as TargetDataLine

    fun open() {
        microphone.open(format, buffer.size)
        microphone.start()
    }

    /**
     * Читает очередной блок отсчётов, блокируя поток до его заполнения.
     *
     * @param samples массив длиной [sampleCount]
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
}
