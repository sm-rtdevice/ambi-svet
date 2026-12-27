package com.svet.screen.linux

/**
 * Один сеанс захвата экрана: от запроса к порталу до закрытия. Отделён от [LinuxScreenSource] для тестов.
 */
internal interface CaptureSession : AutoCloseable {

    /** Ширина кадра, известна после [start]. */
    val width: Int

    /** Высота кадра, известна после [start]. */
    val height: Int

    /**
     * Запускает захват; блокирует поток, пока портал не ответит (в том числе пока открыт диалог выбора).
     *
     * @param frameWidth желаемая ширина кадра
     * @param frameHeight высота кадра, 0 - по пропорциям экрана
     * @param timeoutMillis наибольшее ожидание ответа портала
     * @throws CaptureCancelledException пользователь отказал в доступе
     * @throws IllegalStateException захват не запустился
     */
    fun start(frameWidth: Int, frameHeight: Int, timeoutMillis: Int)

    /**
     * Копирует новый кадр в [target]; если нового нет, [target] не меняется.
     *
     * @return false, если нового кадра нет
     * @throws IllegalStateException захват потерян
     */
    fun grab(target: IntArray): Boolean

    /** Прерывает [start] из другого потока. */
    fun cancel()
}

/** Пользователь закрыл диалог портала или отказал в доступе. */
internal class CaptureCancelledException(message: String) : IllegalStateException(message)
