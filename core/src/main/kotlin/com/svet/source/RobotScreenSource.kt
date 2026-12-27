package com.svet.source

import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.awt.image.SinglePixelPackedSampleModel

/**
 * Захват основного экрана через AWT [Robot]: режим совместимости, работает без нативных библиотек.
 * Кадр имеет размер экрана.
 *
 * [Robot] сам создаёт новое изображение на каждый захват; преобразование в массив дополнительных объектов
 * не создаёт.
 */
class RobotScreenSource : ScreenSource {

    private val screenRect = Rectangle(Toolkit.getDefaultToolkit().screenSize)
    private val robot = Robot()

    override val name = "Robot"
    override val width: Int = screenRect.width
    override val height: Int = screenRect.height

    // Robot на каждый вызов захватывает экран заново
    override var frameNumber = 0L
        private set

    private var fallbackPixels: IntArray? = null

    override fun capture(): IntArray {
        val image = robot.createScreenCapture(screenRect)
        frameNumber++
        return directPixels(image) ?: copyPixels(image)
    }

    private fun directPixels(image: BufferedImage): IntArray? {
        if (image.type != BufferedImage.TYPE_INT_RGB && image.type != BufferedImage.TYPE_INT_ARGB) return null
        val buffer = image.raster.dataBuffer as? DataBufferInt ?: return null
        val sampleModel = image.sampleModel as? SinglePixelPackedSampleModel ?: return null
        if (sampleModel.scanlineStride != width || buffer.offset != 0) return null
        return buffer.data
    }

    private fun copyPixels(image: BufferedImage): IntArray {
        val pixels = fallbackPixels ?: IntArray(width * height).also { fallbackPixels = it }
        return image.getRGB(0, 0, width, height, pixels, 0, width)
    }
}
