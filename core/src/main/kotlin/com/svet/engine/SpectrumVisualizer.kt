package com.svet.engine

import java.awt.Color
import kotlin.math.min

/**
 * Раскладка спектра по ленте: симметрично, басы снизу по центру, высокие сверху.
 *
 * Лента начинается и заканчивается снизу по центру. Цвет зависит от частоты (от красного на басах
 * до фиолетового на высоких), яркость - от уровня.
 *
 * @param ledsCount количество светодиодов
 */
class SpectrumVisualizer(private val ledsCount: Int) : SpectrumRenderer {

    /** Положение светодиода в спектре: 0 - самые низкие частоты, 1 - самые высокие. */
    private val positions = FloatArray(ledsCount) { i ->
        val distance = min(i, ledsCount - 1 - i)
        min(1f, distance.toFloat() / maxOf(1, ledsCount / 2 - 1))
    }
    private val colors = IntArray(ledsCount) { i ->
        Color.HSBtoRGB(positions[i] * MAX_HUE, 1f, 1f) and 0xFFFFFF
    }

    /**
     * @param levels уровни полос 0..1 от низких частот к высоким
     * @param frame кадр длиной [ledsCount]
     */
    override fun render(levels: FloatArray, frame: IntArray) {
        val lastBand = levels.size - 1
        for (i in 0 until ledsCount) {
            val bandPosition = positions[i] * lastBand
            val band = bandPosition.toInt()
            val next = min(band + 1, lastBand)
            val level = levels[band] + (levels[next] - levels[band]) * (bandPosition - band)
            // квадрат уровня делает перепады заметнее
            frame[i] = dim(colors[i], level * level)
        }
    }

    private fun dim(color: Int, brightness: Float): Int {
        val red = (((color shr 16) and 0xFF) * brightness).toInt()
        val green = (((color shr 8) and 0xFF) * brightness).toInt()
        val blue = ((color and 0xFF) * brightness).toInt()
        return (red shl 16) or (green shl 8) or blue
    }

    private companion object {
        const val MAX_HUE = 0.75f
    }
}
