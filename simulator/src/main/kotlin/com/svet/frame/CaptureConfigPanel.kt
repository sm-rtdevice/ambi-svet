package com.svet.frame

import com.svet.config.StripConfig
import com.svet.enums.OutputDirection
import com.svet.layout.CaptureLayout
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics2D

/**
 * Предпросмотр ленты: цвета светодиодов на экране. Задаётся ровно одна из раскладок. Фон прозрачный.
 *
 * @param strip светодиодная лента
 * @param captureLayout режим захвата экрана: рамки областей захвата и цвета светодиодов рядом с ними
 * @param musicLayout режим цветомузыки: только светодиоды по периметру
 */
class CaptureConfigPanel internal constructor(
    private val strip: StripConfig,
    private val captureLayout: CaptureLayout? = null,
    private val musicLayout: MusicLayout? = null
) : PreviewPanel(strip.ledsCount) {

    /** Цвета кадра, который сейчас рисуется. */
    private var paintColors = IntArray(0)

    init {
        this.preferredSize = Dimension(640, 480)
    }

    override fun draw(g2D: Graphics2D, frame: IntArray) {
        paintColors = frame
        g2D.stroke = BasicStroke(MusicLayout.BORDER.toFloat())

        val music = musicLayout
        if (music == null) {
            val capture = requireNotNull(captureLayout)
            g2D.paint = Color.RED
            drawGridLines(g2D, capture)
            drawCaptureColoredRegions(g2D, capture)
        } else {
            drawMusicRegions(g2D, music)
        }
    }

    private fun drawMusicRegions(g2D: Graphics2D, layout: MusicLayout) {
        for (i in layout.cells.indices) {
            val cell = layout.cells[i]
            drawLed(g2D, i, cell.x, cell.y, cell.width, cell.height, Color.GRAY)
        }
    }

    private fun drawLed(
        g2D: Graphics2D, ledNumber: Int,
        x: Int, y: Int, ledWidth: Int, ledHeight: Int,
        numberColor: Color
    ) {
        val border = MusicLayout.BORDER

        // вокруг цвета светодиода
        g2D.paint = Color.green
        g2D.drawRect(x - border, y - border, ledWidth + border, ledHeight + border)

        // цвет светодиода
        g2D.paint = Color(paintColors[ledNumber])
        g2D.fillRect(x, y, ledWidth, ledHeight)

        // номер светодиода
        val ledNumberStr = (ledNumber).toString()
        g2D.paint = numberColor
        g2D.drawString(
            ledNumberStr,
            x - border + ledWidth / 2 - g2D.fontMetrics.stringWidth(ledNumberStr) / 2,
            y - border + ledHeight / 2 + FONT_ALIGN_CORRECTION
        )
    }

    private fun drawGridLines(g2D: Graphics2D, layout: CaptureLayout) {
        val x = layout.screenWidth / 2
        val y = layout.screenHeight / 2
        g2D.drawLine(x, 0, x, layout.screenHeight)
        g2D.drawLine(0, y, layout.screenWidth, y)
    }

    private fun drawCaptureColoredRegion(g2D: Graphics2D, layout: CaptureLayout, offset: Int, side: Side) {
        val border = MusicLayout.BORDER

        for (i in 0 until side.count) {

            val ledNumber = i + offset
            (val x1 = x, val y1 = y) = layout.positions[ledNumber]

            // вокруг области захвата
            g2D.paint = Color.RED
            g2D.drawRect(x1 - border, y1 - border, layout.regionWidth + border, layout.regionHeight + border)

            drawLed(
                g2D, ledNumber,
                x1 + side.ox, y1 + side.oy,
                layout.regionWidth, layout.regionHeight,
                foreground
            )

            // соединительная линия
            g2D.paint = Color.YELLOW
            g2D.drawLine(
                x1 + side.lx1,
                y1 + side.ly1,
                x1 + side.lx2,
                y1 + side.ly2
            )
        }
    }

    private fun drawCaptureColoredRegions(g2D: Graphics2D, layout: CaptureLayout) {
        val border = MusicLayout.BORDER
        val ox = layout.regionWidth + SECTION
        val oy = layout.regionHeight + SECTION

        val vLineX = layout.regionWidth / 2
        val hLineY = layout.regionHeight / 2

        // стороны по часовой стрелке, начиная снизу слева
        val sides = listOf(
            // снизу слева
            Side(strip.bottomCountL, 0, -oy, vLineX, -border, vLineX, -SECTION),
            // слева
            Side(
                strip.leftCount,
                ox, 0,
                layout.regionWidth, hLineY, layout.regionWidth + SECTION - border, hLineY
            ),
            // сверху
            Side(
                strip.topCount,
                0, oy,
                vLineX, layout.regionHeight, vLineX, SECTION + layout.regionHeight - border
            ),
            // справа
            Side(strip.rightCount, -ox, 0, -border, hLineY, -SECTION, hLineY),
            // снизу справа
            Side(strip.bottomCountR, 0, -oy, vLineX, -border, vLineX, -SECTION)
        )

        val clockwise = strip.outputDirection == OutputDirection.CLOCKWISE
        var offset = 0
        for (side in if (clockwise) sides else sides.asReversed()) {
            drawCaptureColoredRegion(g2D, layout, offset, side)
            offset += side.count
        }
    }

    /**
     * Отрисовка областей одной стороны экрана. Смещения заданы относительно левого верхнего угла области захвата.
     *
     * @param count количество светодиодов на стороне
     * @param ox смещение цвета светодиода по горизонтали
     * @param oy смещение цвета светодиода по вертикали
     * @param lx1 начало соединительной линии по горизонтали
     * @param ly1 начало соединительной линии по вертикали
     * @param lx2 конец соединительной линии по горизонтали
     * @param ly2 конец соединительной линии по вертикали
     */
    private class Side(
        val count: Int,
        val ox: Int,
        val oy: Int,
        val lx1: Int,
        val ly1: Int,
        val lx2: Int,
        val ly2: Int
    )

    /**
     * @property SECTION длина отрезка выносной линии
     * @property FONT_ALIGN_CORRECTION поправка положения номера по вертикали
     */
    private companion object {
        const val SECTION = 20
        const val FONT_ALIGN_CORRECTION = 3
    }

}
