package com.svet.transport

import com.svet.config.ConnectConfig

/**
 * Выбор частоты кадров для контроллера.
 *
 * Желаемая частота берётся из конфигурации, затем из ответа контроллера, затем по умолчанию.
 * Ответ контроллера и пропускная способность порта ограничивают её сверху.
 */
object FrameRate {

    /**
     * Порт передаёт байт за 10 бит, кадр - заголовок из 6 байт и по 3 байта на светодиод.
     *
     * @return сколько кадров в секунду проходит через порт, не меньше 1
     */
    fun portLimit(baudRate: Int, ledsCount: Int): Int {
        return (baudRate / (10 * (6 + 3 * ledsCount))).coerceAtLeast(1)
    }

    /**
     * @param requested частота из конфигурации; null, если не задана
     * @param deviceMaxFps предел из ответа контроллера; null, если неизвестен
     * @param portLimit предел порта, см. [portLimit]
     * @return частота кадров, с которой нужно работать
     */
    fun resolve(requested: Int?, deviceMaxFps: Int?, portLimit: Int): Int {
        val desired = requested ?: deviceMaxFps ?: ConnectConfig.DEFAULT_FPS
        return minOf(desired, deviceMaxFps ?: portLimit, portLimit)
    }
}
