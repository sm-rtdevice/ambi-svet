package com.svet

import com.svet.engine.AudioAnalyzer
import com.svet.source.AudioCapturer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Отладка звукового тракта: выводит уровни частотных полос в консоль до нажатия Enter.
 */
fun main() {
    val capturer = AudioCapturer()
    val analyzer = AudioAnalyzer(capturer.sampleCount)
    val samples = DoubleArray(capturer.sampleCount)
    capturer.open()

    val running = AtomicBoolean(true)
    val worker = thread(name = "audio-analyzer") {
        while (running.get()) {
            if (capturer.read(samples)) {
                println(analyzer.analyze(samples).joinToString(", "))
            }
        }
    }

    readlnOrNull()
    running.set(false)
    worker.join()
    capturer.close()
}
