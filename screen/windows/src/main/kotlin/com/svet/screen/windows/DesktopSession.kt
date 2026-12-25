package com.svet.screen.windows

/**
 * Один сеанс захвата экрана. Действует, пока система не отзовёт доступ: после ошибки [grab] сеанс
 * закрывают и открывают новый.
 *
 * @property width ширина уменьшенного изображения этого сеанса с учётом поворота экрана
 * @property height высота уменьшенного изображения этого сеанса с учётом поворота экрана
 */
internal interface DesktopSession : AutoCloseable {

    val width: Int
    val height: Int

    /**
     * Записывает в [target] новый кадр, если экран изменился. Не ждёт изменения.
     *
     * @param target кадр построчно
     * @param targetWidth ширина кадра, может отличаться от [width]
     * @param targetHeight высота кадра, может отличаться от [height]
     * @return false, если нового кадра нет и [target] не менялся
     * @throws DxgiException сеанс больше не действует
     */
    fun grab(target: IntArray, targetWidth: Int, targetHeight: Int): Boolean
}
