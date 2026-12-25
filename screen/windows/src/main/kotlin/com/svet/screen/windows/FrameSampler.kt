package com.svet.screen.windows

/**
 * Размеры кадра и перенос пикселей из поверхности видеокарты в кадр. Не зависит от Windows.
 *
 * Desktop Duplication отдаёт изображение в ориентации матрицы монитора: при повёрнутом экране его нужно
 * повернуть. Поворот задаётся значениями DXGI_MODE_ROTATION.
 *
 * @property ROTATE_90 поверхность повернуть на 90 градусов по часовой стрелке
 * @property ROTATE_180 поверхность повернуть на 180 градусов
 * @property ROTATE_270 поверхность повернуть на 270 градусов по часовой стрелке
 */
internal object FrameSampler {

    const val ROTATE_90 = 2
    const val ROTATE_180 = 3
    const val ROTATE_270 = 4

    /**
     * @return true, если при повороте ширина и высота меняются местами
     */
    fun swapsSides(rotation: Int): Boolean = rotation == ROTATE_90 || rotation == ROTATE_270

    /**
     * Уровень уменьшения вдвое, на котором ширина изображения ещё не меньше желаемой.
     *
     * @param width ширина изображения на экране
     * @param frameWidth желаемая ширина кадра
     * @return номер mip-уровня, 0 - без уменьшения
     */
    fun mipLevel(width: Int, frameWidth: Int): Int {
        var level = 0
        while (width shr (level + 1) >= maxOf(1, frameWidth)) level++
        return level
    }

    /**
     * Поворачивает поверхность и приводит её к размеру кадра выборкой ближайшего пикселя.
     *
     * @param surface пиксели поверхности построчно
     * @param surfaceWidth ширина поверхности
     * @param surfaceHeight высота поверхности
     * @param rotation значение DXGI_MODE_ROTATION
     * @param target кадр построчно
     * @param width ширина кадра
     * @param height высота кадра
     */
    fun sample(
        surface: IntArray,
        surfaceWidth: Int,
        surfaceHeight: Int,
        rotation: Int,
        target: IntArray,
        width: Int,
        height: Int
    ) {
        val swapped = swapsSides(rotation)
        val imageWidth = if (swapped) surfaceHeight else surfaceWidth
        val imageHeight = if (swapped) surfaceWidth else surfaceHeight

        if (!swapped && rotation != ROTATE_180 && width == surfaceWidth && height == surfaceHeight) {
            surface.copyInto(target, 0, 0, width * height)
            return
        }

        for (row in 0 until height) {
            val y = row * imageHeight / height
            for (column in 0 until width) {
                val x = column * imageWidth / width
                val index = when (rotation) {
                    ROTATE_90 -> (surfaceHeight - 1 - x) * surfaceWidth + y
                    ROTATE_180 -> (surfaceHeight - 1 - y) * surfaceWidth + (surfaceWidth - 1 - x)
                    ROTATE_270 -> x * surfaceWidth + (surfaceWidth - 1 - y)
                    else -> y * surfaceWidth + x
                }
                target[row * width + column] = surface[index]
            }
        }
    }
}
