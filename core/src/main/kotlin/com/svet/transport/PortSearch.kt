package com.svet.transport

/**
 * Последовательный порт компьютера.
 *
 * @param path системное имя порта
 * @param vendorId USB VID; меньше или равен 0, если неизвестен
 * @param productId USB PID; меньше или равен 0, если неизвестен
 * @param description описание порта
 */
data class PortInfo(
    val path: String,
    val vendorId: Int,
    val productId: Int,
    val description: String
)

/**
 * Порт, на котором может быть контроллер.
 *
 * @param path системное имя порта
 * @param baudRates скорости в порядке проверки
 */
data class PortCandidate(
    val path: String,
    val baudRates: List<Int>
)

/**
 * Отбор портов для автопоиска контроллера по USB-UART мосту.
 *
 * VID/PID описывают мост, а не контроллер: они задают только порядок скоростей, решает ответ устройства.
 *
 * @property nanoFirst порядок скоростей для мостов Arduino Nano
 * @property esp32First порядок скоростей для моста ESP32-C3
 * @property bridges известные мосты
 */
object PortSearch {

    private val nanoFirst = listOf(115_200, 460_800)
    private val esp32First = listOf(460_800, 115_200)

    private val bridges = listOf(
        Bridge(0x1A86, 0x55D3, "CH343", esp32First), // ESP32-C3
        Bridge(0x1A86, 0x7523, "CH340", nanoFirst),  // клоны Nano
        Bridge(0x0403, 0x6001, "FT232", nanoFirst)   // оригинальный Nano
    )

    /**
     * Мост опознаётся по VID/PID, а если они не совпали, по описанию порта. Посторонние порты отбрасываются.
     *
     * @param ports все порты компьютера
     * @param lastPort порт, на котором контроллер был найден в прошлый раз
     * @return порты в порядке проверки
     */
    fun candidates(ports: List<PortInfo>, lastPort: String): List<PortCandidate> {
        val paths = ports.mapTo(HashSet()) { it.path }
        return ports
            // в macOS каждое устройство видно дважды, открывать нужно вариант cu
            .filterNot { it.path.startsWith("/dev/tty.") && it.path.replace("/dev/tty.", "/dev/cu.") in paths }
            .mapNotNull { port -> findBridge(port)?.let { PortCandidate(port.path, it.baudRates) } }
            .sortedBy { it.path != lastPort }
    }

    private fun findBridge(port: PortInfo): Bridge? {
        return bridges.firstOrNull { it.vendorId == port.vendorId && it.productId == port.productId }
            ?: bridges.firstOrNull { port.description.contains(it.chip, ignoreCase = true) }
    }

    private class Bridge(
        val vendorId: Int,
        val productId: Int,
        val chip: String,
        val baudRates: List<Int>
    )
}
