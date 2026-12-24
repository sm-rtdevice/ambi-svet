package com.svet.frame

import com.svet.config.CaptureConfig
import io.github.oshai.kotlinlogging.KotlinLogging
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

private val log = KotlinLogging.logger {}

/**
 * Предпросмотр ленты: цвета светодиодов на экране.
 *
 * @param captureConfig конфигурация областей захвата
 * @param showCaptureRegions true - прозрачный фон, рамки областей захвата и цвета светодиодов рядом с ними
 * (режим захвата экрана), false - чёрный фон и только светодиоды по периметру свободной области экрана
 * (режим цветомузыки)
 */
class CaptureConfigPanel internal constructor(
    private val captureConfig: CaptureConfig,
    private val showCaptureRegions: Boolean
) : JPanel() {

    private val verticalFontAlignCorrection = 3
    private val colors = IntArray(captureConfig.positions.size)
    private val paintColors = IntArray(captureConfig.positions.size)
    private val musicLayout: MusicLayout? = if (showCaptureRegions) null else createMusicLayout()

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

    private fun createMusicLayout(): MusicLayout {
        val area = MusicLayout.usableScreenArea()
        log.info { "Usable screen area: x=${area.x}, y=${area.y}, ${area.width}x${area.height}" }
        return MusicLayout(captureConfig, area)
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

        // области заданы в координатах экрана, а окно может начинаться не с (0, 0)
        val origin = locationOnScreen
        g2D.translate(-origin.x, -origin.y)

        synchronized(colors) {
            colors.copyInto(paintColors)
        }

        val layout = musicLayout
        if (layout == null) {
            g2D.paint = Color.RED
            drawGridLines(g2D)
            drawCaptureColoredRegions(g2D)
        } else {
            drawMusicRegions(g2D, layout)
        }

        g2D.dispose()
        return buffer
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
