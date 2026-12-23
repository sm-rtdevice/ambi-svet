package com.svet.transport

import com.svet.config.ConnectConfig
import io.github.oshai.kotlinlogging.KotlinLogging
import jssc.SerialPort
import jssc.SerialPortList

private val log = KotlinLogging.logger {}

/**
 * Вывод на контроллер ленты через последовательный порт (jSSC).
 *
 * @param config параметры подключения
 * @param ledsCount количество светодиодов в кадре
 */
class SerialLedTransport(
    private val config: ConnectConfig,
    private val ledsCount: Int
) : LedTransport {

    private val encoder = AdaFrameEncoder(ledsCount)
    private val port = SerialPort(config.portNumber)

    override fun open(): Boolean {
        if (config.detectPorts) {
            val portNames = SerialPortList.getPortNames()
            if (portNames.isEmpty()) {
                log.warn { "No available com ports found" }
                return false
            }
            portNames.forEach { log.info { "Available com port: $it" } }
        }

        log.info { "Connect to port ${config.portNumber}" }
        return try {
            port.openPort()
            port.setParams(
                SerialPort.BAUDRATE_115200,
                SerialPort.DATABITS_8,
                SerialPort.STOPBITS_1,
                SerialPort.PARITY_NONE
            )
            // контроллер перезагружается при открытии порта
            Thread.sleep(config.arduinoRebootTimeout)
            log.info { "Connect to port ${config.portNumber} success" }
            true
        } catch (ex: Exception) {
            log.error(ex) { "Connect to port ${config.portNumber}" }
            false
        }
    }

    override fun send(frame: IntArray): Boolean {
        // предыдущий кадр ещё не ушёл: пропускаем новый, чтобы не копить задержку
        if (port.outputBufferBytesCount > 0) return false
        return port.writeBytes(encoder.encode(frame))
    }

    /**
     * Отправляет служебную команду контроллера.
     *
     * @param packet готовый пакет команды
     */
    fun sendCommand(packet: ByteArray) {
        port.writeBytes(packet)
        awaitDrain()
    }

    /** Гасит ленту и дожидается передачи данных. */
    fun sendBlack() {
        if (!port.isOpened) return
        try {
            awaitDrain()
            port.writeBytes(encoder.encode(IntArray(ledsCount)))
            awaitDrain()
        } catch (ex: Exception) {
            log.error(ex) { "Send black frame to port ${config.portNumber}" }
        }
    }

    override fun close() {
        if (!port.isOpened) return
        try {
            port.closePort()
            log.info { "Disconnect from port ${config.portNumber} success" }
        } catch (ex: Exception) {
            log.error(ex) { "Disconnect from port ${config.portNumber}" }
        }
    }

    private fun awaitDrain() {
        val deadline = System.currentTimeMillis() + DRAIN_TIMEOUT_MILLIS
        while (port.outputBufferBytesCount > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(1)
        }
        // запас на передачу из буфера USB-адаптера
        Thread.sleep(ADAPTER_DELAY_MILLIS)
    }

    private companion object {
        const val DRAIN_TIMEOUT_MILLIS = 500L
        const val ADAPTER_DELAY_MILLIS = 50L
    }
}
