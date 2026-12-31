package com.svet.config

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
)
