package com.svet.engine

import com.svet.layout.CaptureLayout

/**
 * Расчёт усреднённого цвета областей захвата. Не зависит от способа получения изображения и вывода.
 *
 * Области заданы в координатах экрана и один раз при создании пересчитываются в координаты кадра.
 *
 * @param layout области захвата
 * @param frameWidth ширина изображения, по умолчанию равна ширине экрана
 * @param frameHeight высота изображения, по умолчанию равна высоте экрана
 */
class AmbilightEngine(
    layout: CaptureLayout,
    private val frameWidth: Int = layout.screenWidth,
    frameHeight: Int = layout.screenHeight
) {

    // границы областей в координатах кадра: левая и верхняя включительно, правая и нижняя - нет
    private val lefts = IntArray(layout.positions.size)
    private val tops = IntArray(layout.positions.size)
    private val rights = IntArray(layout.positions.size)
    private val bottoms = IntArray(layout.positions.size)

    init {
        for (i in layout.positions.indices) {
            (val x, val y) = layout.positions[i]

            val left = scale(x, frameWidth, layout.screenWidth).coerceIn(0, frameWidth - 1)
            val top = scale(y, frameHeight, layout.screenHeight).coerceIn(0, frameHeight - 1)

            // в уменьшенном кадре область не меньше одного пикселя
            lefts[i] = left
            tops[i] = top
            rights[i] = scale(x + layout.regionWidth, frameWidth, layout.screenWidth)
                .coerceIn(left + 1, frameWidth)
            bottoms[i] = scale(y + layout.regionHeight, frameHeight, layout.screenHeight)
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
