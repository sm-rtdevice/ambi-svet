package com.svet.benchmark

import com.svet.enums.CaptureMethod
import com.svet.source.ScreenSource
import com.svet.source.ScreenSources
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.TearDown
import java.awt.Color
import java.util.concurrent.locks.LockSupport
import javax.swing.JPanel
import javax.swing.JWindow
import javax.swing.SwingUtilities
import javax.swing.Timer

/**
 * Время нативного захвата экрана.
 *
 * - [nextFrame]: время до следующего нового кадра, сравнивается с `ScreenCaptureBenchmark.capturer`
 *   (там каждый захват даёт новый кадр);
 * - [latestFrame]: цена вызова [ScreenSource.capture] для конвейера, нового кадра обычно нет.
 *
 * Нативный захват отдаёт кадры только при изменении экрана, поэтому на время замера в углу экрана мигает
 * окно. Его не нужно перекрывать. Результат [nextFrame] не может быть меньше периода [targetFps]
 * и периода обновления монитора.
 *
 * На Linux (Wayland) в диалоге портала нужно выбрать монитор, на котором мигает окно.
 *
 * @property targetFps наибольшая частота кадров, запрошенная у источника
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
class NativeScreenCaptureBenchmark {

    @Param("30", "60", "120")
    var targetFps = 30

    private lateinit var source: ScreenSource
    private lateinit var window: JWindow
    private lateinit var animation: Timer

    @Setup
    fun setup() {
        SwingUtilities.invokeAndWait { startAnimation() }
        source = ScreenSources.open(CaptureMethod.NATIVE, fps = targetFps)
        println("Native capture: ${source.name}, frame ${source.width}x${source.height}, target $targetFps fps")
    }

    @TearDown
    fun tearDown() {
        source.close()
        SwingUtilities.invokeAndWait {
            animation.stop()
            window.dispose()
        }
    }

    @Benchmark
    fun nextFrame(): IntArray {
        val previous = source.frameNumber
        val deadline = System.nanoTime() + FRAME_TIMEOUT_NANOS
        var pixels = source.capture()
        while (source.frameNumber == previous) {
            check(System.nanoTime() < deadline) { "No new frames: the screen does not change" }
            LockSupport.parkNanos(POLL_NANOS)
            pixels = source.capture()
        }
        return pixels
    }

    @Benchmark
    fun latestFrame(): IntArray = source.capture()

    private fun startAnimation() {
        val panel = JPanel()
        window = JWindow().apply {
            contentPane = panel
            setBounds(0, 0, WINDOW_SIZE, WINDOW_SIZE)
            isAlwaysOnTop = true
            isVisible = true
        }
        var white = false
        animation = Timer(ANIMATION_DELAY_MILLIS) {
            white = !white
            panel.background = if (white) Color.WHITE else Color.BLACK
            panel.paintImmediately(0, 0, panel.width, panel.height)
            panel.toolkit.sync()
        }
        animation.start()
    }

    private companion object {
        const val WINDOW_SIZE = 200
        const val ANIMATION_DELAY_MILLIS = 4
        const val POLL_NANOS = 200_000L
        const val FRAME_TIMEOUT_NANOS = 2_000_000_000L
    }
}
