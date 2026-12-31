package com.svet.layout

import java.awt.Rectangle
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Раскладка прямоугольников светодиодов по периметру области экрана.
 * Используется захватом экрана (области захвата) и цветомузыкой (предпросмотр).
 *
 * Порядок элементов по часовой стрелке (вид на экран спереди): низ слева от центра к углу,
 * левая сторона снизу вверх, верх слева направо, правая сторона сверху вниз,
 * низ справа от угла к центру. Против часовой стрелки тот же список идёт в обратном порядке.
 *
 * Все прямоугольники одного размера. Нижние ряды идут от углов с шагом верхнего ряда,
 * поэтому вырез по центру определяется отсутствующими светодиодами.
 */
object PerimeterLayout {

    private const val GAP_DIVIDER = 200

    /**
     * Строит прямоугольники в порядке светодиодов на ленте.
     *
     * @param area область экрана, по периметру которой идёт раскладка
     * @param topCount количество светодиодов сверху
     * @param leftCount количество светодиодов слева
     * @param rightCount количество светодиодов справа
     * @param bottomCountL количество светодиодов снизу слева
     * @param bottomCountR количество светодиодов снизу справа
     * @param clockwise направление ленты по часовой стрелке
     * @param edgeMargin отступ от краёв области в пикселях
     * @param regionWidth ширина прямоугольника, null - вычислить
     * @param regionHeight высота прямоугольника, null - вычислить
     */
    fun build(
        area: Rectangle,
        topCount: Int,
        leftCount: Int,
        rightCount: Int,
        bottomCountL: Int,
        bottomCountR: Int,
        clockwise: Boolean = true,
        edgeMargin: Int = 0,
        regionWidth: Int? = null,
        regionHeight: Int? = null
    ): List<Rectangle> {
        require(minOf(topCount, leftCount, rightCount, bottomCountL, bottomCountR) >= 0) {
            "LED counts must not be negative"
        }
        require(edgeMargin >= 0) { "edgeMargin must not be negative: $edgeMargin" }

        val left = area.x + edgeMargin
        val top = area.y + edgeMargin
        val width = area.width - 2 * edgeMargin
        val height = area.height - 2 * edgeMargin
        require(width > 0 && height > 0) { "edgeMargin $edgeMargin leaves no free area" }

        val gap = (area.height / GAP_DIVIDER).coerceAtLeast(1)
        val half = (width - gap) / 2
        val cellWidth = regionWidth ?: minOf(
            fit(width, topCount, gap),
            fit(half, bottomCountL, gap),
            fit(half, bottomCountR, gap)
        )
        // Боковые стороны располагаются между верхним и нижним рядами.
        val sideCount = maxOf(leftCount, rightCount)
        val cellHeight = regionHeight
            ?: ((height - (sideCount + 1) * gap) / (sideCount + 2)).coerceAtLeast(1)
        require(cellWidth in 1..width && cellHeight in 1..height) {
            "Region ${cellWidth}x$cellHeight does not fit into ${width}x$height"
        }

        val topStep = step(width - cellWidth, topCount)
        val bottomStepL = bottomStep(topStep, half - cellWidth, bottomCountL)
        val bottomStepR = bottomStep(topStep, half - cellWidth, bottomCountR)

        val rightX = left + width - cellWidth
        val bottomY = top + height - cellHeight
        val sideFirstY = top + cellHeight + gap
        val sideSpan = (height - 3 * cellHeight - 2 * gap).coerceAtLeast(0)

        val result = ArrayList<Rectangle>(topCount + leftCount + rightCount + bottomCountL + bottomCountR)
        fun add(x: Int, y: Int) {
            result.add(Rectangle(x, y, cellWidth, cellHeight))
        }

        for (i in bottomCountL - 1 downTo 0) {
            add(left + (i * bottomStepL).roundToInt(), bottomY)
        }
        for (i in leftCount - 1 downTo 0) {
            add(left, sideFirstY + sideOffset(i, leftCount, sideSpan))
        }
        for (i in 0 until topCount) {
            add(left + (i * topStep).roundToInt(), top)
        }
        for (i in 0 until rightCount) {
            add(rightX, sideFirstY + sideOffset(i, rightCount, sideSpan))
        }
        for (i in 0 until bottomCountR) {
            add(rightX - (i * bottomStepR).roundToInt(), bottomY)
        }

        if (!clockwise) result.reverse()
        return result
    }

    private fun fit(length: Int, count: Int, gap: Int): Int =
        if (count == 0) length else ((length - (count - 1) * gap) / count).coerceAtLeast(1)

    private fun step(span: Int, count: Int): Double =
        if (count > 1) span.toDouble() / (count - 1) else 0.0

    private fun bottomStep(topStep: Double, span: Int, count: Int): Double {
        if (count <= 1) return 0.0
        val limit = step(span.coerceAtLeast(0), count)
        return if (topStep > 0.0) min(topStep, limit) else limit
    }

    private fun sideOffset(index: Int, count: Int, span: Int): Int =
        if (count > 1) (index * step(span, count)).roundToInt() else span / 2
}
