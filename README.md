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

### запуск фоновой подсветки:
```
java -jar app-0.0.1-jar-with-dependencies.jar
```

ls -la /dev/tty*
stty -F /dev/tty -a