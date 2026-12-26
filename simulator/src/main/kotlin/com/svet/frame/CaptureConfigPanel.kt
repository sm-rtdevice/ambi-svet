package com.svet.frame

import com.svet.config.CaptureConfig
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics2D

/**
 * Предпросмотр ленты: цвета светодиодов на экране.
 *
 * @param captureConfig конфигурация областей захвата
 * @param musicLayout раскладка режима цветомузыки: только светодиоды по периметру; null - режим захвата экрана:
 * рамки областей захвата и цвета светодиодов рядом с ними. Фон в обоих режимах прозрачный
 */
class CaptureConfigPanel internal constructor(
    private val captureConfig: CaptureConfig,
    private val musicLayout: MusicLayout? = null
) : PreviewPanel(captureConfig.positions.size) {

    private val verticalFontAlignCorrection = 3

    /** Цвета кадра, который сейчас рисуется. */
    private var paintColors = IntArray(0)

    init {
        this.preferredSize = Dimension(640, 480)
    }

    override fun draw(g2D: Graphics2D, frame: IntArray) {
        paintColors = frame

        val layout = musicLayout
        if (layout == null) {
            g2D.paint = Color.RED
            drawGridLines(g2D)
            drawCaptureColoredRegions(g2D)
        } else {
            drawMusicRegions(g2D, layout)
        }
    }

    private fun drawMusicRegions(g2D: Graphics2D, layout: MusicLayout) {
        g2D.stroke = BasicStroke(captureConfig.border.toFloat())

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
        // вокруг цвета светодиода
        g2D.paint = Color.green
        g2D.drawRect(
            x - captureConfig.border,
            y - captureConfig.border,
            ledWidth + captureConfig.border,
            ledHeight + captureConfig.border
        )

        // цвет светодиода
        g2D.paint = Color(paintColors[ledNumber])
        g2D.fillRect(x, y, ledWidth, ledHeight)

        // номер светодиода
        val ledNumberStr = (ledNumber).toString()
        g2D.paint = numberColor
        g2D.drawString(
            ledNumberStr,
            x - captureConfig.border + ledWidth / 2 - g2D.fontMetrics.stringWidth(ledNumberStr) / 2,
            y - captureConfig.border + ledHeight / 2 + verticalFontAlignCorrection
        )
    }

    private fun drawGridLines(g2D: Graphics2D) {
        val x = captureConfig.width / 2
        val y = captureConfig.height / 2
        g2D.drawLine(x, 0, x, captureConfig.height)
        g2D.drawLine(0, y, captureConfig.width, y)
    }

    private fun drawCaptureColoredRegion(
        g2D: Graphics2D, offset: Int, areaNumLeds: Int,
        ox: Int, oy: Int,
        lx1: Int, ly1: Int, lx2: Int, ly2: Int
    ) {
        for (i in 0 until areaNumLeds) {

            val ledNumber = i + offset
            (val x1 = x, val y1 = y) = captureConfig.positions[ledNumber]

            // вокруг области захвата
            g2D.paint = Color.RED
            g2D.drawRect(
                x1 - captureConfig.border,
                y1 - captureConfig.border,
                captureConfig.captureRegionWidth + captureConfig.border,
                captureConfig.captureRegionHeight + captureConfig.border
            )

            drawLed(
                g2D, ledNumber,
                x1 + ox, y1 + oy,
                captureConfig.captureRegionWidth, captureConfig.captureRegionHeight,
                foreground
            )

            // соединительная линия
            g2D.paint = Color.YELLOW
            g2D.drawLine(
                x1 + lx1,
                y1 + ly1,
                x1 + lx2,
                y1 + ly2
            )
        }
    }

    private fun drawCaptureColoredRegions(g2D: Graphics2D) {
        g2D.stroke = BasicStroke(captureConfig.border.toFloat())

        val ox = captureConfig.captureRegionWidth + captureConfig.section
        val oy = captureConfig.captureRegionHeight + captureConfig.section

        val vLineX = captureConfig.captureRegionWidth / 2
        val hLineY = captureConfig.captureRegionHeight / 2

        // области захвата снизу слева
        var offset = 0
        drawCaptureColoredRegion(
            g2D, offset, captureConfig.bottomCountL,
            0, oy * (-1),
            vLineX, captureConfig.border * (-1), vLineX, captureConfig.section * (-1)
        )

        // области захвата слева
        offset += captureConfig.bottomCountL
        drawCaptureColoredRegion(
            g2D, offset, captureConfig.leftCount,
            ox, 0,
            captureConfig.captureRegionWidth, hLineY, captureConfig.captureRegionWidth + captureConfig.section - captureConfig.border, hLineY
        )

        // области захвата сверху
        offset += captureConfig.leftCount
        drawCaptureColoredRegion(
            g2D, offset, captureConfig.topCount,
            0, oy,
            vLineX, captureConfig.captureRegionHeight, vLineX, captureConfig.section + captureConfig.captureRegionHeight - captureConfig.border
        )

        // области захвата справа
        offset += captureConfig.topCount
        drawCaptureColoredRegion(
            g2D, offset, captureConfig.rightCount,
            ox * (-1), 0,
            (captureConfig.border) * (-1), hLineY, captureConfig.section * (-1), hLineY
        )

        // области захвата снизу справа
        offset += captureConfig.rightCount
        drawCaptureColoredRegion(
            g2D, offset, captureConfig.bottomCountR, 0, oy * (-1),
            vLineX, captureConfig.border * (-1), vLineX, captureConfig.section * (-1)
        )
    }

}
