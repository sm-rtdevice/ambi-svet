package com.svet.engine

import com.svet.config.CaptureConfig

/**
 * Расчёт усреднённого цвета областей захвата. Не зависит от способа получения изображения и вывода.
 *
 * Области заданы в конфигурации в координатах экрана и один раз при создании пересчитываются в координаты кадра.
 *
 * @param config конфигурация областей захвата
 * @param frameWidth ширина изображения, по умолчанию равна ширине экрана из конфигурации
 * @param frameHeight высота изображения, по умолчанию равна высоте экрана из конфигурации
 */
class AmbilightEngine(
    config: CaptureConfig,
    private val frameWidth: Int = config.width,
    frameHeight: Int = config.height
) {

    // границы областей в координатах кадра: левая и верхняя включительно, правая и нижняя - нет
    private val lefts = IntArray(config.positions.size)
    private val tops = IntArray(config.positions.size)
    private val rights = IntArray(config.positions.size)
    private val bottoms = IntArray(config.positions.size)

    init {
        for (i in config.positions.indices) {
            val position = config.positions[i]

            val left = scale(position.x, frameWidth, config.width).coerceIn(0, frameWidth - 1)
            val top = scale(position.y, frameHeight, config.height).coerceIn(0, frameHeight - 1)

            // в уменьшенном кадре область не меньше одного пикселя
            lefts[i] = left
            tops[i] = top
            rights[i] = scale(position.x + config.captureRegionWidth, frameWidth, config.width)
                .coerceIn(left + 1, frameWidth)
            bottoms[i] = scale(position.y + config.captureRegionHeight, frameHeight, config.height)
                .coerceIn(top + 1, frameHeight)
        }
    }

    /**
     * Считает цвет каждой области.
     *
     * @param pixels пиксели изображения построчно, размер [frameWidth] на frameHeight
     * @param frame кадр, по элементу на каждую область захвата
     */
    fun process(pixels: IntArray, frame: IntArray) {
        for (i in lefts.indices) {
            val left = lefts[i]
            val right = rights[i]
            val top = tops[i]
            val bottom = bottoms[i]
            val count = (right - left) * (bottom - top)

            var red = 0
            var green = 0
            var blue = 0

            for (row in top until bottom) {
                val rowStart = row * frameWidth
                for (index in rowStart + left until rowStart + right) {
                    val pixel = pixels[index]
                    red += (pixel shr 16) and 0xFF
                    green += (pixel shr 8) and 0xFF
                    blue += pixel and 0xFF
                }
            }

            frame[i] = ((red / count) shl 16) or ((green / count) shl 8) or (blue / count)
        }
    }

    private fun scale(value: Int, frameSize: Int, screenSize: Int): Int =
        (value.toLong() * frameSize / screenSize).toInt()
}
