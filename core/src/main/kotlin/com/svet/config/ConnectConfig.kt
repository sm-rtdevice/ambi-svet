package com.svet.config

/**
 * Конфигурация подключения к контроллеру.
 *
 * @property portNumber имя последовательного порта
 * @property detectPorts выводить в лог список доступных портов перед подключением
 * @property arduinoRebootTimeout пауза на перезагрузку контроллера после открытия порта, мс
 * @property baudRate скорость порта, совпадает со скоростью в прошивке: Arduino Nano 115200, ESP32-C3 460800
 * @property fps частота кадров: Arduino Nano до 30, ESP32-C3 до 60
 **/
class ConnectConfig {
    var portNumber: String = "COM1"
    var detectPorts: Boolean = true
    var arduinoRebootTimeout = 1500L
    var baudRate = DEFAULT_BAUD_RATE
    var fps = DEFAULT_FPS

    /**
     * @property DEFAULT_BAUD_RATE скорость порта по умолчанию
     * @property DEFAULT_FPS частота кадров по умолчанию
     */
    companion object {
        const val DEFAULT_BAUD_RATE = 115_200
        const val DEFAULT_FPS = 30
    }
}
