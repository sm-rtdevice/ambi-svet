package com.svet.frame

import com.svet.config.CaptureConfig
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.math.ceil

/**
 * Предпросмотр ленты: цвета светодиодов рядом с соответствующими им местами экрана.
 *
 * @param captureConfig конфигурация областей захвата
 * @param showCaptureRegions true - прозрачный фон и рамки областей захвата (режим захвата экрана),
 * false - чёрный фон и только светодиоды (режим цветомузыки)
 */
class CaptureConfigPanel internal constructor(
    private val captureConfig: CaptureConfig,
    private val showCaptureRegions: Boolean
) : JPanel() {

    private val verticalFontAlignCorrection = 3
    private val colors = IntArray(captureConfig.positions.size)
    private val paintColors = IntArray(captureConfig.positions.size)

    @Volatile
    private var hasColors = false
    private var backBuffer: BufferedImage? = null

    /** Длительность последней перерисовки, мс. */
    @Volatile
    var repaintTime = 0L
        private set

    init {
        this.preferredSize = Dimension(640, 480)
        this.isOpaque = false
    }

    /**
     * Принимает новый кадр, можно вызывать из любого потока.
     *
     * @param frame цвета светодиодов 0xRRGGBB
     */
    fun showFrame(frame: IntArray) {
        synchronized(colors) {
            frame.copyInto(colors)
        }
        hasColors = true
        // перерисовывается всё окно, а не панель: так Swing не стирает его перед кадром
        SwingUtilities.getWindowAncestor(this)?.repaint()
    }

    override fun paint(graphics: Graphics) {
        if (!hasColors) return

        val start = System.currentTimeMillis()

        val screenGraphics = graphics.create() as Graphics2D

        // масштаб экрана (2.0 на Retina), чтобы линии и цифры оставались чёткими
        val scale = screenGraphics.transform.scaleX
        val frame = renderFrame(scale)

        // Src заменяет содержимое окна целиком, вместе с прозрачностью
        screenGraphics.composite = AlphaComposite.Src
        screenGraphics.drawImage(frame, 0, 0, width, height, null)
        screenGraphics.dispose()

        repaintTime = System.currentTimeMillis() - start
    }

    private fun renderFrame(scale: Double): BufferedImage {
        val bufferWidth = ceil(width * scale).toInt()
        val bufferHeight = ceil(height * scale).toInt()

        val buffer = backBuffer
            ?.takeIf { it.width == bufferWidth && it.height == bufferHeight }
            ?: BufferedImage(bufferWidth, bufferHeight, BufferedImage.TYPE_INT_ARGB_PRE).also { backBuffer = it }

        val g2D = buffer.createGraphics()

        if (showCaptureRegions) {
            // стираем предыдущий кадр до полной прозрачности
            g2D.composite = AlphaComposite.Clear
        } else {
            g2D.paint = Color.BLACK
            g2D.composite = AlphaComposite.Src
        }
        g2D.fillRect(0, 0, bufferWidth, bufferHeight)
        g2D.composite = AlphaComposite.SrcOver

        g2D.scale(scale, scale)
        g2D.font = font

        // области захвата заданы в координатах экрана, а окно может начинаться не с (0, 0)
        val origin = locationOnScreen
        g2D.translate(-origin.x, -origin.y)

        if (showCaptureRegions) {
            g2D.paint = Color.RED
            drawGridLines(g2D)
        }

        synchronized(colors) {
            colors.copyInto(paintColors)
        }
        drawCaptureColoredRegions(g2D)

        g2D.dispose()
        return buffer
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
            val position = captureConfig.positions[ledNumber]

            // вокруг области захвата
            if (showCaptureRegions) {
                g2D.paint = Color.RED
                g2D.drawRect(
                    position.x - captureConfig.border,
                    position.y - captureConfig.border,
                    captureConfig.captureRegionWidth + captureConfig.border,
                    captureConfig.captureRegionHeight + captureConfig.border
                )
            }

            // вокруг цвета светодиода
            g2D.paint = Color.green
            g2D.drawRect(
                position.x - captureConfig.border + ox,
                position.y - captureConfig.border + oy,
                captureConfig.captureRegionWidth + captureConfig.border,
                captureConfig.captureRegionHeight + captureConfig.border
            )

            // цвет светодиода
            g2D.paint = Color(paintColors[ledNumber])
            g2D.fillRect(
                position.x + ox,
                position.y + oy,
                captureConfig.captureRegionWidth,
                captureConfig.captureRegionHeight
            )

            // номер светодиода
            val ledNumberStr = (ledNumber).toString()
            g2D.paint = if (showCaptureRegions) foreground else Color.GRAY
            g2D.drawString(
                ledNumberStr,
                position.x - captureConfig.border + ox + captureConfig.captureRegionWidth / 2 - g2D.fontMetrics.stringWidth(ledNumberStr) / 2,
                position.y - captureConfig.border + oy + captureConfig.captureRegionHeight / 2 + verticalFontAlignCorrection
            )

            // соединительная линия
            if (showCaptureRegions) {
                g2D.paint = Color.YELLOW
                g2D.drawLine(
                    position.x + lx1,
                    position.y + ly1,
                    position.x + lx2,
                    position.y + ly2
                )
            }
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
