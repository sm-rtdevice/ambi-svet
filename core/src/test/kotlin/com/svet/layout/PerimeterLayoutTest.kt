package com.svet.layout

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.Rectangle

class PerimeterLayoutTest {

    private val screen = Rectangle(0, 0, 1920, 1080)

    private fun build(clockwise: Boolean = true, edgeMargin: Int = 0): List<Rectangle> =
        PerimeterLayout.build(screen, 32, 18, 18, 13, 13, clockwise, edgeMargin)

    @Test
    fun countAndBoundsTest() {
        val regions = build()

        assertEquals(94, regions.size)
        assertTrue(regions.all { screen.contains(it) })
    }

    @Test
    fun regionsDoNotOverlapTest() {
        val regions = build()

        for (i in regions.indices) {
            for (j in i + 1 until regions.size) {
                assertTrue(!regions[i].intersects(regions[j]), "regions $i and $j overlap")
            }
        }
    }

    @Test
    fun bottomCutoutIsDefinedByMissingLedsTest() {
        val regions = build()
        val leftEnd = regions.first()
        val rightEnd = regions.last()
        val cutout = rightEnd.x - (leftEnd.x + leftEnd.width)

        assertTrue(cutout in 360..372, "cutout = $cutout")
    }

    @Test
    fun edgeMarginTest() {
        val regions = build(edgeMargin = 10)

        assertEquals(10, regions.minOf { it.x })
        assertEquals(10, regions.minOf { it.y })
        assertEquals(1910, regions.maxOf { it.x + it.width })
        assertEquals(1070, regions.maxOf { it.y + it.height })
    }

    @Test
    fun counterClockwiseIsReversedTest() {
        assertEquals(build().reversed(), build(clockwise = false))
    }
}
