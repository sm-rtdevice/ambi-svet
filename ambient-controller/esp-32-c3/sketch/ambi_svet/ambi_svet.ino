/*
  ambi-svet: управление адресной лентой WS2812B / WS2813 на ESP32-C3, версия 2.0

   - приём кадров по протоколу Ada и служебных команд по UART
   - сохранение в eeprom цвета, отображаемого при включении
   - включение/отключение отображения цвета при включении контроллера
   - плавный переход между кадрами (по умолчанию выключен, настройка хранится в eeprom)
   - идентификация устройства по запросу компьютера

  Плата: ESP32-C3 с USB-UART мостом CH343P (UART0: RX = GPIO20, TX = GPIO21).

  Arduino IDE:
   - плата "ESP32C3 Dev Module";
   - Flash Mode "DIO". В режиме QIO плата не загружается: GPIO12 и GPIO13 заняты светодиодами;
   - ядро "esp32 by Espressif Systems" 3.x;
   - сторонние библиотеки не нужны, лента управляется встроенным RMT.

  Формат пакета: [префикс: 3 байта] [hi] [lo] [chk = hi ^ lo ^ 0x55] [данные: hi*256+lo байт]
   - кадр:    "Ada" hi lo chk {r g b} * LED_COUNT
   - команда: "cmd" hi lo chk код [параметры]
       0 - кадр:                 {r g b} * LED_COUNT
       1 - сплошной цвет:        r g b save(0|1)
       2 - цвет при включении:   on(0|1)
       3 - плавный переход:      on(0|1)
       4 - идентификация:        без параметров

  Ответ на идентификацию, одна строка с '\n' в конце:
   AMBISVET;board=ESP32-C3;fw=2.0;leds=94;smooth=0;startup=0;maxfps=60;id=<MAC чипа, 12 hex>
*/

#include <EEPROM.h>

//----------------------НАСТРОЙКИ-----------------------
constexpr uint16_t LED_COUNT = 94;        // число светодиодов в ленте
constexpr uint8_t LED_PIN = 4;            // пин данных ленты (GPIO4)
constexpr bool START_FLASHES = false;     // проверка цветов при запуске
constexpr uint32_t SERIAL_BAUD = 460800;  // скорость связи с ПК

//#define DEBUG_MODE                      // сообщения об ошибках приёма в порт

//----------------------СВЯЗЬ-----------------------
constexpr int8_t UART_RX_PIN = 20;
constexpr int8_t UART_TX_PIN = 21;
constexpr size_t UART_RX_BUFFER = 2048;       // около 7 кадров
constexpr uint8_t UART_RX_FIFO_FULL = 64;     // половина аппаратного буфера, запас на задержку прерывания
constexpr uint32_t PACKET_TIMEOUT_MS = 100;   // после такой паузы недополученный пакет отбрасывается

constexpr uint32_t PREFIX_ADA = 0x416461;     // "Ada"
constexpr uint32_t PREFIX_CMD = 0x636D64;     // "cmd"
constexpr uint8_t CHK_SALT = 0x55;

//----------------------КОМАНДЫ-----------------------
constexpr uint8_t SHOW_ARRAY_COLOR_CMD = 0;
constexpr uint8_t SHOW_SOLID_COLOR_CMD = 1;
constexpr uint8_t SET_STARTUP_MODE_CMD = 2;
constexpr uint8_t SET_SMOOTH_MODE_CMD = 3;
constexpr uint8_t IDENTIFY_CMD = 4;

constexpr char DEVICE_SIGNATURE[] = "AMBISVET";
constexpr char DEVICE_BOARD[] = "ESP32-C3";
constexpr char FIRMWARE_VERSION[] = "2.0";
constexpr uint8_t MAX_FPS = 60;            // предельная частота кадров для ПК

//----------------------EEPROM-----------------------
// чистая память читается как 0xFF, поэтому оба режима по умолчанию выключены
constexpr int ADDR_R = 0;
constexpr int ADDR_G = 1;
constexpr int ADDR_B = 2;
constexpr int ADDR_STARTUP_MODE = 3;
constexpr int ADDR_SMOOTH_MODE = 4;
constexpr size_t EEPROM_SIZE = 5;

//----------------------ПЛАВНЫЙ ПЕРЕХОД-----------------------
// переход длится столько же, сколько прошло между двумя последними кадрами, в этих пределах
constexpr uint32_t TRANSITION_MIN_US = 10000;
constexpr uint32_t TRANSITION_MAX_US = 100000;
constexpr uint32_t TRANSITION_STEP_US = 4000;  // вывод кадра на 94 светодиода занимает около 3 мс

