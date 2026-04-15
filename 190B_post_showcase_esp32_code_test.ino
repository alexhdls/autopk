#include <Wire.h>
#include <math.h>
#include <NimBLEDevice.h>
#include <cstring>

// ================= BLE FORMAT (UNCHANGED) =================
static constexpr uint8_t kTelemetryMagic = 0xA5;
static constexpr uint8_t kTelemetryVer = 0x01;

static NimBLECharacteristic* telemetryChar;
static bool deviceConnected = false;

class ServerCallbacks : public NimBLEServerCallbacks {
  void onConnect(NimBLEServer*, NimBLEConnInfo&) override {
    deviceConnected = true;
    Serial.println("Device connected");
  }

  void onDisconnect(NimBLEServer*, NimBLEConnInfo&, int) override {
    deviceConnected = false;
    Serial.println("Device disconnected");
    NimBLEDevice::startAdvertising();
  }
};

// ================= PINS =================
#define BATTERY_ADC_PIN 34
#define THROTTLE_DAC_PIN 25
#define WHEEL_SENSOR_PIN 33

// ================= CONSTANTS =================
#define ADC_RESOLUTION 4095.0
#define ADC_REF_VOLTAGE 3.3
#define DAC_MAX 255

#define R1 109300.0
#define R2 8250.0
#define DIVIDER_RATIO (R2 / (R1 + R2))

#define WHEEL_CIRCUMFERENCE_M 1.4363

// ================= STATE =================
volatile unsigned long wheelLastPulse = 0;
volatile unsigned long wheelInterval = 0;

int currentDAC = 0;
int targetDAC = 0;

// ================= ISR =================
void IRAM_ATTR wheelISR() {
  unsigned long now = millis();
  if (now - wheelLastPulse > 50) {
    wheelInterval = now - wheelLastPulse;
    wheelLastPulse = now;
  }
}

// ================= HELPERS =================
float getWheelMPH() {
  if (millis() - wheelLastPulse > 3000 || wheelInterval == 0)
    return 0.0;

  float rpm = 60000.0 / wheelInterval;
  return (WHEEL_CIRCUMFERENCE_M * rpm / 60.0) * 2.23694;
}

float readBatteryVoltage() {
  float raw = analogRead(BATTERY_ADC_PIN);
  return (raw / ADC_RESOLUTION) * ADC_REF_VOLTAGE / DIVIDER_RATIO;
}

int getBatteryPercent(float v) {
  if (v >= 42.0) return 100;
  if (v >= 40.0) return 80;
  if (v >= 38.0) return 50;
  if (v >= 36.0) return 25;
  return 10;
}

// ================= SETUP =================
void setup() {
  Serial.begin(115200);

  analogReadResolution(12);
  analogSetAttenuation(ADC_11db);

  pinMode(WHEEL_SENSOR_PIN, INPUT_PULLUP);
  attachInterrupt(digitalPinToInterrupt(WHEEL_SENSOR_PIN), wheelISR, FALLING);

  dacWrite(THROTTLE_DAC_PIN, 0);

  // ===== BLE SETUP (IDENTICAL TO YOUR ORIGINAL) =====
  NimBLEDevice::init("BikeESP32");

  NimBLEServer* pServer = NimBLEDevice::createServer();
  pServer->setCallbacks(new ServerCallbacks());

  NimBLEService* bikeService =
      pServer->createService("12345678-1234-1234-1234-1234567890ab");

  telemetryChar = bikeService->createCharacteristic(
      "abcdefab-1234-1234-1234-abcdefabcdef",
      NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::NOTIFY
  );

  uint8_t initBuf[7] = {kTelemetryMagic, kTelemetryVer, 0, 0, 0, 0, 100};
  telemetryChar->setValue(initBuf, sizeof(initBuf));

  bikeService->start();

  NimBLEAdvertising* pAdvertising = NimBLEDevice::getAdvertising();
  pAdvertising->clearData();

  NimBLEAdvertisementData advData;
  advData.addServiceUUID("12345678-1234-1234-1234-1234567890ab");

  NimBLEAdvertisementData scanData;
  scanData.setName("BikeESP32");

  pAdvertising->setAdvertisementData(advData);
  pAdvertising->setScanResponseData(scanData);
  pAdvertising->enableScanResponse(true);

  pAdvertising->start();

  Serial.println("BLE advertising started");
}

// ================= LOOP =================
void loop() {
  float speed = getWheelMPH();
  float battV = readBatteryVoltage();
  int battery = getBatteryPercent(battV);

  // Build EXACT SAME payload format
  uint8_t buf[7];
  buf[0] = kTelemetryMagic;
  buf[1] = kTelemetryVer;

  std::memcpy(&buf[2], &speed, sizeof(float)); // bytes 2-5
  buf[6] = (uint8_t)battery;

  telemetryChar->setValue(buf, sizeof(buf));

  if (deviceConnected) {
    telemetryChar->notify();

    Serial.printf("BLE notify speed=%.1f battery=%d\n", speed, battery);
  }

  delay(1000);
}