package com.svet

import com.svet.config.ConfigFile
import com.svet.engine.AudioAnalyzer
import com.svet.source.AudioCapturer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Отладка звукового тракта: выводит уровни частотных полос (0..99) одной строкой до нажатия Enter.
 * Настройки берутся из секции `audio` файла конфигурации.
 */
fun main() {
    val capturer = AudioCapturer()
    val analyzer = AudioAnalyzer(capturer.sampleCount, config = ConfigFile.load().audio)
    val samples = DoubleArray(capturer.sampleCount)
    capturer.open()

    println("Bands, Hz: ${AudioAnalyzer.bands.joinToString(" ")}")

    val running = AtomicBoolean(true)
    val worker = thread(name = "audio-analyzer") {
        while (running.get()) {
            if (capturer.read(samples)) {
                val levels = analyzer.analyze(samples)
                print("\r" + levels.joinToString(" ") { (it * 99).toInt().toString().padStart(2) })
            }
        }
    }

    val _ = readlnOrNull()
    running.set(false)
    worker.join()
    capturer.close()
}
