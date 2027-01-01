# Сборка библиотеки захвата экрана для macOS

Модуль `:screen:macos` захватывает основной экран через ScreenCaptureKit. Нативная часть
`src/main/swift/ScreenCapture.swift` компилируется в `libsvetscreen.dylib` и упаковывается внутрь jar модуля.

[Вернуться к основному README](../../README.md)

## Требования

- macOS 15 или новее на Apple Silicon
- JDK 25 для arm64 (`JAVA_HOME` или `java` в `PATH`)
- Gradle 9.9.4
- Xcode Command Line Tools: компилятор `swiftc` и SDK macOS. Полный Xcode тоже подходит, но не обязателен.

Библиотека собирается только под arm64. На Mac с Intel и под JDK для x86_64 (запуск через Rosetta) нативный захват
не используется, вместо него работает AWT Robot.

## Установка инструментов

```bash
xcode-select --install
```

Если инструменты уже установлены, команда сообщит об этом, дополнительных действий не нужно.

Проверка:

```bash
xcode-select -p                                                    # путь к инструментам
swiftc --version                                                   # версия компилятора
java -XshowSettings:properties -version 2>&1 | grep os.arch        # должно быть aarch64
```

## Сборка

Все команды выполняются из корня проекта.

Только библиотека:

```bash
gradle :screen:macos:compileSwift
```

Весь проект (задача `compileSwift` запускается сама):

```bash
gradle clean build
```

## Проверка результата

Библиотека:

```bash
ls -l screen/macos/build/swift/native/libsvetscreen.dylib
lipo -archs screen/macos/build/swift/native/libsvetscreen.dylib      # arm64
nm -gU screen/macos/build/swift/native/libsvetscreen.dylib | grep svet_screen
```

В последнем выводе должны быть функции `svet_screen_start`, `svet_screen_copy_frame` и `svet_screen_stop`
(с ведущим подчёркиванием).

Библиотека внутри jar (после `gradle build`):

```bash
unzip -l screen/macos/build/libs/macos-0.0.1.jar | grep svetscreen
```

## Запуск с нативным захватом

```bash
gradle :app:installDist
./app/build/install/app/bin/app capture --capture=native
```

`--capture=native` не переключается на AWT Robot при ошибке, поэтому подходит для проверки.

### Разрешение на запись экрана

Разрешение выдаётся не самой программе, а приложению, из которого она запущена: терминалу или IDE.

1. Откройте "Системные настройки" → "Конфиденциальность и безопасность" → "Запись экрана и системного аудио".
2. Включите разрешение для терминала или IDE.
3. Полностью закройте это приложение и запустите снова.
4. Если запуск идёт через Gradle из IDE, остановите демон: `gradle --stop`.

## Ошибки

### Сборка: не запускается `swiftc`

```
A problem occurred starting process 'command 'swiftc''
```

Не установлены Command Line Tools. Выполните [установку инструментов](#установка-инструментов).

### Сборка: компилятор и SDK не совпадают или не принята лицензия

Сообщения вида `this SDK is not supported by the compiler` появляются после частичного обновления инструментов.
Обновите Command Line Tools через "Обновление ПО".

Если `xcode-select -p` указывает на полный Xcode и сборка просит принять лицензию:

```bash
sudo xcodebuild -license accept
```

### Запуск: `No screen recording permission`

Нет разрешения на запись экрана, см. [раздел выше](#разрешение-на-запись-экрана).

## Прототип

Отдельная проверка скорости захвата без Kotlin и Gradle: [prototype/README.md](prototype/README.md).
