package com.svet.config

/**
 * Подключение к контроллеру, секция `connect`.
 *
 * При поиске контроллера [baudRate] определяется по найденному устройству.
 *
 * @param port имя последовательного порта или [AUTO_PORT] для поиска контроллера
 * @param detectPorts выводить в лог список доступных портов перед подключением
 * @param controllerRebootTimeout пауза на перезагрузку контроллера после открытия порта, мс
 * @param baudRate скорость порта, совпадает со скоростью в прошивке: Arduino Nano 115200, ESP32-C3 460800
 */
data class ConnectConfig(
    val port: String = AUTO_PORT,
    val detectPorts: Boolean = true,
    val controllerRebootTimeout: Long = DEFAULT_REBOOT_TIMEOUT,
    val baudRate: Int = DEFAULT_BAUD_RATE
) {

    // не isAutoPort: Jackson принял бы такой метод за поле конфигурации
    fun usesAutoPort(): Boolean = port.equals(AUTO_PORT, ignoreCase = true)

    /**
     * @property AUTO_PORT значение [port], включающее поиск контроллера
     * @property DEFAULT_REBOOT_TIMEOUT пауза на перезагрузку контроллера по умолчанию, мс
     * @property DEFAULT_BAUD_RATE скорость порта по умолчанию
     */
    companion object {
        const val AUTO_PORT = "auto"
        const val DEFAULT_REBOOT_TIMEOUT = 1500L
        const val DEFAULT_BAUD_RATE = 115_200
    }
}
