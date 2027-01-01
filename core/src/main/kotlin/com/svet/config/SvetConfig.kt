package com.svet.config

import com.svet.enums.CaptureMethod

/**
 * Конфигурация приложения, файл `config/svet-config.json`. Каждое поле соответствует секции файла.
 *
 * Отсутствующие секции и значения берутся по умолчанию. Чтение и проверка - [ConfigFile].
 *
 * @param connect подключение к контроллеру
 * @param strip светодиодная лента
 * @param capture захват экрана
 * @param output вывод кадров
 */
data class SvetConfig(
    val connect: ConnectConfig = ConnectConfig(),
    val strip: StripConfig = StripConfig(),
    val capture: CaptureConfig = CaptureConfig(),
    val output: OutputConfig = OutputConfig()
) {

    /**
     * Накладывает аргументы запуска: они имеют приоритет над файлом. null - аргумент не задан.
     * Значения проверяет разбор аргументов.
     *
     * @param port имя порта или `auto`
     * @param fps желаемая частота кадров; 0 - взять предел контроллера
     * @param captureMethod способ захвата экрана
     */
    fun withArguments(
        port: String? = null,
        fps: Int? = null,
        captureMethod: CaptureMethod? = null
    ): SvetConfig = copy(
        connect = connect.copy(port = port ?: connect.port),
        capture = capture.copy(method = captureMethod ?: capture.method),
        output = output.copy(fps = fps ?: output.fps)
    )
}
