package com.svet.transport

import com.svet.transport.Utils.hiLoChk
import java.awt.Color

/**
 * Пакеты служебных команд: "cmd", длина данных, контрольный байт, код команды и параметры.
 */
object AdaPacket {

    /**
     * Вывод сплошного цвета на все светодиоды.
     *
     * @param color выводимый цвет
     * @param save true - сохранить, false - не сохранять цвет в eeprom контроллера
     * @return массив байтов для контроллера
     **/
    fun setSolidColor(color: Color, save: Boolean = false): ByteArray {
        return command(
            ArduinoCommands.SHOW_SOLID_COLOR_CMD,
            color.red.toByte(),
            color.green.toByte(),
            color.blue.toByte(),
            if (save) 1 else 0
        )
    }

    /**
     * Установить режим отображения при включении контроллера.
     *
     * @param mode режим отображения: 1 - отображать сохранённый цвет при включении контроллера, 0 - не отображать
     * @return массив байтов для контроллера
     **/
    fun setStartupMode(mode: Byte): ByteArray {
        return command(ArduinoCommands.SET_STARTUP_MODE_CMD, mode)
    }

    /**
     * Включить или выключить плавный переход между кадрами.
     *
     * @param mode 1 - включить, 0 - выключить
     * @return массив байтов для контроллера
     **/
    fun setSmoothMode(mode: Byte): ByteArray {
        return command(ArduinoCommands.SET_SMOOTH_MODE_CMD, mode)
    }

    /**
     * Запрос сведений об устройстве.
     *
     * @return массив байтов для контроллера
     **/
    fun identify(): ByteArray {
        return command(ArduinoCommands.IDENTIFY_CMD)
    }

    private fun command(command: ArduinoCommands, vararg params: Byte): ByteArray {
        val dataLen = 1 + params.size
        val buffer = ByteArray(6 + dataLen)
        val [hi, lo, chk] = hiLoChk(dataLen)
        buffer[0] = 'c'.code.toByte()
        buffer[1] = 'm'.code.toByte()
        buffer[2] = 'd'.code.toByte()
        buffer[3] = hi
        buffer[4] = lo
        buffer[5] = chk
        buffer[6] = command.cmd
        params.copyInto(buffer, destinationOffset = 7)
        return buffer
    }
}
