package com.svet.config

/**
 * Конфигурация подключения к контроллеру.
 *
 * @property portNumber имя последовательного порта или [AUTO_PORT] (по умолчанию) для поиска контроллера
 * @property detectPorts выводить в лог список доступных портов перед подключением
 * @property arduinoRebootTimeout пауза на перезагрузку контроллера после открытия порта, мс
 * @property baudRate скорость порта, совпадает со скоростью в прошивке: Arduino Nano 115200, ESP32-C3 460800
 * @property fps частота кадров: Arduino Nano до 30, ESP32-C3 до 60
 *
 * При поиске контроллера [baudRate] и [fps] определяются по найденному устройству.
 **/
class ConnectConfig {
    var portNumber: String = AUTO_PORT
    var detectPorts: Boolean = true
    var arduinoRebootTimeout = 1500L
    var baudRate = DEFAULT_BAUD_RATE
    var fps = DEFAULT_FPS

    // не isAutoPort: Jackson принял бы такой метод за поле конфигурации
    fun usesAutoPort(): Boolean = portNumber.equals(AUTO_PORT, ignoreCase = true)

    /**
     * @property AUTO_PORT значение [portNumber], включающее поиск контроллера
     * @property DEFAULT_BAUD_RATE скорость порта по умолчанию
     * @property DEFAULT_FPS частота кадров по умолчанию
     */
    companion object {
        const val AUTO_PORT = "auto"
        const val DEFAULT_BAUD_RATE = 115_200
        const val DEFAULT_FPS = 30
    }
}
