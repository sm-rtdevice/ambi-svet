package com.svet.transport

import com.svet.transport.Utils.hiLoChk

/**
 * Кодирование кадра в пакет протокола Ada: заголовок из 6 байт и по 3 байта RGB на светодиод.
 *
 * @param ledsCount количество светодиодов
 */
class AdaFrameEncoder(ledsCount: Int) {

    private val packet = ByteArray(HEADER_SIZE + ledsCount * 3)

    init {
        val [hi, lo, chk] = hiLoChk(ledsCount * 3)
        packet[0] = 'A'.code.toByte()
        packet[1] = 'd'.code.toByte()
        packet[2] = 'a'.code.toByte()
        packet[3] = hi
        packet[4] = lo
        packet[5] = chk
    }

    /**
     * @param frame цвета светодиодов 0xRRGGBB
     * @return пакет; массив действителен до следующего вызова
     */
    fun encode(frame: IntArray): ByteArray {
        for (i in frame.indices) {
            val color = frame[i]
            val offset = HEADER_SIZE + 3 * i
            packet[offset] = (color shr 16).toByte()
            packet[offset + 1] = (color shr 8).toByte()
            packet[offset + 2] = color.toByte()
        }
        return packet
    }

    private companion object {
        const val HEADER_SIZE = 6
    }
}
