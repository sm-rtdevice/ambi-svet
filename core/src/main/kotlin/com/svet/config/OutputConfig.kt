package com.svet.config

import com.fasterxml.jackson.annotation.JsonIgnore

/**
 * Вывод кадров, секция `output`.
 *
 * @param fps желаемая частота кадров; null или 0 - взять предел контроллера.
 * Ответ контроллера и пропускная способность порта ограничивают это значение сверху
 */
data class OutputConfig(
    val fps: Int? = null
) {

    /** Частота кадров из конфигурации; null, если не задана. */
    @get:JsonIgnore
    val requestedFps: Int?
        get() = fps?.takeIf { it > 0 }

    /**
     * @property DEFAULT_FPS частота кадров, если её не задали ни конфигурация, ни контроллер
     */
    companion object {
        const val DEFAULT_FPS = 30
    }
}
