# ambient-svet
# Dynamic ambient light for pc monitor

# Ambient свет программа для работы с контроллером динамической фоновой подсветки

### Библиотека jSerialComm для работы с COM-портом, примеры работы:
https://github.com/Fazecast/jSerialComm/wiki

### Репозиторий библиотеки
https://mvnrepository.com/artifact/com.fazecast/jSerialComm

### Библиотека FastLED для работы с адресной светодиодной лентой
https://github.com/FastLED/FastLED

### Команды для linux
### Display Detected System’s Serial Support Under Linux
dmesg | grep tty

### A note about USB based serial ports
dmesg | grep -i serial dmesg | grep -i FTDI

### запуск симулятора (отладка без ленты):
Запуск из IDEA: `main` в модуле `:simulator` (`com.svet.SimulatorKt`), аргументы `capture` (по умолчанию),
`music [чувствительность, дБ] [--on-top]` или `equalizer [чувствительность, дБ] [--on-top]`.

`equalizer` - 16-полосный эквалайзер на весь экран, выход по ESC.

### способ захвата экрана (приложение и симулятор):
`--capture=auto|native|robot`, по умолчанию значение `captureMethod` из `config/capture-config.json`, иначе `auto`.
Нативный захват есть на macOS (Apple Silicon): модуль `:screen:macos`, для сборки нужны Xcode Command Line Tools,
при запуске нужно разрешение на запись экрана. На других системах `auto` использует AWT Robot.
Ширина кадра нативного захвата: `captureFrameWidth`, по умолчанию 384.
```
gradle :app:run --args="--capture=robot"
```

### контроллер ленты:
`config/connect-config.json`: `portNumber`, `baudRate` и `fps`.

| Контроллер | baudRate | fps |
|---|---|---|
| Arduino Nano | 115200 | до 30 |
| ESP32-C3 | 460800 | до 60 |

Автопоиск: `"portNumber": "auto"`, это значение по умолчанию. Проверяются только порты с мостами CH340, CH343 и FT232, первым -
порт из `config/last-port` (где контроллер был найден в прошлый раз). `baudRate` берётся по ответившей
скорости, `fps` - из ответа устройства, значения из конфигурации не используются.

Команды контроллеру (первые аргументы приложения): `13 0|1` - плавный переход между кадрами
(только ESP32-C3), `14` - сведения об устройстве.
```
gradle :app:run --args="14"
```

### запуск фоновой подсветки:
```
java -jar app-0.0.1-jar-with-dependencies.jar
```

ls -la /dev/tty*
stty -F /dev/tty -a