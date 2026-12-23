package com.svet.engine

import com.svet.processor.ImageProcessorUtils
import java.awt.Color

/**
 * Один цвет на всех светодиодах.
 *
 * @param color цвет 0xRRGGBB
 */
class SolidColorGenerator(private val color: Int) : FrameGenerator {
    override val name = "Solid Color"

    override fun generate(frame: IntArray) {
        frame.fill(color)
    }
}

/**
 * Мерцание: яркость белого нарастает и начинается заново.
 */
class BlinkGenerator : FrameGenerator {
    private var level = 0

    override val name = "Blink"

    override fun generate(frame: IntArray) {
        frame.fill((level shl 16) or (level shl 8) or level)
        level = (level + 5) % 250
    }
}

/**
 * Плавный переход между синим и красным в обе стороны.
 */
class GradientGenerator : FrameGenerator {
    private val steps = 100
    private val colors = ImageProcessorUtils
        .calculateGradient(Color(0, 0, 255), Color(255, 0, 0), steps)
        .map { it.rgb and 0xFFFFFF }
        .toIntArray()

    private var index = 0
    private var direction = 1

    override val name = "Gradient"

    override fun generate(frame: IntArray) {
        frame.fill(colors[index])
        index += direction
        if (index >= steps || index <= 0) {
            direction *= -1
        }
    }
}

/**
 * Случайные цвета минимальной яркости (каждый канал 0 или 1).
 */
class RandomColorGenerator : FrameGenerator {
    override val name = "Random Color"

    override fun generate(frame: IntArray) {
        for (i in frame.indices) {
            frame[i] = ((0..1).random() shl 16) or ((0..1).random() shl 8) or (0..1).random()
        }
    }
}

/**
 * Проверка ленты: все светодиоды зелёные.
 */
class TestLedsGenerator : FrameGenerator {
    override val name = "Test LEDs"

    override fun generate(frame: IntArray) {
        frame.fill(0x007F00)
    }
}