//----------------------СИГНАЛ ЛЕНТЫ-----------------------
constexpr uint32_t LED_TICK_HZ = 10000000;     // один такт RMT равен 0,1 мкс
constexpr uint16_t LED_SHORT_TICKS = 4;        // короткая часть бита, 0,4 мкс
constexpr uint16_t LED_LONG_TICKS = 8;         // длинная часть бита, 0,8 мкс
constexpr uint16_t LED_RESET_HALF_TICKS = 1500; // половина паузы фиксации кадра, всего 300 мкс
constexpr size_t LED_SYMBOLS = LED_COUNT * 24 + 1;  // биты кадра и пауза

//----------------------СОСТОЯНИЕ-----------------------
constexpr size_t FRAME_SIZE = LED_COUNT * 3;
constexpr size_t HEADER_SIZE = 3;                  // hi, lo, chk
constexpr size_t PAYLOAD_MAX = 1 + FRAME_SIZE;     // код команды и кадр

// RMT передаёт данные в фоне и не запрещает прерывания, поэтому приём по UART не останавливается.
// Буфер нельзя менять, пока передача не закончена
rmt_data_t ledSymbols[LED_SYMBOLS];
bool stripDirty = false;          // цвета изменились и ещё не отправлены на ленту

enum class RxState : uint8_t { PREFIX, HEADER, PAYLOAD };

RxState rxState = RxState::PREFIX;
uint32_t prefixWindow = 0;        // последние три принятых байта
uint32_t packetPrefix = 0;
uint8_t header[HEADER_SIZE];
uint8_t payload[PAYLOAD_MAX];
size_t received = 0;              // принято байт заголовка или данных
size_t payloadLength = 0;
uint32_t lastByteMs = 0;

uint8_t shownColors[FRAME_SIZE];  // то, что сейчас на ленте (RGB)
uint8_t fromColors[FRAME_SIZE];   // начало перехода
uint8_t toColors[FRAME_SIZE];     // конец перехода

bool smoothMode = false;
bool transitionActive = false;
uint32_t transitionStartUs = 0;
uint32_t transitionDurationUs = TRANSITION_MIN_US;
uint32_t lastStepUs = 0;
uint32_t lastFrameUs = 0;

//----------------------ОБЪЯВЛЕНИЯ-----------------------
void receive();
bool acceptHeader();
void resetReceiver();
void handlePacket();
void executeCommand(uint8_t command, const uint8_t* data, size_t length);
void showSolidColor(uint8_t r, uint8_t g, uint8_t b, bool save);
void setSmoothMode(bool enabled);
void saveSetting(int address, bool enabled);
void commitSettings();
void sendIdentity();
void showFrame(const uint8_t* colors);
void updateTransition();
bool stripReady();
void sendStrip();
void encodeByte(uint8_t value, rmt_data_t*& symbol);
void showImmediately(uint8_t r, uint8_t g, uint8_t b);
void debugMessage(const char* message);

//----------------------ЗАПУСК-----------------------
void setup() {
  // порт открывается первым, чтобы не потерять данные, пришедшие во время запуска
  Serial0.setRxBufferSize(UART_RX_BUFFER);
  Serial0.begin(SERIAL_BAUD, SERIAL_8N1, UART_RX_PIN, UART_TX_PIN);
  Serial0.setRxFIFOFull(UART_RX_FIFO_FULL);

  EEPROM.begin(EEPROM_SIZE);
  smoothMode = EEPROM.read(ADDR_SMOOTH_MODE) == 1;

  if (!rmtInit(LED_PIN, RMT_TX_MODE, RMT_MEM_NUM_BLOCKS_1, LED_TICK_HZ)) {
    debugMessage("RMT init failed");
  }

  // вспышки красным, зелёным и синим при запуске
  if (START_FLASHES) {
    showImmediately(255, 0, 0);
    delay(500);
    showImmediately(0, 255, 0);
    delay(500);
    showImmediately(0, 0, 255);
    delay(500);
  }

  if (EEPROM.read(ADDR_STARTUP_MODE) == 1) {
    showImmediately(EEPROM.read(ADDR_R), EEPROM.read(ADDR_G), EEPROM.read(ADDR_B));
  } else {
    showImmediately(0, 0, 0);
  }

  Serial0.print("Ada\n");
}

