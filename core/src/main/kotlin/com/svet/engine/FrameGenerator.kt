package com.svet.engine

/**
 * Движок эффекта: заполняет кадр цветами светодиодов в формате 0xRRGGBB.
 *
 * Реализация обязана записать все элементы кадра: в переданном массиве остаются данные старого кадра.
 */
interface FrameGenerator {
    val name: String

    fun generate(frame: IntArray)
}
