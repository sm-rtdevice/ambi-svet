package com.svet.config

import com.svet.enums.CaptureMethod
import com.svet.source.ScreenSources

/**
 * Захват экрана, секция `capture`. Расчёт областей по этим параметрам - [com.svet.layout.CaptureLayout].
 *
 * @param method способ захвата; флаг запуска --capture имеет приоритет
 * @param frameWidth желаемая ширина кадра нативного захвата в пикселях
 * @param edgeMargin отступ областей захвата от краёв экрана в пикселях, учитывается при расчёте областей
 * @param regionWidth ширина области захвата в пикселях; null - вычислить
 * @param regionHeight высота области захвата в пикселях; null - вычислить
 * @param screenWidth ширина экрана, для которого заданы [positions]
 * @param screenHeight высота экрана, для которого заданы [positions]
 * @param positions заданные вручную левые верхние углы областей в порядке светодиодов; пустой список - вычислить
 */
data class CaptureConfig(
    val method: CaptureMethod = CaptureMethod.AUTO,
    val frameWidth: Int = ScreenSources.DEFAULT_FRAME_WIDTH,
    val edgeMargin: Int = 0,
    val regionWidth: Int? = null,
    val regionHeight: Int? = null,
    val screenWidth: Int? = null,
    val screenHeight: Int? = null,
    val positions: List<Position> = emptyList()
) {

    /**
     * Левый верхний угол области захвата.
     *
     * @param x координата по горизонтали
     * @param y координата по вертикали
     */
    data class Position(
        val x: Int,
        val y: Int
    )
}
