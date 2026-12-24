package com.svet.benchmark

import com.svet.engine.BlinkGenerator
import com.svet.engine.GradientGenerator
import com.svet.engine.RandomColorGenerator
import com.svet.engine.SolidColorGenerator
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Scope
import kotlinx.benchmark.State

/**
 * Движки эффектов без внешних источников.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.NANOSECONDS)
class EffectsBenchmark {

    private val frame = IntArray(LEDS_COUNT)
    private val solidColor = SolidColorGenerator(0x805C1E)
    private val blink = BlinkGenerator()
    private val gradient = GradientGenerator()
    private val randomColor = RandomColorGenerator()

    @Benchmark
    fun solidColor(): IntArray {
        solidColor.generate(frame)
        return frame
    }

    @Benchmark
    fun blink(): IntArray {
        blink.generate(frame)
        return frame
    }

    @Benchmark
    fun gradient(): IntArray {
        gradient.generate(frame)
        return frame
    }

    @Benchmark
    fun randomColor(): IntArray {
        randomColor.generate(frame)
        return frame
    }

    private companion object {
        const val LEDS_COUNT = 94
    }
}
