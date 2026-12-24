package com.svet.transport

import com.fazecast.jSerialComm.SerialPort
import com.svet.config.ConnectConfig
import io.github.oshai.kotlinlogging.KotlinLogging

private val log = KotlinLogging.logger {}

/**
 * Вывод на контроллер ленты через последовательный порт (jSerialComm).
 *
 * @param config параметры подключения
 * @param ledsCount количество светодиодов в кадре
 */
class SerialLedTransport(
    private val config: ConnectConfig,
    private val ledsCount: Int
) : LedTransport {

    private val encoder = AdaFrameEncoder(ledsCount)
    private var port: SerialPort? = null
    private var writeFailed = false

    override fun open(): Boolean {
        if (config.detectPorts) {
            val ports = SerialPort.getCommPorts()
            if (ports.isEmpty()) {
                log.warn { "No available com ports found" }
                return false
            }
            ports.forEach {
                log.info { "Available com port: ${it.systemPortPath} (${it.descriptivePortName})" }
            }
        }

        log.info { "Connect to port ${config.portNumber}" }
        return try {
            val serialPort = SerialPort.getCommPort(config.portNumber)
            serialPort.setComPortParameters(BAUD_RATE, DATA_BITS, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY)
            // без блокирующей записи кадр может уйти не целиком; таймаут действует только в Windows
            serialPort.setComPortTimeouts(SerialPort.TIMEOUT_WRITE_BLOCKING, 0, WRITE_TIMEOUT_MILLIS)

            if (!serialPort.openPort()) {
                log.error { "Connect to port ${config.portNumber} failed, error code ${serialPort.lastErrorCode}" }
                return false
            }
            port = serialPort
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
        val serialPort = port ?: return false
        // предыдущий кадр ещё не ушёл: пропускаем новый, чтобы не копить задержку
        if (serialPort.bytesAwaitingWrite() > 0) return false
        return write(serialPort, encoder.encode(frame))
    }

    /**
     * Отправляет служебную команду контроллера.
     *
     * @param packet готовый пакет команды
     * @return false, если пакет не передан целиком
     */
    fun sendCommand(packet: ByteArray): Boolean {
        val serialPort = port ?: return false
        val sent = write(serialPort, packet)
        awaitDrain(serialPort)
        return sent
    }

    /** Гасит ленту и дожидается передачи данных. */
    fun sendBlack() {
        val serialPort = port ?: return
        if (!serialPort.isOpen) return
        try {
            awaitDrain(serialPort)
            write(serialPort, encoder.encode(IntArray(ledsCount)))
            awaitDrain(serialPort)
        } catch (ex: Exception) {
            log.error(ex) { "Send black frame to port ${config.portNumber}" }
        }
    }

    override fun close() {
        val serialPort = port ?: return
        if (!serialPort.isOpen) return
        if (serialPort.closePort()) {
            log.info { "Disconnect from port ${config.portNumber} success" }
        } else {
            log.error { "Disconnect from port ${config.portNumber} failed, error code ${serialPort.lastErrorCode}" }
        }
    }

    private fun write(serialPort: SerialPort, packet: ByteArray): Boolean {
        val written = serialPort.writeBytes(packet, packet.size)
        if (written == packet.size) {
            writeFailed = false
            return true
        }
        // вызывается в горячем цикле: сообщаем только о первом сбое подряд
        if (!writeFailed) {
            writeFailed = true
            log.warn { "Write to port ${config.portNumber} failed: $written of ${packet.size} bytes" }
        }
        return false
    }

    private fun awaitDrain(serialPort: SerialPort) {
        val deadline = System.currentTimeMillis() + DRAIN_TIMEOUT_MILLIS
        while (serialPort.bytesAwaitingWrite() > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(1)
        }
        // запас на передачу из буфера USB-адаптера; так же нужен когда драйвер не сообщает размер очереди
        Thread.sleep(ADAPTER_DELAY_MILLIS)
    }

    /**
     * @property BAUD_RATE скорость порта, совпадает со скоростью в прошивке
     * @property DATA_BITS количество бит данных
     * @property WRITE_TIMEOUT_MILLIS предельное время записи пакета
     * @property DRAIN_TIMEOUT_MILLIS предельное ожидание опустошения выходной очереди
     * @property ADAPTER_DELAY_MILLIS пауза на передачу из буфера USB-адаптера
     */
    companion object {
        private const val BAUD_RATE = 115_200
        private const val DATA_BITS = 8
        private const val WRITE_TIMEOUT_MILLIS = 500
        private const val DRAIN_TIMEOUT_MILLIS = 500L
        private const val ADAPTER_DELAY_MILLIS = 50L

        /**
         * Регистрирует обработчик завершения программы, который выполнится до того,
         * как библиотека сама закроет порты.
         */
        fun addShutdownHook(hook: Thread) = SerialPort.addShutdownHook(hook)
    }
}
