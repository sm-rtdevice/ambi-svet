# ambient-svet

Динамическая фоновая подсветка монитора (ambilight) и цветомузыка на адресной светодиодной ленте.

## Содержание

- [О проекте](#о-проекте)
- [Поддерживаемые операционные системы и контроллеры](#поддерживаемые-операционные-системы-и-контроллеры)
- [Используемые технологии](#используемые-технологии)
- [Сборка проекта и запуск](#сборка-проекта-и-запуск)
- [Конвейер обработки данных](#конвейер-обработки-данных)
- [Настройка режимов и аргументы командной строки](#настройка-режимов-и-аргументы-командной-строки)
- [Диагностика](#диагностика)

## О проекте

Консольная программа на Kotlin, которая управляет адресной лентой через контроллер, подключённый по USB.

Режимы:

- **Захват экрана** - усреднённые цвета областей по краям экрана выводятся на ленту.
- **Цветомузыка** - спектр сигнала с микрофона.
- **Статический цвет и эффекты** - сплошной цвет, мерцание, градиент, проверка ленты.

Отдельный модуль `:simulator` показывает ленту прямо на экране и позволяет отлаживать режимы без железа.

Раскладка по умолчанию - 94 светодиода: 32 сверху, по 18 слева и справа, по 13 снизу с каждой стороны выреза.

Структура проекта:

| Путь | Назначение |
|---|---|
| `core` | источники, движки эффектов, конвейер вывода, транспорт, конфигурация |
| `app` | консольное приложение |
| `simulator` | предпросмотр на экране |
| `screen/macos`, `screen/windows`, `screen/linux` | нативный захват экрана |
| `ambient-controller` | прошивки контроллеров |
| `config` | файлы конфигурации |
| `driver` | драйвер USB-UART CH340/CH341 для Windows |

## Поддерживаемые операционные системы и контроллеры

Цель проекта - 60 кадров в секунду и работа на Windows 10-11, Ubuntu 24.04 и новее, macOS 15 и новее.

### Операционные системы

| ОС | Нативный захват | Особенности | Статус проверки |
|---|---|---|---|
| macOS 15+, Apple Silicon | ScreenCaptureKit | нужно разрешение на запись экрана, для цветомузыки - на микрофон | сборка и захват проверены |
| Windows 10-11, x64 и ARM64 | DXGI Desktop Duplication | отдельная нативная сборка не нужна | на Windows не проверялся |
| Ubuntu 24.04+, Wayland | XDG Desktop Portal + PipeWire | при первом запуске диалог выбора монитора | на реальной системе не проверялся |

Если нативного захвата нет (Mac на Intel, сеанс X11), используется AWT Robot. Он заметно медленнее: около 18-20 кадров в
секунду на macOS.

### Контроллеры

Лента WS2812B / WS2813, 94 светодиода.

| Контроллер | Скорость порта | Частота кадров | Пин данных | Плавный переход |
|---|---|---|---|---|
| Arduino Nano | 115200 | до 30 | 13 | нет |
| ESP32-C3 (мост CH343P) | 460800 | до 60 | GPIO4 | да |

Прошивки на железе с текущей версией программы ещё не проверялись.

Количество светодиодов задано и в прошивке (`NUM_LEDS`, `LED_COUNT`), и в конфигурации захвата (`ledsCount`). Значения
должны совпадать.

## Используемые технологии

- JDK 25, Kotlin 2.5.0
- Gradle 9.9.4 (Kotlin DSL, Version Catalog `gradle/libs.versions.toml`), внешний, без wrapper
- Foreign Function & Memory API для вызова нативного кода без JNI и JNA
- Swift (macOS), C (Linux), COM-интерфейсы DXGI и Direct3D 11 (Windows)
- Java Sound для захвата звука, AWT и Swing для запасного захвата и симулятора

### Зависимости

| Библиотека | Версия | Назначение | Лицензия |
|---|---|---|---|
| [jSerialComm](https://github.com/Fazecast/jSerialComm) | 2.11.4 | работа с COM-портом | LGPL 3.0 или Apache 2.0 |
| [JTransforms](https://github.com/wendykierp/JTransforms) | 3.2 | преобразование Фурье | BSD 2-Clause |
| [jackson-databind](https://github.com/FasterXML/jackson-databind) | 2.23.1 | конфигурация в JSON | Apache 2.0 |
| [kotlin-logging](https://github.com/oshai/kotlin-logging) | 8.0.7 | логирование | Apache 2.0 |
| [Logback](https://logback.qos.ch) | 1.6.10 | вывод логов | EPL или LGPL 2.1 |
| [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | 1.11.0 | подключена в `core` | Apache 2.0 |
| [kotlinx-benchmark](https://github.com/Kotlin/kotlinx-benchmark) | 0.6.0 | бенчмарки | Apache 2.0 |
| [JUnit](https://junit.org) | 6.1.3 | тесты | EPL 2.0 |

Библиотеки прошивок:

| Библиотека | Версия | Контроллер | Лицензия |
|---|---|---|---|
| [FastLED](https://github.com/FastLED/FastLED) | 3.5.0 | Arduino Nano | MIT |
| [NeoPixelBus](https://github.com/Makuna/NeoPixelBus) | 2.8.4 | ESP32-C3 | LGPL 3.0 |

Репозиторий артефактов jSerialComm: https://mvnrepository.com/artifact/com.fazecast/jSerialComm.
Примеры использования: https://github.com/Fazecast/jSerialComm/wiki.

## Сборка проекта и запуск

### Требования

- JDK 25 (`JAVA_HOME` или `java` в `PATH`)
- Gradle 9.9.4

Все команды выполняются из корня проекта.

### Нативные библиотеки

Нативная часть собирается только на той ОС, для которой предназначена, и попадает внутрь jar. Кросс-сборки нет: для
каждой ОС проект собирается на ней самой.

**macOS (Apple Silicon)** - нужны Xcode Command Line Tools:

```bash
xcode-select --install
gradle :screen:macos:compileSwift
```

Разрешение на запись экрана, проверка результата и разбор ошибок: [сборка библиотеки захвата для macOS](screen/macos/README.md).

**Linux (Ubuntu)** - нужны компилятор и файлы для разработки PipeWire и GLib:

```bash
sudo apt install gcc pkg-config libpipewire-0.3-dev libglib2.0-dev
gradle :screen:linux:compileNative
```

Без этих пакетов `gradle build` на Linux завершается ошибкой в задаче `:screen:linux:compileNative`. Проверка
результата и разбор ошибок: [сборка библиотеки захвата для Linux](screen/linux/README.md).

**Windows** - дополнительных инструментов не нужно, модуль написан на Kotlin.

Задачи `compileSwift` и `compileNative` запускаются и сами при обычной сборке.

### Сборка

```bash
gradle build                 # все модули и тесты
gradle :app:installDist      # дистрибутив в app/build/install/app
```

### Запуск из консоли

macOS и Linux:

```bash
./app/build/install/app/bin/app
./app/build/install/app/bin/app 12
./app/build/install/app/bin/app 0 --capture=robot
```

Windows:

```bat
app\build\install\app\bin\app.bat
app\build\install\app\bin\app.bat 12
```

Конфигурация читается из каталога `config` **относительно текущего каталога**, поэтому запускать следует из корня
проекта.

Остановка: Enter или Ctrl+C. Перед выходом лента гасится.

`gradle :app:run` подходит только для коротких команд (`1`, `2`, `13`, `14`). Он не передаёт программе ввод с консоли,
поэтому длительные режимы сразу завершатся, а каталогом конфигурации будет `app/config`.

```bash
gradle :app:run --args="14"
```

### Прошивка контроллера

**Arduino Nano**: скетч `ambient-controller/arduino/sketch/ambi_svet/ambi_svet.ino`, библиотека FastLED 3.5.0 (архив в
`ambient-controller/arduino/libraries`, [инструкция по установке](http://www.arduino.cc/en/Guide/Libraries)).

**ESP32-C3**: скетч `ambient-controller/esp-32-c3/sketch/ambi_svet/ambi_svet.ino`.

- плата `ESP32C3 Dev Module`;
- ядро `esp32 by Espressif Systems` 3.3.x (с ядром 4.x NeoPixelBus не собирается);
- библиотека `NeoPixelBus by Makuna` 2.8.4.

Для Windows драйвер моста CH340/CH341 лежит в `driver/CH341SER.7z`.

### Симулятор

Запуск из IDE: `main` в модуле `:simulator` (`com.svet.SimulatorKt`), рабочий каталог - корень проекта. Задачи для
запуска из консоли пока нет.

| Аргументы | Что показывает |
|---|---|
| `capture` (по умолчанию) | области захвата и цвета светодиодов, выход по ESC |
| `music [чувствительность, дБ] [--on-top]` | ленту по периметру экрана, центр свободен |
| `equalizer [чувствительность, дБ] [--on-top]` | 16-полосный эквалайзер на весь экран |

- `--on-top` - держать окна поверх остальных.
- `--capture=auto|native|robot` - способ захвата в режиме `capture`.
- В режимах `music` и `equalizer` выход по ESC после клика по окну или по Ctrl+C.

### Бенчмарки

Бенчмарки JMH лежат в `core/src/benchmark` и в сборку приложения не входят.

| Команда | Что измеряет |
|---|---|
| `gradle :core:benchmarkSmokeBenchmark` | быстрая проверка, что бенчмарки алгоритмов запускаются |
| `gradle :core:benchmarkBenchmark` | алгоритмы: усреднение цветов, звук, эффекты, конвейер вывода |
| `gradle :core:benchmarkCaptureBenchmark` | захват экрана: нативный и Robot |
| `gradle :core:benchmarkNativeCaptureBenchmark` | только нативный захват |

Отчёты: `core/build/reports/benchmarks/`.

Захват экрана:

- нужен графический сеанс; на macOS - разрешение на запись экрана для терминала или IDE;
- на время замера нативного захвата в левом верхнем углу мигает окно, его не нужно перекрывать;
- на Linux в диалоге портала выберите монитор с этим окном. Рабочий каталог бенчмарков - `core`, поэтому токен доступа
  хранится в `core/config`, отдельно от токена приложения.

Результаты нативного захвата:

- `nextFrame` - время до следующего нового кадра, не меньше периода `targetFps` (30, 60, 120) и обновления монитора;
- `latestFrame` - цена вызова `capture()`, когда нового кадра обычно нет.

## Конвейер обработки данных

Архитектура: **источники -> движки эффектов -> единый конвейер вывода**. Движки не знают, откуда берётся экран и куда
уходит кадр.

```mermaid
flowchart LR
    subgraph sources [Источники]
        screen["ScreenSource<br/>нативный или Robot"]
        mic["AudioCapturer<br/>44,1 кГц, моно"]
    end

    subgraph engines [Движки FrameGenerator]
        ambi["ScreenAmbilightGenerator<br/>AmbilightEngine"]
        music["ColorMusicGenerator<br/>AudioAnalyzer + SpectrumRenderer"]
        effects["Эффекты<br/>blink, gradient, random, test"]
    end

    subgraph output [OutputPipeline]
        buffer["FrameBuffer<br/>тройной буфер"]
        post["PostProcessor"]
    end

    subgraph transports [LedTransport]
        serial["SerialLedTransport"]
        preview["PreviewTransport<br/>симулятор"]
    end

    screen -- "IntArray пикселей" --> ambi
    mic -- "PCM 16 бит" --> music
    ambi --> buffer
    music --> buffer
    effects --> buffer
    buffer --> post
    post --> serial
    post --> preview
    serial -- "USB-UART, протокол Ada" --> controller["Контроллер"] --> strip["Лента"]
```

Кадр внутри конвейера - `IntArray` цветов `0xRRGGBB`, по одному на светодиод. В горячем цикле объекты на пиксель не
создаются.

### Потоки

```mermaid
sequenceDiagram
    participant P as frame-producer
    participant B as FrameBuffer
    participant T as frame-ticker
    participant L as LedTransport

    loop с частотой fps
        P->>P: generator.generate(backBuffer)
        P->>B: publish()
    end
    loop с частотой fps
        T->>B: latest()
        B-->>T: последний кадр
        T->>T: postProcessor.process()
        T->>L: send()
    end
```

- Потоки независимы: медленный захват не останавливает вывод, повторяется последний кадр.
- Если предыдущий кадр ещё не ушёл в порт, новый пропускается.
- `PostProcessor` умеет сглаживание, яркость и гамму; сейчас с настройками по умолчанию кадр не меняется.
- Пакет кадра: `Ada`, старший и младший байты длины, контрольный байт `hi ^ lo ^ 0x55`, затем RGB. Для 94 светодиодов
  это 288 байт, около 25 мс на 115200 бод и 6 мс на 460800 бод.

## Настройка режимов и аргументы командной строки

### Режимы приложения

Первый аргумент - номер режима, далее его параметры. Без аргумента или с неизвестным номером запускается захват экрана.

| Режим | Параметры | Действие |
|---|---|---|
| `0` | - | захват экрана (по умолчанию) |
| `1` | `r g b save` | сплошной цвет; `r g b` 0..255, `save` 1 - запомнить в контроллере |
| `2` | `0` или `1` | показывать запомненный цвет при включении контроллера |
| `6`, `7` | - | выход |
| `8` | - | случайные цвета минимальной яркости |
| `9` | - | мерцание |
| `10` | - | градиент |
| `11` | `количество` | проверка ленты зелёным; для ESP32-C3 количество должно совпадать с `LED_COUNT` |
| `12` | - | цветомузыка |
| `13` | `0` или `1` | плавный переход между кадрами (только ESP32-C3) |
| `14` | - | сведения об устройстве |
| `3`, `4`, `5`, `999` | - | не поддерживаются |

```bash
./app/build/install/app/bin/app 1 128 92 30 1   # запомнить тёплый цвет
./app/build/install/app/bin/app 2 1             # выводить его после загрузки контроллера на светодиодную ленту
```

Коды завершения: `0` - успех, `1` - не хватает параметра, `2` - неверный параметр, `3` - не поддерживается или нет связи
с контроллером.

### Способ захвата экрана

Флаг `--capture` можно ставить в любом месте. Порядок выбора: флаг, затем `captureMethod` из конфигурации, затем `auto`.

| Значение | Поведение |
|---|---|
| `auto` | нативный захват, при неудаче Robot |
| `native` | только нативный, без отката |
| `robot` | только AWT Robot |

### Подключение: `config/connect-config.json`

```json
{
  "portNumber": "auto",
  "detectPorts": true,
  "arduinoRebootTimeout": 1500,
  "baudRate": 115200,
  "fps": 30
}
```

| Поле | Значение |
|---|---|
| `portNumber` | `auto` или имя порта (`COM3`, `/dev/ttyUSB0`, `/dev/cu.usbserial-...`) |
| `detectPorts` | выводить в лог список портов |
| `arduinoRebootTimeout` | пауза после открытия порта, мс |
| `baudRate` | скорость порта, как в прошивке |
| `fps` | частота кадров |

Автопоиск (`auto`) проверяет только порты с мостами CH340, CH343 и FT232, первым - порт из `config/last-port`. Значения
`baudRate` и `fps` в этом случае берутся от найденного устройства.

### Захват: `config/capture-config.json`

Файл необязателен. Без него области захвата строятся по разрешению экрана.

| Поле | По умолчанию | Значение |
|---|---|---|
| `topCount`, `leftCount`, `rightCount` | 32, 18, 18 | светодиоды по сторонам |
| `bottomCountL`, `bottomCountR` | 13, 13 | светодиоды снизу |
| `ledsCount` | 94 | всего, равно сумме сторон |
| `width`, `height` | разрешение экрана | система координат областей |
| `captureRegionWidth`, `captureRegionHeight` | 50, 50 | размер области усреднения, пикселей |
| `bottomCutout` | 200 | вырез снизу по центру, пикселей |
| `positions` | вычисляются | координаты левого верхнего угла каждой области |
| `captureMethod` | `auto` | способ захвата |
| `captureFrameWidth` | 384 | желаемая ширина кадра нативного захвата |

Если файл есть, он должен содержать `positions` для всех светодиодов: значения по умолчанию не создаются.
Программа сама этот файл не создаёт. При другом разрешении экрана координаты масштабируются.

### Прочие файлы в `config`

- `last-port` - порт, на котором контроллер был найден в прошлый раз.
- `screencast-token` - токен восстановления доступа к экрану (Linux). Удалите его, чтобы выбрать другой монитор.

## Диагностика

Список портов и VID:PID выводится в лог при запуске.

**Linux**:

```bash
dmesg | grep -i -E "tty|serial|ftdi|ch34"
ls -la /dev/tty*
stty -F /dev/ttyUSB0 -a
sudo usermod -aG dialout $USER   # доступ к порту, затем перезайти в систему
```

**macOS**:

```bash
ls -la /dev/cu.*
```

Разрешения на запись экрана и микрофон выдаются программе, из которой сделан запуск (терминал или IDE), в разделе
"Конфиденциальность и безопасность" системных настроек.
