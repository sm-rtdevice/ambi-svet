package com.svet.frame

import com.svet.transport.LedTransport

/**
 * Вывод кадров на экран вместо светодиодной ленты.
 *
 * @param panel панель, рисующая кадр
 */
class PreviewTransport(private val panel: CaptureConfigPanel) : LedTransport {

    override fun open(): Boolean = true

    override fun send(frame: IntArray): Boolean {
        panel.showFrame(frame)
        return true
    }

    override fun close() = Unit
}
