package com.svet.frame

import com.svet.config.CaptureConfig
import com.svet.enums.OutputDirection
import com.svet.layout.PerimeterLayout
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import kotlin.math.max

/**
 * Раскладка светодиодов по периметру свободной области экрана для режима цветомузыки.
 *
 * Геометрию задаёт [PerimeterLayout], здесь добавляются отступ от краёв области и полосы окон предпросмотра.
 *
 * @param config количество светодиодов по сторонам и направление ленты
 * @param area свободная область экрана в экранных координатах
 * @property cells прямоугольники светодиодов в экранных координатах, индекс равен номеру светодиода
 * @property strips полосы вдоль краёв, охватывающие светодиоды вместе с рамками; внизу две, между ними вырез
 */
class MusicLayout(config: CaptureConfig, area: Rectangle) {

    val cells: Array<Rectangle>

    val strips: List<Rectangle>

    init {
        val clockwise = config.outputDirection == OutputDirection.CLOCKWISE
        cells = PerimeterLayout.build(
            area = area,
            topCount = config.topCount,
            leftCount = config.leftCount,
            rightCount = config.rightCount,
            bottomCountL = config.bottomCountL,
            bottomCountR = config.bottomCountR,
            clockwise = clockwise,
            edgeMargin = max(MIN_GAP, minOf(area.width, area.height) / GAP_DIVIDER)
        ).toTypedArray()

        require(cells.size == config.positions.size) {
            "LEDs count by sides ${cells.size} differs from capture regions count ${config.positions.size}"
        }

        // стороны в порядке светодиодов на ленте
        val counts = listOf(
            config.bottomCountL, config.leftCount, config.topCount, config.rightCount, config.bottomCountR
        )
        var offset = 0
        strips = (if (clockwise) counts else counts.asReversed()).mapNotNull { count ->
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

    /**
     * @property MIN_GAP наименьший отступ от краёв области
     * @property GAP_DIVIDER отступ равен меньшей стороне области, делённой на это число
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
