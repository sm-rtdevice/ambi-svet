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

        log.info { "Connect to port ${config.portNumber} at ${config.baudRate} baud" }
        return try {
            val serialPort = SerialPort.getCommPort(config.portNumber)
            serialPort.setComPortParameters(config.baudRate, DATA_BITS, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY)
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
        return serialPort.bytesAwaitingWrite() <= 0 && write(serialPort, encoder.encode(frame))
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

    /**
     * Запрашивает сведения об устройстве.
     *
     * @return null, если устройство не ответило
     */
    fun identify(): DeviceInfo? {
        val serialPort = port ?: return null
        repeat(IDENTIFY_ATTEMPTS) {
            // приветствие после перезагрузки и прежние ответы не нужны
            discardInput(serialPort)
            if (sendCommand(AdaPacket.identify())) {
                readDeviceInfo(serialPort)?.let { return it }
            }
        }
        return null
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

    private fun discardInput(serialPort: SerialPort) {
        val buffer = ByteArray(READ_BUFFER_SIZE)
        var discarded = 0
        // ограничение на случай устройства, которое передаёт без остановки
        while (discarded < MAX_RESPONSE_LENGTH && serialPort.bytesAvailable() > 0) {
            val count = serialPort.readBytes(buffer, minOf(serialPort.bytesAvailable(), buffer.size))
            if (count <= 0) return
            discarded += count
        }
    }

    private fun readDeviceInfo(serialPort: SerialPort): DeviceInfo? {
        val received = StringBuilder()
        val buffer = ByteArray(READ_BUFFER_SIZE)
        val deadline = System.currentTimeMillis() + RESPONSE_TIMEOUT_MILLIS
        while (System.currentTimeMillis() < deadline && received.length < MAX_RESPONSE_LENGTH) {
            val available = serialPort.bytesAvailable()
            if (available <= 0) {
                Thread.sleep(1)
                continue
            }
            val count = serialPort.readBytes(buffer, minOf(available, buffer.size))
            if (count > 0) {
                received.append(String(buffer, 0, count, Charsets.US_ASCII))
                DeviceInfo.find(received)?.let { return it }
            }
        }
        return null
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
     * @property DATA_BITS количество бит данных
     * @property WRITE_TIMEOUT_MILLIS предельное время записи пакета
     * @property DRAIN_TIMEOUT_MILLIS предельное ожидание опустошения выходной очереди
     * @property ADAPTER_DELAY_MILLIS пауза на передачу из буфера USB-адаптера
     * @property IDENTIFY_ATTEMPTS количество запросов идентификации
     * @property RESPONSE_TIMEOUT_MILLIS ожидание ответа на один запрос
     * @property READ_BUFFER_SIZE размер буфера чтения
     * @property MAX_RESPONSE_LENGTH предельный объём данных, среди которых ищется ответ
     */
    companion object {
        private const val DATA_BITS = 8
        private const val WRITE_TIMEOUT_MILLIS = 500
        private const val DRAIN_TIMEOUT_MILLIS = 500L
        private const val ADAPTER_DELAY_MILLIS = 50L
        private const val IDENTIFY_ATTEMPTS = 3
        private const val RESPONSE_TIMEOUT_MILLIS = 500L
        private const val READ_BUFFER_SIZE = 256
        private const val MAX_RESPONSE_LENGTH = 1024

        /**
         * Регистрирует обработчик завершения программы, который выполнится до того,
         * как библиотека сама закроет порты.
         */
        fun addShutdownHook(hook: Thread) = SerialPort.addShutdownHook(hook)
    }
}
