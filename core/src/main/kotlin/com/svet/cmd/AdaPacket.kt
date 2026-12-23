package com.svet.cmd

import com.svet.enums.ArduinoCommands
import com.svet.utils.Utils.hiLoChk
import java.awt.Color

object AdaPacket {

    /**
     * Вывод сплошного цвета на все светодиоды.
     *
     * @param color выводимый цвет
     * @param save true - сохранить, false - не сохранять цвет в eeprom контроллера
     * @return массив байтов для контроллера
     **/
    fun setSolidColor(color: Color, save: Boolean = false): ByteArray {
        val dataLen = 5
        val buffer = ByteArray(6 + dataLen)
        val [hi, lo, chk] = hiLoChk(dataLen)
        buffer[0] = 'c'.code.toByte()
        buffer[1] = 'm'.code.toByte()
        buffer[2] = 'd'.code.toByte()
        buffer[3] = hi
        buffer[4] = lo
        buffer[5] = chk
        buffer[6] = ArduinoCommands.SHOW_SOLID_COLOR_CMD.cmd
        buffer[7] = color.red.toByte()
        buffer[8] = color.green.toByte()
        buffer[9] = color.blue.toByte()
        buffer[10] = if (save) 1 else 0
        return buffer
    }

    /**
     * Установить режим отображения при включении контроллера.
     *
     * @param mode режим отображения: 1 - отображать сохранённый цвет при включении контроллера, 0 - не отображать
     * @return массив байтов для контроллера
     **/
    fun setStartupMode(mode: Byte): ByteArray {
        val dataLen = 2
        val buffer = ByteArray(6 + dataLen)
        val [hi, lo, chk] = hiLoChk(dataLen)
        buffer[0] = 'c'.code.toByte()
        buffer[1] = 'm'.code.toByte()
        buffer[2] = 'd'.code.toByte()
        buffer[3] = hi
        buffer[4] = lo
        buffer[5] = chk
        buffer[6] = ArduinoCommands.SET_STARTUP_MODE_CMD.cmd
        buffer[7] = mode
        return buffer
    }
}
