package com.svet.frame

import com.svet.config.SvetConfig
import com.svet.engine.AmbilightEngine
import com.svet.source.ScreenCapturer
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.event.ActionEvent
import java.awt.event.ActionListener
import java.awt.image.BufferedImage
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.math.ceil

class CaptureConfigPanel internal constructor() : JPanel(), ActionListener {

    private val captureConfig = SvetConfig.captureConfig()
    private val verticalFontAlignCorrection = 3
    private val capturer = ScreenCapturer()
    private val engine = AmbilightEngine(captureConfig)
    val timer: Timer = Timer(16, this)
    private var fpsTime = System.currentTimeMillis()
    private var captureTime = 0L

    private val colors = IntArray(captureConfig.positions.size)
    private var hasColors = false
    private var backBuffer: BufferedImage? = null

    init {
        this.preferredSize = Dimension(640, 480)
        this.isOpaque = false
        timer.start()
    }

    override fun actionPerformed(e: ActionEvent?) {
        if (e?.source == timer) {
            // захват до перерисовки: окно не остаётся пустым, пока делается снимок экрана
            val captureStart = System.currentTimeMillis()
            engine.process(capturer.capture(), colors)
            hasColors = true
            captureTime = System.currentTimeMillis() - captureStart
            // перерисовывается всё окно, а не панель: так Swing не стирает его перед кадром
            SwingUtilities.getWindowAncestor(this)?.repaint()
        }
    }

    override fun paint(graphics: Graphics) {
        if (!hasColors) return

        val repaintTime = System.currentTimeMillis()

        val screenGraphics = graphics.create() as Graphics2D

        // масштаб экрана (2.0 на Retina), чтобы линии и цифры оставались чёткими
        val scale = screenGraphics.transform.scaleX
        val frame = renderFrame(scale)

        // Src заменяет содержимое окна целиком, вместе с прозрачностью
        screenGraphics.composite = AlphaComposite.Src
        screenGraphics.drawImage(frame, 0, 0, width, height, null)
        screenGraphics.dispose()

        printStats(System.currentTimeMillis() - repaintTime)
    }

    // все показатели одной строкой, чтобы надписи не перетирали друг друга
    private fun printStats(repaintTime: Long) {
        val now = System.currentTimeMillis()
        val fps = 1000L / maxOf(1L, now - fpsTime)
        fpsTime = now

        // padEnd стирает хвост предыдущей, более длинной строки
        print("\rcapture: $captureTime ms | repaint: $repaintTime ms | FPS: $fps".padEnd(60))
    }

    private fun renderFrame(scale: Double): BufferedImage {
        val bufferWidth = ceil(width * scale).toInt()
        val bufferHeight = ceil(height * scale).toInt()

        val buffer = backBuffer
            ?.takeIf { it.width == bufferWidth && it.height == bufferHeight }
            ?: BufferedImage(bufferWidth, bufferHeight, BufferedImage.TYPE_INT_ARGB_PRE).also { backBuffer = it }

        val g2D = buffer.createGraphics()

        // стираем предыдущий кадр до полной прозрачности
        g2D.composite = AlphaComposite.Clear
        g2D.fillRect(0, 0, bufferWidth, bufferHeight)
        g2D.composite = AlphaComposite.SrcOver

        g2D.scale(scale, scale)
        g2D.font = font

        // области захвата заданы в координатах экрана, а окно может начинаться не с (0, 0)
        val origin = locationOnScreen
        g2D.translate(-origin.x, -origin.y)

        g2D.paint = Color.RED
        drawGridLines(g2D)

        g2D.paint = Color.BLACK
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

            // вокруг области захвата
            g2D.paint = Color.RED
            g2D.drawRect(
                captureConfig.positions[ledNumber].x - captureConfig.border,
                captureConfig.positions[ledNumber].y - captureConfig.border,
                captureConfig.captureRegionWidth + captureConfig.border,
                captureConfig.captureRegionHeight + captureConfig.border
            )

            // вокруг усредненного цвета области захвата
            g2D.paint = Color.green
            g2D.drawRect(
                captureConfig.positions[ledNumber].x - captureConfig.border + ox,
                captureConfig.positions[ledNumber].y - captureConfig.border + oy,
                captureConfig.captureRegionWidth + captureConfig.border,
                captureConfig.captureRegionHeight + captureConfig.border
            )

            // усредненный цвет
            g2D.paint = Color(colors[ledNumber])
            g2D.fillRect(
                captureConfig.positions[ledNumber].x + ox,
                captureConfig.positions[ledNumber].y + oy,
                captureConfig.captureRegionWidth,
                captureConfig.captureRegionHeight
            )

            // номер области захвата
            val ledNumberStr = (ledNumber).toString()
            g2D.paint = foreground
            g2D.drawString(
                ledNumberStr,
                captureConfig.positions[ledNumber].x - captureConfig.border + ox + captureConfig.captureRegionWidth / 2 - g2D.fontMetrics.stringWidth(ledNumberStr) / 2,
                captureConfig.positions[ledNumber].y - captureConfig.border + oy + captureConfig.captureRegionHeight / 2 + verticalFontAlignCorrection
            )

            // соединительная линия
            g2D.paint = Color.YELLOW
            g2D.drawLine(
                captureConfig.positions[ledNumber].x + lx1,
                captureConfig.positions[ledNumber].y + ly1,
                captureConfig.positions[ledNumber].x + lx2,
                captureConfig.positions[ledNumber].y + ly2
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
