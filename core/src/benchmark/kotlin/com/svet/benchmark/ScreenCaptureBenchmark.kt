package com.svet.benchmark

import com.svet.source.RobotScreenSource
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.image.BufferedImage

/**
 * Время захвата экрана. Результат зависит от ОС, разрешения и масштаба экрана.
 *
 * - [capturer]: то, что делает конвейер (захват всего экрана и получение массива пикселей);
 * - [fullScreen]: только [Robot], разница с [capturer] - цена получения массива;
 * - [edgeStrips]: четыре полосы по краям вместо всего экрана;
 * - [singleRegion]: одна область 50x50, показывает постоянные накладные расходы вызова.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
class ScreenCaptureBenchmark {

    private lateinit var robot: Robot
    private lateinit var screenSource: RobotScreenSource
    private lateinit var screen: Rectangle
    private lateinit var region: Rectangle
    private lateinit var strips: Array<Rectangle>

    @Setup
    fun setup() {
        robot = Robot()
        screenSource = RobotScreenSource()
        screen = Rectangle(Toolkit.getDefaultToolkit().screenSize)
        region = Rectangle(0, 0, REGION_SIZE, REGION_SIZE)
        strips = arrayOf(
            Rectangle(0, 0, screen.width, REGION_SIZE),
            Rectangle(0, screen.height - REGION_SIZE, screen.width, REGION_SIZE),
            Rectangle(0, 0, REGION_SIZE, screen.height),
            Rectangle(screen.width - REGION_SIZE, 0, REGION_SIZE, screen.height)
        )
        println("Screen size: ${screen.width}x${screen.height}")
    }

    @Benchmark
    fun capturer(): IntArray = screenSource.capture()

    @Benchmark
    fun fullScreen(): BufferedImage = robot.createScreenCapture(screen)

    @Benchmark
    fun edgeStrips(): Int {
        var height = 0
        for (strip in strips) {
            height += robot.createScreenCapture(strip).height
        }
        return height
    }

    @Benchmark
    fun singleRegion(): BufferedImage = robot.createScreenCapture(region)

    private companion object {
        const val REGION_SIZE = 50
    }
}
