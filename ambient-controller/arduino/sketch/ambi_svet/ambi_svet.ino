/*
  Управление RGB-лентой на WS2812 v.: 2.0 (Arduino Nano)
   - управление цветами светодиодной ленты по "протоколу" Ada
   - сохранение цвета, отображаемого при старте, в eeprom
   - включение/отключение отображения при запуске контроллера
   - идентификация устройства по запросу компьютера

  Формат пакета: [префикс: 3 байта] [hi] [lo] [chk = hi ^ lo ^ 0x55] [данные: hi*256+lo байт]
   - кадр:    "Ada" hi lo chk {r g b} * NUM_LEDS
   - команда: "cmd" hi lo chk код [параметры]
       0 - кадр:                 {r g b} * NUM_LEDS
       1 - сплошной цвет:        r g b save(0|1)
       2 - цвет при включении:   on(0|1)
       3 - плавный переход:      on(0|1), не поддерживается
       4 - идентификация:        без параметров

  Ответ на идентификацию, одна строка с '\n' в конце:
   AMBISVET;board=NANO;fw=2.0;leds=94;smooth=-1;startup=0;maxfps=30;id=0
*/

//----------------------НАСТРОЙКИ-----------------------
#define NUM_LEDS 94             // число светодиодов в ленте
#define DI_PIN 13               // пин, к которому подключена лента
#define START_FLASHES 0         // проверка цветов при запуске (1 - включить, 0 - выключить)
#define serialRate 115200       // скорость связи с ПК
#define PACKET_TIMEOUT_MS 100   // после такой паузы недополученный пакет отбрасывается

//#define DEBUG_MODE           // режим отладки

//----------------------ИДЕНТИФИКАЦИЯ-----------------------
#define DEVICE_SIGNATURE "AMBISVET"
#define DEVICE_BOARD "NANO"
#define FIRMWARE_VERSION "2.0"
#define MAX_FPS "30"            // предельная частота кадров для ПК
#define DEVICE_ID "0"           // у ATmega328P нет уникального номера

//----------------------КОМАНДЫ-----------------------
#define SHOW_ARRAY_COLOR_CMD 0 // [c] [m] [d] [hi] [lo] [chk] [SHOW_ARRAY_COLOR_CMD] {[r] [g] [b]} ... NUM_LEDS
#define SHOW_SOLID_COLOR_CMD 1 // [c] [m] [d] [hi] [lo] [chk] [SHOW_SOLID_COLOR_CMD] [r] [g] [b] [save/not save: 1|0]
#define SET_STARTUP_MODE_CMD 2 // [c] [m] [d] [hi] [lo] [chk] [SET_STARTUP_MODE_CMD] [on/off: 1|0]
#define SET_SMOOTH_MODE_CMD 3  // [c] [m] [d] [hi] [lo] [chk] [SET_SMOOTH_MODE_CMD] [on/off: 1|0]
#define IDENTIFY_CMD 4         // [c] [m] [d] [hi] [lo] [chk] [IDENTIFY_CMD]

#define PREFIX_ADA 0x416461UL  // "Ada"
#define PREFIX_CMD 0x636D64UL  // "cmd"
#define CHK_SALT 0x55

//----------------------МАКРОСЫ ДЛЯ РАБОТЫ С EEPROM-----------------------
#define GET_R EEPROM.read(0)                        // Red
#define GET_G EEPROM.read(1)                        // Green
#define GET_B EEPROM.read(2)                        // Blue
#define GET_START_UP_MODE EEPROM.read(3)            // Mode
#define SET_R(x) EEPROM.write(0, (x))               // Red
#define SET_G(x) EEPROM.write(1, (x))               // Green
#define SET_B(x) EEPROM.write(2, (x))               // Blue
#define SET_START_UP_MODE(x) EEPROM.write(3, (x))   // Mode

#include <EEPROM.h>
#include <FastLED.h>
CRGB leds[NUM_LEDS];
uint32_t prefixWindow = 0;      // последние три принятых байта

