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

### запуск конфигуратора:
```
java -jar configurator-0.0.1-jar-with-dependencies.jar
```

### запуск фоновой подсветки:
```
java -jar capture-screen-0.0.1-jar-with-dependencies.jar
```

ls -la /dev/tty*
stty -F /dev/tty -a