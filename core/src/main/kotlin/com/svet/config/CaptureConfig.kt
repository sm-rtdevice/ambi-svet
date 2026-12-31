package com.svet.config

import com.svet.enums.OutputDirection
import com.svet.layout.PerimeterLayout
import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.Rectangle

private val log = KotlinLogging.logger {}

/**
 * Конфигурация захвата экрана.
 *
 * @property outputDirection направление ленты, вид на экран спереди
 * @property edgeMargin отступ областей захвата от краёв экрана в пикселях, учитывается при расчёте областей
 * @property positions координаты областей захвата в порядке светодиодов; пустой список - рассчитать
 * @property captureMethod способ захвата: auto, native или robot; флаг запуска --capture имеет приоритет
 * @property captureFrameWidth ширина кадра нативного захвата в пикселях
 **/
class CaptureConfig {

    // количество зон:
    // сверху 32
    // по вертикали 20
    // вырез снизу 6

    var topCount: Int = 32
    var leftCount: Int = 18
    var rightCount: Int = 18
    var bottomCountR: Int = 13
    var bottomCountL: Int = 13

    // всего LED: 94
    // ledsCount = topCount + leftCount + rightCount + bottomCountR + bottomCountL
    var ledsCount = 94
    var outputDirection: OutputDirection = OutputDirection.CLOCKWISE

    // device - устройство захвата
    // Rectangle - размеры экрана (в пикселях)
    var width: Int = 1920
    var height: Int = 1080

    // высота и ширина области захвата (в пикселях) для получения усредненного цвета
    var captureRegionWidth: Int = 50
    var captureRegionHeight: Int = 50

    var edgeMargin: Int = 0

    // координаты областей захвата
    var positions: MutableList<Position> = ArrayList(ledsCount) // 94 num of LED's

    // длина отрезка выносной линии
    var section: Int = 20

    // ширина рамки
    var border: Int = 1

    var captureMethod: String = "auto"
    var captureFrameWidth: Int = 384

    /**
     * Пересчитывает положения и размеры областей захвата под фактическое разрешение экрана.
     *
     * @param screenWidth ширина экрана
     * @param screenHeight высота экрана
     **/
    fun adaptTo(screenWidth: Int, screenHeight: Int) {
        if (screenWidth == width && screenHeight == height) return

        log.info { "Scale capture regions from ${width}x$height to ${screenWidth}x$screenHeight" }
        for (position in positions) {
            position.x = position.x * screenWidth / width
            position.y = position.y * screenHeight / height
        }
        captureRegionWidth = (captureRegionWidth * screenWidth / width).coerceIn(1, screenWidth)
        captureRegionHeight = (captureRegionHeight * screenHeight / height).coerceIn(1, screenHeight)
        width = screenWidth
        height = screenHeight
        fitPositionsToScreen()
    }

    /**
     * Рассчитывает области захвата по количеству светодиодов на сторонах и разрешению экрана,
     * заменяя имеющиеся. Размеры областей и общее количество светодиодов тоже вычисляются.
     *
     * @param screenWidth ширина экрана
     * @param screenHeight высота экрана
     **/
    fun buildPositions(screenWidth: Int, screenHeight: Int) {
        width = screenWidth
        height = screenHeight

        val regions = PerimeterLayout.build(
            area = Rectangle(screenWidth, screenHeight),
            topCount = topCount,
            leftCount = leftCount,
            rightCount = rightCount,
            bottomCountL = bottomCountL,
            bottomCountR = bottomCountR,
            clockwise = outputDirection == OutputDirection.CLOCKWISE,
            edgeMargin = edgeMargin
        )
        positions = regions.mapTo(ArrayList(regions.size)) { Position(it.x, it.y) }
        ledsCount = regions.size
        regions.firstOrNull()?.let {
            captureRegionWidth = it.width
            captureRegionHeight = it.height
        }
    }

    private fun fitPositionsToScreen() {
        for (position in positions) {
            position.x = position.x.coerceIn(0, width - captureRegionWidth)
            position.y = position.y.coerceIn(0, height - captureRegionHeight)
        }
    }

    data class Position(
        var x: Int = 0,
        var y: Int = 0
    )

    companion object {
        fun defaultConfig(screenWidth: Int = 1920, screenHeight: Int = 1080): CaptureConfig {
            log.debug { "Create default configuration for ${screenWidth}x$screenHeight" }
            val result = CaptureConfig()
            result.buildPositions(screenWidth, screenHeight)
            return result
        }
    }

}
