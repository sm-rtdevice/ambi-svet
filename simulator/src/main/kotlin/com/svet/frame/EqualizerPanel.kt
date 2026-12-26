package com.svet.frame

import java.awt.Color
import java.awt.Graphics2D

/**
 * Предпросмотр эквалайзера: горящие квадраты без обводки на прозрачном фоне.
 *
 * @param layout положение квадратов
 */
class EqualizerPanel(private val layout: EqualizerLayout) : PreviewPanel(layout.cells.size) {

    /** Цвета строк, чтобы не создавать объекты при каждой перерисовке. */
    private val paints = Array(layout.rows) { Color.BLACK }

    override fun draw(g2D: Graphics2D, frame: IntArray) {
        for (i in layout.cells.indices) {
            val color = frame[i]
            // погашенный квадрат не рисуется
            if (color == 0) continue

            val row = i % layout.rows
            if (paints[row].rgb and 0xFFFFFF != color) {
                paints[row] = Color(color)
            }
            g2D.paint = paints[row]
            val cell = layout.cells[i]
            g2D.fillRect(cell.x, cell.y, cell.width, cell.height)
        }
    }
}
