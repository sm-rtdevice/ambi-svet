package com.svet.config

import com.fasterxml.jackson.annotation.JsonIgnore

/**
 * Вывод кадров, секция `output`.
 *
 * @param fps желаемая частота кадров; null или 0 - взять предел контроллера.
 * Ответ контроллера и пропускная способность порта ограничивают это значение сверху
 * @param brightness яркость, 0..1
 * @param gamma показатель гамма-коррекции, больше 0; 1 - без коррекции
 * @param smoothing доля нового кадра при сглаживании, (0..1]; 1 - без сглаживания
 */
data class OutputConfig(
    val fps: Int? = null,
    val brightness: Double = 1.0,
    val gamma: Double = 1.0,
    val smoothing: Double = 1.0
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
