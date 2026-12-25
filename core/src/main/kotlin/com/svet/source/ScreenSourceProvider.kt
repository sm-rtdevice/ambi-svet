package com.svet.source

/**
 * Поставщик нативного источника экрана. Реализации лежат в платформенных модулях и находятся через
 * [java.util.ServiceLoader].
 */
interface ScreenSourceProvider {
    val name: String

    /**
     * @return true, если источник может работать в текущей системе
     */
    fun isSupported(): Boolean

    /**
     * Создаёт и запускает источник.
     *
     * @return готовый к захвату источник; закрывает его вызывающий
     */
    fun create(): ScreenSource
}
