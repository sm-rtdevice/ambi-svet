package com.svet.benchmark

import com.svet.pipeline.FrameBuffer
import com.svet.pipeline.PostProcessor
import com.svet.transport.AdaFrameEncoder
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Scope
import kotlinx.benchmark.State
import kotlin.random.Random

/**
 * Конвейер вывода без порта: буфер кадров, постобработка, кодирование пакета.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.NANOSECONDS)
class OutputBenchmark {

    private val random = Random(SEED)
    private val frame = IntArray(LEDS_COUNT) { random.nextInt(0x1000000) }
    private val frameBuffer = FrameBuffer(LEDS_COUNT)
    private val neutralProcessor = PostProcessor(LEDS_COUNT)
    private val fullProcessor = PostProcessor(LEDS_COUNT, smoothing = 0.5f, brightness = 0.8, gamma = 2.2)
    private val encoder = AdaFrameEncoder(LEDS_COUNT)

    @Benchmark
    fun publishAndTake(): IntArray? {
        frame.copyInto(frameBuffer.backBuffer())
        frameBuffer.publish()
        return frameBuffer.latest()
    }

    @Benchmark
    fun postProcessNeutral(): IntArray = neutralProcessor.process(frame)

    @Benchmark
    fun postProcessFull(): IntArray = fullProcessor.process(frame)

    @Benchmark
    fun encodeAdaFrame(): ByteArray = encoder.encode(frame)

    private companion object {
        const val LEDS_COUNT = 94
        const val SEED = 42
    }
}
