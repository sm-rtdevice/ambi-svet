package com.svet.transport

/**
 * Получатель кадров: лента, окно предпросмотра и т. п.
 */
interface LedTransport : AutoCloseable {

    /**
     * @return false, если получатель недоступен
     */
    fun open(): Boolean

    /**
     * Выводит кадр.
     *
     * @param frame цвета светодиодов 0xRRGGBB
     * @return false, если кадр пропущен
     */
    fun send(frame: IntArray): Boolean
}
