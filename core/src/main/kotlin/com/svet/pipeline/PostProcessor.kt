package com.svet.pipeline

import com.svet.config.OutputConfig
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Обработка кадра перед выводом: сглаживание (EMA), яркость, гамма.
 * Значения по умолчанию оставляют кадр без изменений.
 *
 * @param size количество светодиодов
 * @param smoothing доля нового кадра в EMA, (0..1]; 1 отключает сглаживание
 * @param brightness яркость, 0..1
 * @param gamma показатель гамма-коррекции, больше 0
 */
class PostProcessor(
    size: Int,
    private val smoothing: Float = 1f,
    brightness: Double = 1.0,
    gamma: Double = 1.0
) {

    private val table = IntArray(256) { value ->
        ((value * brightness / 255.0).pow(gamma) * 255.0).roundToInt().coerceIn(0, 255)
    }
    private val history = FloatArray(size * 3)
    private val output = IntArray(size)

    /**
     * @param size количество светодиодов
     * @param config настройки вывода
     */
    constructor(size: Int, config: OutputConfig) : this(
        size,
        config.smoothing.toFloat(),
        config.brightness,
        config.gamma
    )

    /**
     * @param frame входной кадр, не изменяется
     * @return обработанный кадр; массив действителен до следующего вызова
     */
    fun process(frame: IntArray): IntArray {
        for (i in output.indices) {
            val color = frame[i]
            val red = smooth(3 * i, (color shr 16) and 0xFF)
            val green = smooth(3 * i + 1, (color shr 8) and 0xFF)
            val blue = smooth(3 * i + 2, color and 0xFF)
            output[i] = (table[red] shl 16) or (table[green] shl 8) or table[blue]
        }
        return output
    }

    private fun smooth(channel: Int, value: Int): Int {
        history[channel] += (value - history[channel]) * smoothing
        return history[channel].roundToInt()
    }
}
