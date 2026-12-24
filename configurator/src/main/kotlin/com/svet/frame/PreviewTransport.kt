package com.svet.frame

import com.svet.transport.LedTransport

/**
 * Вывод кадров на экран вместо светодиодной ленты.
 *
 * @param panels панели, рисующие кадр
 */
class PreviewTransport(private val panels: List<CaptureConfigPanel>) : LedTransport {

    override fun open(): Boolean = true

    override fun send(frame: IntArray): Boolean {
        for (panel in panels) {
            panel.showFrame(frame)
        }
        return true
    }

    override fun close() = Unit
}
