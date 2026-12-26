package com.svet.frame

import com.svet.config.CaptureConfig
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Раскладка светодиодов по периметру свободной области экрана для режима цветомузыки.
 *
 * Все прямоугольники одного размера: ширина как у верхнего ряда, высота как у боковых сторон.
 * Крайние прямоугольники верхней и боковых сторон прижаты к их границам, остальные распределены между ними
 * равномерно. Нижние ряды идут от углов с тем же шагом, что и верхний, поэтому вырез между ними может быть шире
 * заданного в конфигурации.
 *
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

        // боковая сторона занимает высоту между верхним и нижним рядами
        val sideCount = max(config.leftCount, config.rightCount)
        val cellHeight = ((height - (sideCount + 1) * gap) / (sideCount + 2)).coerceAtLeast(1)

        // ширина по верхнему ряду; уменьшается, только если нижние ряды с ней не помещаются
        val cellWidth = minOf(
            cellLength(width, config.topCount),
            cellLength(bottomWidth, config.bottomCountL),
            cellLength(bottomWidth, config.bottomCountR)
        ).takeIf { it != Int.MAX_VALUE }?.coerceAtLeast(1) ?: cellHeight

        val bottom = top + height - cellHeight
        val right = left + width - cellWidth
        val sideTop = top + cellHeight + gap
        val sideHeight = height - 2 * (cellHeight + gap)

        val result = ArrayList<Rectangle>(config.positions.size)

        fun addHorizontal(offset: Int, y: Int) {
            result.add(Rectangle(left + offset, y, cellWidth, cellHeight))
        }

        fun addVertical(count: Int, index: Int, x: Int) {
            val y = sideTop + cellOffset(sideHeight, cellHeight, count, index)
            result.add(Rectangle(x, y, cellWidth, cellHeight))
        }

        // шаг верхнего ряда
        val topStep =
            if (config.topCount > 1) (width - cellWidth).toDouble() / (config.topCount - 1)
            else Double.MAX_VALUE

        // шаг нижнего ряда как у верхнего; меньше, только если ряд не помещается в свою половину
        fun bottomStep(count: Int): Double =
            if (count > 1) minOf(topStep, (bottomWidth - cellWidth).toDouble() / (count - 1)) else 0.0

        val bottomStepL = bottomStep(config.bottomCountL)
        val bottomStepR = bottomStep(config.bottomCountR)

        // снизу слева, от центра к краю
        for (i in config.bottomCountL - 1 downTo 0) {
            addHorizontal((i * bottomStepL).roundToInt(), bottom)
        }
        // слева, снизу вверх
        for (i in config.leftCount - 1 downTo 0) {
            addVertical(config.leftCount, i, left)
        }
        // сверху, слева направо
        for (i in 0 until config.topCount) {
            addHorizontal(cellOffset(width, cellWidth, config.topCount, i), top)
        }
        // справа, сверху вниз
        for (i in 0 until config.rightCount) {
            addVertical(config.rightCount, i, right)
        }
        // снизу справа, от края к центру; отсчёт от правого угла
        for (i in config.bottomCountR - 1 downTo 0) {
            val fromCorner = config.bottomCountR - 1 - i
            addHorizontal((width - cellWidth - fromCorner * bottomStepR).roundToInt(), bottom)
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

    /** Наибольший размер прямоугольника, при котором [count] штук помещаются на стороне длиной [length]. */
    private fun cellLength(length: Int, count: Int): Int =
        if (count > 0) (length - (count - 1) * gap) / count else Int.MAX_VALUE

    /**
     * Смещение прямоугольника [index] от начала стороны: свободное место делится на зазоры поровну.
     * Единственный прямоугольник ставится по центру.
     */
    private fun cellOffset(length: Int, size: Int, count: Int, index: Int): Int =
        if (count > 1) (index * (length - size).toDouble() / (count - 1)).roundToInt()
        else (length - size) / 2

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
