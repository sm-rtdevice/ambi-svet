package com.svet.frame

import com.svet.config.CaptureConfig
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Раскладка светодиодов по периметру свободной области экрана для режима цветомузыки.
 * @param config количество светодиодов по сторонам и ширина выреза снизу
 * @param area свободная область экрана в экранных координатах
 * @property cells прямоугольники светодиодов в экранных координатах, индекс равен номеру светодиода
 * @property strips полосы вдоль краёв, охватывающие светодиоды вместе с рамками; внизу две, между ними вырез
 */
class MusicLayout(config: CaptureConfig, area: Rectangle) {

    private val gap = max(MIN_GAP, minOf(area.width, area.height) / GAP_DIVIDER)

    val cells: Array<Rectangle>

    val strips: List<Rectangle>

    init {
        val left = area.x + gap
        val top = area.y + gap
        val width = area.width - 2 * gap
        val height = area.height - 2 * gap

        // вырез снизу по центру пропорционален заданному в конфигурации
        val cutout = max(gap, config.bottomCutout * area.width / config.width)
        val bottomWidth = (width - cutout) / 2

        val sideCount = max(config.leftCount, config.rightCount)
        val thickness = minOf(
            // боковая сторона занимает высоту между верхним и нижним рядами
            (height - (sideCount + 1) * gap) / (sideCount + 2),
            cellLength(width, config.topCount),
            cellLength(bottomWidth, config.bottomCountL),
            cellLength(bottomWidth, config.bottomCountR)
        ).coerceAtLeast(1)

        val bottom = top + height - thickness
        val right = left + width - thickness
        val sideTop = top + thickness + gap
        val sideHeight = height - 2 * (thickness + gap)

        val result = ArrayList<Rectangle>(config.positions.size)

        // снизу слева, от центра к краю
        for (i in config.bottomCountL - 1 downTo 0) {
            result.add(horizontalCell(left, bottomWidth, config.bottomCountL, i, bottom, thickness))
        }
        // слева, снизу вверх
        for (i in config.leftCount - 1 downTo 0) {
            result.add(verticalCell(sideTop, sideHeight, config.leftCount, i, left, thickness))
        }
        // сверху, слева направо
        for (i in 0 until config.topCount) {
            result.add(horizontalCell(left, width, config.topCount, i, top, thickness))
        }
        // справа, сверху вниз
        for (i in 0 until config.rightCount) {
            result.add(verticalCell(sideTop, sideHeight, config.rightCount, i, right, thickness))
        }
        // снизу справа, от края к центру
        val bottomRightStart = left + width - bottomWidth
        for (i in config.bottomCountR - 1 downTo 0) {
            result.add(horizontalCell(bottomRightStart, bottomWidth, config.bottomCountR, i, bottom, thickness))
        }

        require(result.size == config.positions.size) {
            "LEDs count by sides ${result.size} differs from capture regions count ${config.positions.size}"
        }
        cells = result.toTypedArray()

        var offset = 0
        strips = listOf(
            config.bottomCountL, config.leftCount, config.topCount, config.rightCount, config.bottomCountR
        ).mapNotNull { count ->
            val from = offset
            offset += count
            if (count > 0) bounds(from, offset, config.border) else null
        }
    }

    private fun bounds(from: Int, to: Int, border: Int): Rectangle {
        val bounds = Rectangle(cells[from])
        for (i in from + 1 until to) {
            bounds.add(cells[i])
        }
        bounds.grow(border, border)
        return bounds
    }

    private fun cellLength(length: Int, count: Int): Int =
        if (count > 0) (length - (count - 1) * gap) / count else Int.MAX_VALUE

    /** Смещение прямоугольника [index] от начала стороны: остаток от деления распределяется равномерно. */
    private fun cellStart(length: Int, count: Int, index: Int): Int =
        (index * (length + gap).toDouble() / count).roundToInt()

    private fun horizontalCell(start: Int, length: Int, count: Int, index: Int, y: Int, thickness: Int): Rectangle {
        val from = cellStart(length, count, index)
        return Rectangle(start + from, y, cellStart(length, count, index + 1) - from - gap, thickness)
    }

    private fun verticalCell(start: Int, length: Int, count: Int, index: Int, x: Int, thickness: Int): Rectangle {
        val from = cellStart(length, count, index)
        return Rectangle(x, start + from, thickness, cellStart(length, count, index + 1) - from - gap)
    }

    /**
     * @property MIN_GAP наименьший зазор между прямоугольниками
     * @property GAP_DIVIDER зазор равен меньшей стороне области, делённой на это число
     */
    companion object {
        private const val MIN_GAP = 2
        private const val GAP_DIVIDER = 200

        /**
         * @return область основного экрана без системных элементов: строки меню и Dock, панели задач,
         * верхней панели
         */
        fun usableScreenArea(): Rectangle {
            val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
            val bounds = screen.bounds
            val insets = Toolkit.getDefaultToolkit().getScreenInsets(screen)
            return Rectangle(
                bounds.x + insets.left,
                bounds.y + insets.top,
                bounds.width - insets.left - insets.right,
                bounds.height - insets.top - insets.bottom
            )
        }
    }
}
