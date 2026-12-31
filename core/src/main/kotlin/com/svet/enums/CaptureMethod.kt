package com.svet.enums

/**
 * Способ захвата экрана.
 **/
enum class CaptureMethod {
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
         * Выбирает способ захвата: флаг запуска, затем значение из конфигурации.
         *
         * @param args аргументы запуска; из нескольких флагов действует последний
         * @param configValue значение из конфигурации
         * @throws IllegalArgumentException неизвестное значение флага
         */
        fun resolve(args: Array<String>, configValue: CaptureMethod): CaptureMethod {
            val flag = args.lastOrNull { isFlag(it) } ?: return configValue
            return requireNotNull(parse(flag.substringAfter('=', ""))) {
                "Invalid argument '$flag'. Available: $FLAG=auto|native|robot"
            }
        }

        private fun parse(value: String): CaptureMethod? =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}
