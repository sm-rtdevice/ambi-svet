package com.svet.transport

import com.fazecast.jSerialComm.SerialPort
import com.svet.config.ConnectConfig
import com.svet.config.OutputConfig
import com.svet.config.StateStore
import io.github.oshai.kotlinlogging.KotlinLogging

private val log = KotlinLogging.logger {}

/**
 * Вывод на контроллер ленты через последовательный порт (jSerialComm).
 *
 * Если порт в конфигурации задан как [ConnectConfig.AUTO_PORT], при открытии выполняется поиск контроллера,
 * и скорость берётся та, на которой он ответил. Контроллер опрашивается и на заданном вручную порту:
 * частота кадров выбирается с учётом его предела, см. [FrameRate].
 *
 * @param config параметры подключения
 * @param ledsCount количество светодиодов в кадре
 * @param requestedFps желаемая частота кадров; null - взять предел контроллера
 */
class SerialLedTransport(
    private val config: ConnectConfig,
    private val ledsCount: Int,
    private val requestedFps: Int? = null
) : LedTransport {

    private val encoder = AdaFrameEncoder(ledsCount)
    private var port: SerialPort? = null
    private var portName = config.port
    private var writeFailed = false

    /** Скорость открытого порта. */
    var baudRate = config.baudRate
        private set

    /** Частота кадров для этого контроллера, определяется при открытии порта. */
    var fps = OutputConfig.DEFAULT_FPS
        private set

    override fun open(): Boolean {
        if (config.detectPorts) {
            val ports = SerialPort.getCommPorts()
            if (ports.isEmpty()) {
                log.warn { "No available com ports found" }
                return false
            }
            ports.forEach {
                log.info {
                    "Available com port: ${it.systemPortPath} (${it.descriptivePortName}), " +
                        "VID:PID ${usbId(it.vendorID)}:${usbId(it.productID)}"
                }
            }
        }

        return try {
            if (config.usesAutoPort()) search() else connect()
        } catch (ex: Exception) {
            log.error(ex) { "Connect to port $portName" }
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
        return sendCommand(serialPort, packet)
    }

    /**
     * Запрашивает сведения об устройстве.
     *
     * @return null, если устройство не ответило
     */
    fun identify(): DeviceInfo? {
        val serialPort = port ?: return null
        return identify(serialPort)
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
            log.error(ex) { "Send black frame to port $portName" }
        }
    }

    override fun close() {
        val serialPort = port ?: return
        if (!serialPort.isOpen) return
        if (serialPort.closePort()) {
            log.info { "Disconnect from port $portName success" }
        } else {
            log.error { "Disconnect from port $portName failed, error code ${serialPort.lastErrorCode}" }
        }
    }

    private fun connect(): Boolean {
        log.info { "Connect to port $portName at $baudRate baud" }
        // для несуществующего имени jSerialComm бросает исключение
        val serialPort = try {
            openPort(portName, baudRate)
        } catch (ex: Exception) {
            log.warn(ex) { "Connect to port $portName" }
            null
        }
        if (serialPort == null) {
            log.error {
                "Cannot open port $portName. Check the port name or set connect.port to " +
                    "\"${ConnectConfig.AUTO_PORT}\" in svet-config.json"
            }
            return false
        }
        port = serialPort
        log.info { "Connect to port $portName success" }

        val device = identify(serialPort)
        if (device == null) {
            log.warn { "Device did not respond. Check port, baudRate and firmware version" }
        }
        selectFps(device)
        return true
    }

    private fun selectFps(device: DeviceInfo?) {
        val requested = requestedFps
        val deviceMaxFps = device?.maxFps?.takeIf { it > 0 }
        fps = FrameRate.resolve(requested, deviceMaxFps, FrameRate.portLimit(baudRate, ledsCount))

        if (requested != null) {
            if (deviceMaxFps == null) {
                log.warn { "fps $requested cannot be checked: controller limit is unknown" }
            }
            if (requested > fps) {
                log.warn { "fps $requested exceeds the limit of controller or port, using $fps" }
            }
        }
        log.info { "Frame rate: $fps fps" }
    }

    private fun search(): Boolean {
        val ports = SerialPort.getCommPorts().map {
            PortInfo(it.systemPortPath, it.vendorID, it.productID, "${it.descriptivePortName} ${it.portDescription}")
        }
        val candidates = PortSearch.candidates(ports, StateStore.lastPort())
        if (candidates.isEmpty()) {
            log.error { "Controller search: no port with a known USB-UART bridge" }
            return false
        }
        if (candidates.any { probe(it) }) return true

        log.error { "Controller search: no device responded. Check the cable and firmware version" }
        return false
    }

    // порт открывается один раз, чтобы не перезагружать контроллер на каждой скорости
    private fun probe(candidate: PortCandidate): Boolean {
        log.info { "Controller search: check port ${candidate.path}" }
        portName = candidate.path
        val serialPort = try {
            openPort(candidate.path, candidate.baudRates.first())
        } catch (ex: Exception) {
            log.warn(ex) { "Connect to port ${candidate.path}" }
            null
        } ?: return false

        var found = false
        try {
            for (rate in candidate.baudRates) {
                if (!serialPort.setBaudRate(rate)) continue
                val device = identify(serialPort) ?: continue

                port = serialPort
                baudRate = rate
                found = true
                StateStore.lastPort(candidate.path)
                log.info { "Controller ${device.board} found on port $portName at $rate baud" }
                selectFps(device)
                break
            }
        } finally {
            if (!found) serialPort.closePort()
        }
        return found
    }

    private fun openPort(name: String, rate: Int): SerialPort? {
        val serialPort = SerialPort.getCommPort(name)
        serialPort.setComPortParameters(rate, DATA_BITS, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY)
        // без блокирующей записи кадр может уйти не целиком; тайм-аут действует только в Windows
        serialPort.setComPortTimeouts(SerialPort.TIMEOUT_WRITE_BLOCKING, 0, WRITE_TIMEOUT_MILLIS)

        if (!serialPort.openPort()) {
            log.error { "Connect to port $name failed, error code ${serialPort.lastErrorCode}" }
            return null
        }
        // контроллер перезагружается при открытии порта
        Thread.sleep(config.controllerRebootTimeout)
        return serialPort
    }

    private fun sendCommand(serialPort: SerialPort, packet: ByteArray): Boolean {
        val sent = write(serialPort, packet)
        awaitDrain(serialPort)
        return sent
    }

    private fun identify(serialPort: SerialPort): DeviceInfo? {
        repeat(IDENTIFY_ATTEMPTS) {
            // приветствие после перезагрузки и прежние ответы не нужны
            discardInput(serialPort)
            if (sendCommand(serialPort, AdaPacket.identify())) {
                readDeviceInfo(serialPort)?.let { return it }
            }
        }
        return null
    }

    private fun usbId(id: Int): String = if (id > 0) "%04X".format(id) else "----"

    private fun write(serialPort: SerialPort, packet: ByteArray): Boolean {
        val written = serialPort.writeBytes(packet, packet.size)
        if (written == packet.size) {
            writeFailed = false
            return true
        }
        // вызывается в горячем цикле: сообщаем только о первом сбое подряд
        if (!writeFailed) {
            writeFailed = true
            log.warn { "Write to port $portName failed: $written of ${packet.size} bytes" }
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