void setup()
{
  FastLED.addLeds<WS2812, DI_PIN, GRB>(leds, NUM_LEDS);

  // вспышки красным синим и зелёным при запуске
  if (START_FLASHES) {
    LEDS.showColor(CRGB(255, 0, 0));
    delay(500);
    LEDS.showColor(CRGB(0, 255, 0));
    delay(500);
    LEDS.showColor(CRGB(0, 0, 255));
    delay(500);
    LEDS.showColor(CRGB(0, 0, 0));
  }

  if(GET_START_UP_MODE == 1) {
    LEDS.showColor(CRGB(GET_R, GET_G, GET_B));
  } else {
    LEDS.showColor(CRGB(0, 0, 0));
  }

  Serial.begin(serialRate);
  Serial.setTimeout(PACKET_TIMEOUT_MS);
  Serial.print("Ada\n");
}

void loop() {
  if (!Serial.available()) return;

  // префикс ищется скользящим окном, поэтому лишние байты перед пакетом не мешают
  prefixWindow = ((prefixWindow << 8) | (uint8_t) Serial.read()) & 0xFFFFFFUL;
  if (prefixWindow != PREFIX_ADA && prefixWindow != PREFIX_CMD) return;

  const bool isAdaPrefix = prefixWindow == PREFIX_ADA;
  prefixWindow = 0;

  uint8_t header[3];  // hi, lo, chk
  if (!readData(header, sizeof(header))) return;

  if (header[2] != (uint8_t) (header[0] ^ header[1] ^ CHK_SALT)) {
#ifdef DEBUG_MODE
    Serial.println("Wrong CRC");
#endif
    return;
  }

  if (isAdaPrefix) {
    showArrayColor();
  } else {
    uint8_t cmd;
    if (readData(&cmd, 1)) {
      executeCommand(cmd);
    }
  }
}

// false, если пакет оборвался: очередной байт не пришёл за PACKET_TIMEOUT_MS
bool readData(uint8_t* buffer, size_t length) {
  if (Serial.readBytes(buffer, length) == length) return true;
#ifdef DEBUG_MODE
  Serial.println("Packet timeout");
#endif
  return false;
}

void showArrayColor() {
  // CRGB хранит байты в порядке r, g, b, поэтому кадр читается сразу в массив
  if (readData((uint8_t*) leds, NUM_LEDS * sizeof(struct CRGB))) {
    FastLED.show();  // записываем цвета в ленту
  }
}

void showSolidColor() {
  uint8_t data[4];  // r, g, b, save
  if (!readData(data, sizeof(data))) return;

  if (data[3] == 1) {
    saveSolidColor(data[0], data[1], data[2]);
  }

  LEDS.showColor(CRGB(data[0], data[1], data[2]));
}

void saveStartupMode() {
  uint8_t mode;
  if (readData(&mode, 1)) {
    SET_START_UP_MODE(mode);
  }
}

// Плавный переход не поддерживается в силу технических возможностей Arduino Nano:
// FastLED.show() на время вывода кадра (около 2,8 мс) отключает прерывания, и при частом
// обновлении ленты теряются байты, приходящие по UART. Параметр команды читается и отбрасывается.
void setSmoothMode() {
  uint8_t ignored;
  readData(&ignored, 1);
}

void sendIdentity() {
  Serial.print(F(DEVICE_SIGNATURE ";board=" DEVICE_BOARD ";fw=" FIRMWARE_VERSION ";leds="));
  Serial.print(NUM_LEDS);
  Serial.print(F(";smooth=-1;startup="));
  Serial.print(GET_START_UP_MODE == 1 ? 1 : 0);
  Serial.print(F(";maxfps=" MAX_FPS ";id=" DEVICE_ID "\n"));
}

void executeCommand(uint8_t cmd) {
  switch (cmd) {
    case SHOW_ARRAY_COLOR_CMD:
      showArrayColor();
    break;
    case SHOW_SOLID_COLOR_CMD:
      showSolidColor();
    break;
    case SET_STARTUP_MODE_CMD:
      saveStartupMode();
    break;
    case SET_SMOOTH_MODE_CMD:
      setSmoothMode();
    break;
    case IDENTIFY_CMD:
      sendIdentity();
    break;
#ifdef DEBUG_MODE
    default:
      Serial.println("Undefined command");
#endif
  }
}

void saveSolidColor(uint8_t r, uint8_t g, uint8_t b) {
  SET_R(r);
  SET_G(g);
  SET_B(b);
}
