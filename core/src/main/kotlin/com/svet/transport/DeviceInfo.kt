package com.svet.transport

/**
 * Сведения о контроллере из ответа на команду идентификации.
 *
 * Пример ответа: `AMBISVET;board=NANO;fw=2.0;leds=94;smooth=-1;startup=0;maxfps=30;id=0`.
 *
 * @param board тип платы
 * @param firmware версия прошивки
 * @param ledsCount количество светодиодов в прошивке
 * @param smoothMode включён ли плавный переход; null, если прошивка его не поддерживает
 * @param startupMode отображается ли сохранённый цвет при включении
 * @param maxFps предельная частота кадров
 * @param id идентификатор устройства, "0" если его нет
 */
data class DeviceInfo(
    val board: String,
    val firmware: String,
    val ledsCount: Int,
    val smoothMode: Boolean?,
    val startupMode: Boolean,
    val maxFps: Int,
    val id: String
) {

    /**
     * @property SIGNATURE начало строки ответа
     */
    companion object {
        private const val SIGNATURE = "AMBISVET;"

        /**
         * Ищет ответ среди принятых данных. Учитываются только строки, завершённые '\n'.
         *
         * @param received всё принятое от устройства, включая приветствие и посторонние байты
         */
        fun find(received: CharSequence): DeviceInfo? {
            return received.split('\n').dropLast(1).firstNotNullOfOrNull { parse(it) }
        }

        /**
         * @param line строка ответа без '\n'
         * @return null, если это не ответ на идентификацию или в нём не хватает полей
         */
        fun parse(line: String): DeviceInfo? {
            val start = line.indexOf(SIGNATURE)
            if (start < 0) return null

            val fields = line.substring(start + SIGNATURE.length)
                .trim()
                .split(';')
                .associate { it.substringBefore('=') to it.substringAfter('=', "") }

            return DeviceInfo(
                board = fields["board"] ?: return null,
                firmware = fields["fw"] ?: return null,
                ledsCount = fields["leds"]?.toIntOrNull() ?: return null,
                smoothMode = when (fields["smooth"]) {
                    "0" -> false
                    "1" -> true
                    "-1" -> null
                    else -> return null
                },
                startupMode = when (fields["startup"]) {
                    "0" -> false
                    "1" -> true
                    else -> return null
                },
                maxFps = fields["maxfps"]?.toIntOrNull() ?: return null,
                id = fields["id"] ?: return null
            )
        }
    }
}
