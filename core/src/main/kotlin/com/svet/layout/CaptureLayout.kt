package com.svet.layout

import com.svet.config.CaptureConfig
import com.svet.config.CaptureConfig.Position
import com.svet.config.StripConfig
import com.svet.enums.OutputDirection
import java.awt.Rectangle

/**
 * Области захвата для конкретного экрана.
 *
 * @param screenWidth ширина экрана
 * @param screenHeight высота экрана
 * @param regionWidth ширина области захвата
 * @param regionHeight высота области захвата
 * @param positions левые верхние углы областей в порядке светодиодов
 */
class CaptureLayout(
    val screenWidth: Int,
    val screenHeight: Int,
    val regionWidth: Int,
    val regionHeight: Int,
    val positions: List<Position>
) {

    companion object {

        /**
         * Рассчитывает области по количеству светодиодов на сторонах, а заданные вручную положения
         * масштабирует под фактическое разрешение экрана.
         *
         * @param strip светодиодная лента
         * @param capture параметры захвата
         * @param screenWidth фактическая ширина экрана
         * @param screenHeight фактическая высота экрана
         * @throws IllegalArgumentException области не помещаются на экране
         */
        fun create(
            strip: StripConfig,
            capture: CaptureConfig,
            screenWidth: Int,
            screenHeight: Int
        ): CaptureLayout {
            if (capture.positions.isEmpty()) {
                val regions = perimeter(strip, capture, screenWidth, screenHeight)
                return CaptureLayout(
                    screenWidth,
                    screenHeight,
                    regions.first().width,
                    regions.first().height,
                    regions.map { Position(it.x, it.y) }
                )
            }

            val sourceWidth = requireNotNull(capture.screenWidth) { "capture.screenWidth is not set" }
            val sourceHeight = requireNotNull(capture.screenHeight) { "capture.screenHeight is not set" }
            // незаданный размер области берётся из расчётной раскладки того экрана
            val computed = perimeter(strip, capture, sourceWidth, sourceHeight).first()
            val width = (computed.width * screenWidth / sourceWidth).coerceIn(1, screenWidth)
            val height = (computed.height * screenHeight / sourceHeight).coerceIn(1, screenHeight)

            return CaptureLayout(
                screenWidth,
                screenHeight,
                width,
                height,
                capture.positions.map {
                    Position(
                        (it.x * screenWidth / sourceWidth).coerceIn(0, screenWidth - width),
                        (it.y * screenHeight / sourceHeight).coerceIn(0, screenHeight - height)
                    )
                }
            )
        }

        private fun perimeter(
            strip: StripConfig,
            capture: CaptureConfig,
            screenWidth: Int,
            screenHeight: Int
        ): List<Rectangle> = PerimeterLayout.build(
            area = Rectangle(screenWidth, screenHeight),
            topCount = strip.topCount,
            leftCount = strip.leftCount,
            rightCount = strip.rightCount,
            bottomCountL = strip.bottomCountL,
            bottomCountR = strip.bottomCountR,
            clockwise = strip.outputDirection == OutputDirection.CLOCKWISE,
            edgeMargin = capture.edgeMargin,
            regionWidth = capture.regionWidth,
            regionHeight = capture.regionHeight
        )
    }
}
