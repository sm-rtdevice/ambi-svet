package com.svet.enums

import io.github.oshai.kotlinlogging.KotlinLogging

private val log = KotlinLogging.logger {}

/**
 * Способ захвата экрана.
 **/
enum class CaptureBackend {
    AUTO,
    NATIVE,
    ROBOT;

    /**
     * @property FLAG начало аргумента запуска, задающего способ захвата
     */
    companion object {
        const val FLAG = "--capture"

        /**
         * @param argument аргумент запуска
         * @return true, если это флаг способа захвата
         */
        fun isFlag(argument: String): Boolean =
            argument.equals(FLAG, ignoreCase = true) || argument.startsWith("$FLAG=", ignoreCase = true)

        /**
         * Выбирает способ захвата: флаг запуска, затем значение из конфигурации, затем [AUTO].
         *
         * @param args аргументы запуска; из нескольких флагов действует последний
         * @param configValue значение из конфигурации
         * @throws IllegalArgumentException неизвестное значение флага
         */
        fun resolve(args: Array<String>, configValue: String): CaptureBackend {
            val flag = args.lastOrNull { isFlag(it) }
            if (flag != null) {
                return requireNotNull(parse(flag.substringAfter('=', ""))) {
                    "Invalid argument '$flag'. Available: $FLAG=auto|native|robot"
                }
            }

            return parse(configValue) ?: AUTO.also {
                log.warn { "Unknown capture backend '$configValue' in configuration, using auto" }
            }
        }

        private fun parse(value: String): CaptureBackend? =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}