void loop() {
  receive();
  updateTransition();
  if (stripDirty && stripReady()) {
    sendStrip();
  }
}

//----------------------ПРИЁМ-----------------------
// разбирает принятые байты, не блокируясь; возвращается после первого полного пакета
void receive() {
  int available = Serial0.available();

  if (available <= 0) {
    if (rxState != RxState::PREFIX && millis() - lastByteMs > PACKET_TIMEOUT_MS) {
      debugMessage("Packet timeout");
      resetReceiver();
    }
    return;
  }
  lastByteMs = millis();

  while (available > 0) {
    switch (rxState) {
      case RxState::PREFIX:
        prefixWindow = ((prefixWindow << 8) | static_cast<uint8_t>(Serial0.read())) & 0xFFFFFF;
        available--;
        if (prefixWindow == PREFIX_ADA || prefixWindow == PREFIX_CMD) {
          packetPrefix = prefixWindow;
          received = 0;
          rxState = RxState::HEADER;
        }
        break;

      case RxState::HEADER:
        header[received++] = static_cast<uint8_t>(Serial0.read());
        available--;
        if (received == HEADER_SIZE && !acceptHeader()) {
          resetReceiver();
        }
        break;

      case RxState::PAYLOAD: {
        size_t count = min(static_cast<size_t>(available), payloadLength - received);
        count = Serial0.read(payload + received, count);
        received += count;
        available -= count;
        if (received == payloadLength) {
          handlePacket();
          resetReceiver();
          return;
        }
        break;
      }
    }
  }
}

bool acceptHeader() {
  const uint8_t hi = header[0];
  const uint8_t lo = header[1];

  if (header[2] != (hi ^ lo ^ CHK_SALT)) {
    debugMessage("Wrong CRC");
    return false;
  }

  payloadLength = (static_cast<size_t>(hi) << 8) | lo;
  const bool lengthValid = packetPrefix == PREFIX_ADA
      ? payloadLength == FRAME_SIZE
      : payloadLength >= 1 && payloadLength <= PAYLOAD_MAX;

  if (!lengthValid) {
    debugMessage("Wrong length");
    return false;
  }

  received = 0;
  rxState = RxState::PAYLOAD;
  return true;
}

void resetReceiver() {
  rxState = RxState::PREFIX;
  prefixWindow = 0;
  received = 0;
}

//----------------------КОМАНДЫ-----------------------
void handlePacket() {
  if (packetPrefix == PREFIX_ADA) {
    showFrame(payload);
  } else {
    executeCommand(payload[0], payload + 1, payloadLength - 1);
  }
}

// команда с неверным числом параметров игнорируется
void executeCommand(uint8_t command, const uint8_t* data, size_t length) {
  switch (command) {
    case SHOW_ARRAY_COLOR_CMD:
      if (length == FRAME_SIZE) showFrame(data);
      break;
    case SHOW_SOLID_COLOR_CMD:
      if (length == 4) showSolidColor(data[0], data[1], data[2], data[3] == 1);
      break;
    case SET_STARTUP_MODE_CMD:
      if (length == 1) saveSetting(ADDR_STARTUP_MODE, data[0] == 1);
      break;
    case SET_SMOOTH_MODE_CMD:
      if (length == 1) setSmoothMode(data[0] == 1);
      break;
    case IDENTIFY_CMD:
      if (length == 0) sendIdentity();
      break;
    default:
      debugMessage("Undefined command");
  }
}

void showSolidColor(uint8_t r, uint8_t g, uint8_t b, bool save) {
  // массив данных команды больше не нужен, в нём же собираем кадр
  for (size_t i = 0; i < FRAME_SIZE; i += 3) {
    payload[i] = r;
    payload[i + 1] = g;
    payload[i + 2] = b;
  }
  showFrame(payload);

  if (save) {
    EEPROM.write(ADDR_R, r);
    EEPROM.write(ADDR_G, g);
    EEPROM.write(ADDR_B, b);
    commitSettings();
  }
}

void setSmoothMode(bool enabled) {
  smoothMode = enabled;
  // при выключении незаконченный переход сразу доводится до конца
  if (!smoothMode && transitionActive) {
    transitionActive = false;
    memcpy(shownColors, toColors, FRAME_SIZE);
    stripDirty = true;
  }
  saveSetting(ADDR_SMOOTH_MODE, smoothMode);
}

void saveSetting(int address, bool enabled) {
  EEPROM.write(address, enabled ? 1 : 0);
  commitSettings();
}

