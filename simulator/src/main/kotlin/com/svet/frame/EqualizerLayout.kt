package com.svet.frame

import java.awt.Rectangle
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Раскладка эквалайзера: столбцы одинаковых квадратов, равномерно распределённые по ширине свободной области.
 *
 * Размер квадрата определяется шириной области, количество строк - сколько таких квадратов помещается
 * по высоте. На широких экранах квадрат уменьшается, чтобы строк было не меньше [MIN_ROWS].
 *
 * @param columns количество столбцов
 * @param area свободная область экрана в экранных координатах
 * @property rows количество квадратов в столбце
 * @property cells квадраты в экранных координатах по столбцам слева направо, внутри столбца снизу вверх
 */
class EqualizerLayout(columns: Int, area: Rectangle) {

    private val gap = max(MIN_GAP, minOf(area.width, area.height) / GAP_DIVIDER)

    private val cellSize = minOf(
        (area.width - (columns + 1) * gap) / columns,
        (area.height - (MIN_ROWS + 1) * gap) / MIN_ROWS
    ).coerceAtLeast(1)

    val rows: Int = max(1, (area.height - gap) / (cellSize + gap))

    val cells: Array<Rectangle>

    init {
        val columnGap = (area.width - columns * cellSize).toDouble() / (columns + 1)
        val bottom = area.y + area.height - gap - cellSize

        cells = Array(columns * rows) { i ->
            val column = i / rows
            val row = i % rows
            val x = area.x + (columnGap * (column + 1) + cellSize * column).roundToInt()
            Rectangle(x, bottom - row * (cellSize + gap), cellSize, cellSize)
        }
    }

    /**
     * @property MIN_ROWS наименьшее количество квадратов в столбце
     * @property MIN_GAP наименьший зазор между квадратами
     * @property GAP_DIVIDER зазор равен меньшей стороне области, делённой на это число
     */
    private companion object {
        const val MIN_ROWS = 8
        const val MIN_GAP = 2
        const val GAP_DIVIDER = 200
    }
}
