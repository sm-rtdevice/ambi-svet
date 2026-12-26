package com.svet.frame

import java.awt.AlphaComposite
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.math.ceil

/**
 * Панель прозрачного окна предпросмотра: принимает кадры и рисует их через буфер в координатах экрана.
 *
 * @param frameSize количество цветов в кадре
 */
abstract class PreviewPanel(frameSize: Int) : JPanel() {

    private val colors = IntArray(frameSize)
    private val paintColors = IntArray(frameSize)

    @Volatile
    private var hasColors = false
    private var backBuffer: BufferedImage? = null

    /** Длительность последней перерисовки, мс. */
    @Volatile
    var repaintTime = 0L
        private set

    init {
        this.isOpaque = false
    }

    /**
     * Принимает новый кадр, можно вызывать из любого потока.
     *
     * @param frame цвета 0xRRGGBB
     */
    fun showFrame(frame: IntArray) {
        synchronized(colors) {
            frame.copyInto(colors)
        }
        hasColors = true
        // перерисовывается всё окно, а не панель: так Swing не стирает его перед кадром
        SwingUtilities.getWindowAncestor(this)?.repaint()
    }

    /**
     * Рисует кадр.
     *
     * @param g2D графика в координатах экрана
     * @param frame цвета 0xRRGGBB, действительны до выхода из метода
     */
    protected abstract fun draw(g2D: Graphics2D, frame: IntArray)

    override fun paint(graphics: Graphics) {
        if (!hasColors) return

        val start = System.currentTimeMillis()

        val screenGraphics = graphics.create() as Graphics2D

        // масштаб экрана (2.0 на Retina), чтобы линии и цифры оставались чёткими
        val scale = screenGraphics.transform.scaleX
        val image = renderImage(scale)

        // Src заменяет содержимое окна целиком, вместе с прозрачностью
        screenGraphics.composite = AlphaComposite.Src
        screenGraphics.drawImage(image, 0, 0, width, height, null)
        screenGraphics.dispose()

        repaintTime = System.currentTimeMillis() - start
    }

    private fun renderImage(scale: Double): BufferedImage {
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

        // области заданы в координатах экрана, а окно может начинаться не с (0, 0)
        val origin = locationOnScreen
        g2D.translate(-origin.x, -origin.y)

        synchronized(colors) {
            colors.copyInto(paintColors)
        }
        draw(g2D, paintColors)

        g2D.dispose()
        return buffer
    }
}