// запись во flash идёт только при изменении значений и может занять десятки миллисекунд
void commitSettings() {
  while (!stripReady()) {
    yield();
  }
  EEPROM.commit();
}

void sendIdentity() {
  Serial0.printf("%s;board=%s;fw=%s;leds=%u;smooth=%u;startup=%u;maxfps=%u;id=%012llX\n",
                 DEVICE_SIGNATURE,
                 DEVICE_BOARD,
                 FIRMWARE_VERSION,
                 static_cast<unsigned>(LED_COUNT),
                 smoothMode ? 1u : 0u,
                 EEPROM.read(ADDR_STARTUP_MODE) == 1 ? 1u : 0u,
                 static_cast<unsigned>(MAX_FPS),
                 static_cast<unsigned long long>(ESP.getEfuseMac()));
}

//----------------------ВЫВОД-----------------------
void showFrame(const uint8_t* colors) {
  const uint32_t now = micros();
  const uint32_t interval = now - lastFrameUs;
  lastFrameUs = now;

  memcpy(toColors, colors, FRAME_SIZE);

  if (smoothMode) {
    // переход начинается с того, что сейчас на ленте, даже если прошлый не закончен
    memcpy(fromColors, shownColors, FRAME_SIZE);
    transitionDurationUs = constrain(interval, TRANSITION_MIN_US, TRANSITION_MAX_US);
    transitionStartUs = now;
    if (!transitionActive) {
      lastStepUs = now;
      transitionActive = true;
    }
  } else {
    transitionActive = false;
    memcpy(shownColors, toColors, FRAME_SIZE);
    stripDirty = true;
  }
}

void updateTransition() {
  if (!transitionActive || !stripReady()) return;

  const uint32_t now = micros();
  if (now - lastStepUs < TRANSITION_STEP_US) return;
  lastStepUs = now;

  const uint32_t elapsed = now - transitionStartUs;
  // доля пройденного пути от 0 до 256
  const int32_t progress = elapsed >= transitionDurationUs
      ? 256
      : static_cast<int32_t>(elapsed * 256 / transitionDurationUs);

  for (size_t i = 0; i < FRAME_SIZE; i++) {
    const int32_t from = fromColors[i];
    shownColors[i] = static_cast<uint8_t>(from + (toColors[i] - from) * progress / 256);
  }
  stripDirty = true;

  if (progress == 256) {
    transitionActive = false;
  }
}

bool stripReady() {
  return rmtTransmitCompleted(LED_PIN);
}

// переводит shownColors в сигнал ленты и запускает передачу; вызывается только при stripReady()
void sendStrip() {
  rmt_data_t* symbol = ledSymbols;
  for (size_t i = 0; i < FRAME_SIZE; i += 3) {
    // порядок цветов ленты: G, R, B
    encodeByte(shownColors[i + 1], symbol);
    encodeByte(shownColors[i], symbol);
    encodeByte(shownColors[i + 2], symbol);
  }
  // пауза, по которой светодиоды применяют кадр, передаётся вместе с ним
  symbol->level0 = 0;
  symbol->duration0 = LED_RESET_HALF_TICKS;
  symbol->level1 = 0;
  symbol->duration1 = LED_RESET_HALF_TICKS;

  if (rmtWriteAsync(LED_PIN, ledSymbols, LED_SYMBOLS)) {
    stripDirty = false;
  }
}

// восемь бит, старшим вперёд
void encodeByte(uint8_t value, rmt_data_t*& symbol) {
  for (uint8_t mask = 0x80; mask != 0; mask >>= 1) {
    const bool one = (value & mask) != 0;
    symbol->level0 = 1;
    symbol->duration0 = one ? LED_LONG_TICKS : LED_SHORT_TICKS;
    symbol->level1 = 0;
    symbol->duration1 = one ? LED_SHORT_TICKS : LED_LONG_TICKS;
    symbol++;
  }
}

// сплошной цвет без перехода, используется при запуске
void showImmediately(uint8_t r, uint8_t g, uint8_t b) {
  for (size_t i = 0; i < FRAME_SIZE; i += 3) {
    shownColors[i] = r;
    shownColors[i + 1] = g;
    shownColors[i + 2] = b;
  }
  memcpy(toColors, shownColors, FRAME_SIZE);
  while (!stripReady()) {
    yield();
  }
  sendStrip();
}

void debugMessage(const char* message) {
#ifdef DEBUG_MODE
  Serial0.println(message);
#endif
}
