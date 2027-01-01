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
- [Протокол обмена с контроллером](docs/protocol.md)
- [Схема подключения ленты](docs/wiring.md)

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
| `docs` | протокол и схема подключения |
| `driver` | драйвер USB-UART CH340/CH341 для Windows |

## Поддерживаемые операционные системы и контроллеры

Цель проекта - 60 кадров в секунду и работа на Windows 10-11, Ubuntu 24.04 и новее, macOS 15 и новее.

### Операционные системы

| ОС | Нативный захват | Особенности | Статус проверки |
|---|---|---|---|
| macOS 15+, Apple Silicon | ScreenCaptureKit | нужно разрешение на запись экрана, для цветомузыки - на микрофон | нативный захват проверен |
| Windows 10-11, x64 и ARM64 | DXGI Desktop Duplication | отдельная нативная сборка не нужна | нативный захват проверен |
| Ubuntu 24.04+, Wayland | XDG Desktop Portal + PipeWire | при первом запуске диалог выбора монитора | нативный захват проверен |

Если нативного захвата нет (Mac на Intel, сеанс X11), используется AWT Robot. Он заметно медленнее: около 18-20 кадров в
секунду на macOS.

### Контроллеры

Лента WS2812B / WS2813, 94 светодиода.

| Контроллер | Скорость порта | Частота кадров | Пин данных | Плавный переход |
|---|---|---|---|---|
| Arduino Nano | 115200 | до 30 | 13 | нет |
| ESP32-C3 (мост CH343P) | 460800 | до 60 | GPIO4 | да |

Прошивки на железе с текущей версией программы ещё не проверялись.

Подключение ленты, питание и преобразователь уровня: [схема подключения](docs/wiring.md).

