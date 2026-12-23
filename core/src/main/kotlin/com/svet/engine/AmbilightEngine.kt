package com.svet.engine

import com.svet.config.CaptureConfig

/**
 * Расчёт усреднённого цвета областей захвата. Не зависит от способа получения изображения и вывода.
 *
 * @param config конфигурация областей захвата
 */
class AmbilightEngine(private val config: CaptureConfig) {

    /**
     * Считает цвет каждой области.
     *
     * @param pixels пиксели изображения построчно, ширина и высота равны заданным в конфигурации
     * @param frame кадр, по элементу на каждую область захвата
     */
    fun process(pixels: IntArray, frame: IntArray) {
        val screenWidth = config.width
        val regionWidth = config.captureRegionWidth
        val regionHeight = config.captureRegionHeight
        val count = regionWidth * regionHeight

        for (i in config.positions.indices) {
            val position = config.positions[i]
            var red = 0
            var green = 0
            var blue = 0

            for (y in position.y until position.y + regionHeight) {
                val rowStart = y * screenWidth + position.x
                for (index in rowStart until rowStart + regionWidth) {
                    val pixel = pixels[index]
                    red += (pixel shr 16) and 0xFF
                    green += (pixel shr 8) and 0xFF
                    blue += pixel and 0xFF
                }
            }

            frame[i] = ((red / count) shl 16) or ((green / count) shl 8) or (blue / count)
        }
    }
}
