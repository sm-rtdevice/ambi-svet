# Сборка библиотеки захвата экрана для Linux

Модуль `:screen:linux` захватывает экран в сеансе Wayland через XDG Desktop Portal и PipeWire. Нативная часть
`src/main/c/svetscreen.c` компилируется в `libsvetscreen.so` и упаковывается внутрь jar модуля.

[Вернуться к основному README](../../README.md)

## Требования

- Ubuntu 24.04 или новее
- JDK 25 (`JAVA_HOME` или `java` в `PATH`)
- Gradle 9.9.4
- пакеты для сборки библиотеки:

| Пакет | Что даёт |
|---|---|
| `gcc` | компилятор C |
| `pkg-config` | флаги компиляции и компоновки для библиотек |
| `libpipewire-0.3-dev` | заголовки PipeWire и SPA, `libpipewire-0.3.pc` |
| `libglib2.0-dev` | заголовки GLib и GIO, `gio-unix-2.0.pc` |

## Установка пакетов

```bash
sudo apt update
sudo apt install gcc pkg-config libpipewire-0.3-dev libglib2.0-dev
```

Проверка: команда должна вывести две версии без ошибок.

```bash
pkg-config --modversion libpipewire-0.3 gio-unix-2.0
```

## Сборка

Все команды выполняются из корня проекта.

Только библиотека:

```bash
gradle :screen:linux:compileNative
```

Весь проект (задача `compileNative` запускается сама):

```bash
gradle clean build
```

## Проверка результата

Библиотека:

```bash
ls -l screen/linux/build/native/native/libsvetscreen.so
nm -D screen/linux/build/native/native/libsvetscreen.so | grep svet_screen
```

Во втором выводе должны быть функции `svet_screen_create`, `svet_screen_start`, `svet_screen_cancel`,
`svet_screen_copy_frame` и `svet_screen_destroy`.

Библиотека внутри jar (после `gradle build`):

```bash
unzip -l screen/linux/build/libs/linux-0.0.1.jar | grep svetscreen
```

## Запуск с нативным захватом

```bash
echo $XDG_SESSION_TYPE   # должно быть wayland
gradle :app:installDist
./app/build/install/app/bin/app capture --capture=native
```

- При первом запуске система показывает диалог выбора монитора. Программа ждёт ответа до двух минут.
- Токен восстановления доступа сохраняется в `config/screencast-token`, повторный запуск проходит без диалога.
  Чтобы выбрать другой монитор, удалите этот файл.
- `--capture=native` не переключается на AWT Robot при ошибке, поэтому подходит для проверки.

Для работы нужны PipeWire и `xdg-desktop-portal` с реализацией для вашего рабочего стола. В Ubuntu Desktop (GNOME)
они установлены по умолчанию.

## Ошибки сборки

### `Package libpipewire-0.3 was not found` или `Package 'gio-unix-2.0' not found`

```
Package 'libpipewire-0.3' not found
Package 'gio-unix-2.0' not found
fatal error: gio/gio.h: Нет такого файла или каталога
Execution failed for task ':screen:linux:compileNative'
```

Не установлены файлы для разработки. Сами PipeWire и GLib в системе обычно уже есть, но без заголовков и файлов `.pc`.
Выполните [установку пакетов](#установка-пакетов) и повторите сборку.

Если пакеты установлены, а ошибка осталась, `pkg-config` ищет файлы не там. Это бывает, когда в `PATH` стоит другой
`pkg-config` (например, из Homebrew) или переопределены пути поиска:

```bash
which pkg-config                              # ожидается /usr/bin/pkg-config
echo "$PKG_CONFIG_PATH $PKG_CONFIG_LIBDIR"    # обычно обе переменные пустые
dpkg -L libpipewire-0.3-dev | grep '\.pc$'    # где лежит файл пакета
```

После изменения переменных окружения остановите демон Gradle: `gradle --stop`.

### `sh: 1: gcc: not found`

Установите `gcc`.