Количество светодиодов задано и в прошивке (`NUM_LEDS`, `LED_COUNT`), и в конфигурации: это сумма
сторон в секции [`strip`](#strip-светодиодная-лента). Значения должны совпадать.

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
| [jackson-module-kotlin](https://github.com/FasterXML/jackson-module-kotlin) | 2.23.1 | data-классы конфигурации | Apache 2.0 |
| [Clikt](https://github.com/ajalt/clikt) (`clikt-core`) | 5.2.1 | разбор аргументов запуска | Apache 2.0 |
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

Через Gradle, на всех ОС:

```bash
gradle :app:run --console=plain                            # захват экрана
gradle :app:run --console=plain --args="music"                   # цветомузыка
gradle :app:run --console=plain --args="capture --capture=robot" # захват через Robot
```

`--console=plain` убирает индикатор прогресса Gradle, который мешает строке со статистикой. Останавливайте программу
клавишей Enter: тогда лента гасится перед выходом. При Ctrl+C процессом управляет Gradle, гашение ленты в этом случае
не проверено.

Из собранного дистрибутива (`gradle :app:installDist`), без участия Gradle при запуске.

macOS и Linux:

```bash
./app/build/install/app/bin/app
./app/build/install/app/bin/app music
./app/build/install/app/bin/app capture --capture=robot
./app/build/install/app/bin/app --help
```

Windows:

```bat
app\build\install\app\bin\app.bat
app\build\install\app\bin\app.bat music
```

Конфигурация читается из файла `config/svet-config.json` **относительно текущего каталога**, поэтому запускать следует из
корня проекта.

Остановка: Enter или Ctrl+C. Перед выходом лента гасится.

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

| Команда | Что показывает |
|---|---|
| `capture` (по умолчанию) | области захвата и цвета светодиодов, выход по ESC |
| `music` | ленту по периметру экрана, центр свободен |
| `equalizer` | 16-полосный эквалайзер на весь экран |

- `--on-top` - держать окна поверх остальных.
- `--capture=auto|native|robot` - способ захвата в режиме `capture`.
- `--sensitivity=<дБ>` - поправка чувствительности в режимах `music` и `equalizer`.
- `--fps=<число>` - частота кадров, имеет приоритет над `output.fps`.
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

Архитектура: **источники → движки эффектов → единый конвейер вывода**. Движки не знают, откуда берётся экран и куда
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
- `PostProcessor` выполняет сглаживание, яркость и гамму по секции [`output`](#output-вывод-кадров); с настройками по
  умолчанию кадр не меняется.
- Формат пакетов, команды и ответы контроллера: [протокол обмена](docs/protocol.md).

## Настройка режимов и аргументы командной строки

### Команды приложения

Первый аргумент - команда, далее её параметры и опции. Без команды запускается `capture`. Справка: `--help` и
`<команда> --help`.

| Команда | Параметры | Действие |
|---|---|---|
| `capture` | `--capture` | захват экрана (по умолчанию) |
| `music` | `--sensitivity` | цветомузыка |
| `random` | - | случайные цвета минимальной яркости |
| `blink` | - | мерцание |
| `gradient` | - | градиент |
| `test` | `количество` | проверка ленты зелёным; для ESP32-C3 количество должно совпадать с `LED_COUNT` |
| `color` | `R G B [--save]` | сплошной цвет, значения 0..255; `--save` - запомнить в контроллере |
| `startup` | `on` или `off` | показывать запомненный цвет при включении контроллера |
| `smooth` | `on` или `off` | плавный переход между кадрами (только ESP32-C3) |
| `info` | - | сведения об устройстве |
| `config init` | - | создать [файл конфигурации](#конфигурация-configsvet-configjson), если его нет |

| Опция | Команды | Значение |
|---|---|---|
| `--port=<имя>` | все, кроме `config init` | порт или `auto`, заменяет `connect.port` |
| `--fps=<число>` | выводящие кадры | заменяет `output.fps`; 0 - взять предел контроллера |
| `--capture=auto\|native\|robot` | `capture` | заменяет `capture.method` |
| `--sensitivity=<дБ>` | `music` | поправка чувствительности, по умолчанию 0 |

Аргументы запуска имеют приоритет над [файлом конфигурации](#конфигурация-configsvet-configjson).

```bash
./app/build/install/app/bin/app color 128 92 30 --save   # запомнить тёплый цвет
./app/build/install/app/bin/app startup on               # выводить его после загрузки контроллера
./app/build/install/app/bin/app music --sensitivity=6 --port=COM3
```

Коды завершения: `0` - успех, `2` - неверные аргументы или конфигурация, `3` - не поддерживается или нет
связи с контроллером.

### Способ захвата экрана

Порядок выбора: опция `--capture`, затем `capture.method` из конфигурации (по умолчанию `auto`).

| Значение | Поведение |
|---|---|
| `auto` | нативный захват, при неудаче Robot |
| `native` | только нативный, без отката |
| `robot` | только AWT Robot |

### Конфигурация: `config/svet-config.json`

Все настройки лежат в одном файле. Файл необязателен: без него, а также для пропущенных секций и полей, действуют
значения по умолчанию. Читается файл один раз при запуске.

Команда `config init` создаёт файл со значениями по умолчанию. Существующий файл она не изменяет и не проверяет, а только
сообщает о нём в лог. Чтобы вернуть значения по умолчанию, удалите или переименуйте файл и выполните команду снова.

```bash
./app/build/install/app/bin/app config init
```

Если файл не разбирается, содержит неизвестное поле или недопустимое значение, программа завершается с кодом 2 и пишет в
лог, что именно не так. Прежние `connect-config.json` и `capture-config.json` не читаются.

Пример со значениями по умолчанию:

```json
{
  "connect": {
    "port": "auto",
    "detectPorts": true,
    "controllerRebootTimeout": 1500,
    "baudRate": 115200
  },
  "strip": {
    "topCount": 32,
    "leftCount": 18,
    "rightCount": 18,
    "bottomCountL": 13,
    "bottomCountR": 13,
    "outputDirection": "CLOCKWISE"
  },
  "capture": {
    "method": "auto",
    "frameWidth": 384,
    "edgeMargin": 0,
    "regionWidth": null,
    "regionHeight": null,
    "screenWidth": null,
    "screenHeight": null,
    "positions": []
  },
  "output": {
    "fps": null,
    "brightness": 1.0,
    "gamma": 1.0,
    "smoothing": 1.0
  }
}
```

#### `connect`: подключение к контроллеру

| Поле | По умолчанию | Значение |
|---|---|---|
| `port` | `auto` | `auto` или имя порта (`COM3`, `/dev/ttyUSB0`, `/dev/cu.usbserial-...`) |
| `detectPorts` | `true` | выводить в лог список портов |
| `controllerRebootTimeout` | 1500 | пауза после открытия порта, мс |
| `baudRate` | 115200 | скорость порта, как в прошивке; при автопоиске определяется сама |

Автопоиск (`auto`) проверяет только порты с мостами CH340, CH343 и FT232, первым - порт из `config/last-port`. Значение
`baudRate` в этом случае берётся то, на котором устройство ответило.

Если порт задан вручную и не открывается, программа завершается с ошибкой и к автопоиску не переходит.

#### `strip`: светодиодная лента

| Поле | По умолчанию | Значение |
|---|---|---|
| `topCount`, `leftCount`, `rightCount` | 32, 18, 18 | светодиоды по сторонам |
| `bottomCountL`, `bottomCountR` | 13, 13 | светодиоды снизу слева и справа от центра |
| `outputDirection` | `CLOCKWISE` | направление ленты, вид на экран спереди: `CLOCKWISE` или `COUNTERCLOCKWISE`; начало снизу по центру |

Общее количество светодиодов равно сумме сторон.

#### `capture`: захват экрана

| Поле | По умолчанию | Значение |
|---|---|---|
| `method` | `auto` | способ захвата |
| `frameWidth` | 384 | желаемая ширина кадра нативного захвата |
| `edgeMargin` | 0 | отступ областей от краёв экрана, пикселей; учитывается при расчёте областей |
| `regionWidth`, `regionHeight` | вычисляются | размер области усреднения, пикселей |
| `positions` | вычисляются | левые верхние углы областей `{"x": 0, "y": 0}` в порядке светодиодов |
| `screenWidth`, `screenHeight` | - | разрешение экрана, для которого заданы `positions` |

Если `positions` не заданы, области рассчитываются по количеству светодиодов на сторонах и разрешению экрана.
Нижние ряды идут от углов с тем же шагом, что и верхний, вырез по центру получается из отсутствующих светодиодов.

Заданные вручную `positions` требуют `screenWidth` и `screenHeight`, их количество равно количеству светодиодов,
`outputDirection` к ним не применяется. При другом разрешении экрана они масштабируются вместе с `regionWidth` и
`regionHeight`.

#### `output`: вывод кадров

| Поле | По умолчанию | Значение |
|---|---|---|
| `fps` | не задан | желаемая частота кадров; `null` или 0 - не задана |
| `brightness` | 1.0 | яркость, от 0 до 1 |
| `gamma` | 1.0 | показатель гамма-коррекции, больше 0; 1 - без коррекции |
| `smoothing` | 1.0 | доля нового кадра при сглаживании, больше 0 и не больше 1; 1 - без сглаживания |

Настройки действуют на все режимы, выводящие кадры, в приложении и симуляторе. Команда `color` и гашение
ленты идут мимо обработки.

- Яркость канала считается как `(значение × brightness / 255) ^ gamma × 255`: при `gamma` больше 1 снижение `brightness`
  действует сильнее, чем линейно.
- Сглаживание применяется на каждом кадре, поэтому при большей частоте цвета меняются быстрее.
- Гамма подбирается под ленту; на мониторе в симуляторе картинка с ней выглядит темнее.

Симулятор берёт `fps` из конфигурации, а если он не задан - 30.

Контроллер опрашивается при каждом подключении и сообщает свой предел `maxfps`.

| `fps` в конфигурации | Ответ контроллера | Рабочая частота |
|---|---|---|
| не задан | есть | `maxfps` |
| меньше или равен `maxfps` | есть | `fps` |
| больше `maxfps` | есть | `maxfps`, в логе предупреждение |
| задан | нет | `fps`, в логе предупреждение |
| не задан | нет | 30 |

Во всех случаях частота не выше пропускной способности порта: для 94 светодиодов это 40 кадров в секунду на 115200 бод
и 160 на 460800. С этой же частотой открывается захват экрана.

### Файлы состояния в `config`

Их пишет сама программа.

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
