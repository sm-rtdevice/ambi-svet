package com.svet.benchmark

import com.svet.config.CaptureConfig
import com.svet.config.StripConfig
import com.svet.engine.AmbilightEngine
import com.svet.layout.CaptureLayout
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlin.random.Random

/**
 * Расчёт средних цветов областей захвата на случайном изображении.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
class AmbilightBenchmark {

    @Param("1920x1080", "2560x1440", "3840x2160")
    var resolution = "1920x1080"

    private lateinit var engine: AmbilightEngine
    private lateinit var pixels: IntArray
    private lateinit var frame: IntArray

    @Setup
    fun setup() {
        val [width, height] = resolution.split('x').map { it.toInt() }
        val layout = CaptureLayout.create(StripConfig(), CaptureConfig(), width, height)
        val random = Random(SEED)
        engine = AmbilightEngine(layout)
        pixels = IntArray(width * height) { random.nextInt() }
        frame = IntArray(layout.positions.size)
    }

    @Benchmark
    fun averageColors(): IntArray {
        engine.process(pixels, frame)
        return frame
    }

    private companion object {
        const val SEED = 42
    }
}
