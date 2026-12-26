package com.svet.engine

import java.awt.Color
import kotlin.math.roundToInt

/**
 * Эквалайзер в стиле WinAmp: столбец на каждую полосу, высота столбца соответствует уровню.
 *
 * Кадр хранится по столбцам слева направо (от басов к высоким), внутри столбца снизу вверх:
 * индекс ячейки равен `столбец * rows + строка`. Цвет зависит только от строки: от зелёного внизу
 * до красного вверху. Погашенная ячейка равна 0.
 *
 * @param rows количество ячеек в столбце
 */
class EqualizerVisualizer(private val rows: Int) : SpectrumRenderer {

    private val rowColors = IntArray(rows) { row ->
        val height = if (rows > 1) row.toFloat() / (rows - 1) else 0f
        Color.HSBtoRGB(GREEN_HUE * (1 - height), 1f, 1f) and 0xFFFFFF
    }

    override fun render(levels: FloatArray, frame: IntArray) {
        for (column in levels.indices) {
            val lit = (levels[column] * rows).roundToInt()
            val offset = column * rows
            for (row in 0 until rows) {
                frame[offset + row] = if (row < lit) rowColors[row] else 0
            }
        }
    }

    private companion object {
        const val GREEN_HUE = 1f / 3
    }
}
