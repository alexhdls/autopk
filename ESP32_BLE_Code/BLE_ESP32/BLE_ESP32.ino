#include <NimBLEDevice.h>
#include <cstring>

// Binary notify payload (matches Android BleTelemetryClient):
// byte0 0xA5, byte1 0x01, bytes2-5 float32 little-endian speed, byte6 battery 0-255
static constexpr uint8_t kTelemetryMagic = 0xA5;
static constexpr uint8_t kTelemetryVer = 0x01;

static NimBLECharacteristic* telemetryChar;
static bool deviceConnected = false;

class ServerCallbacks : public NimBLEServerCallbacks {
  void onConnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo) override {
    deviceConnected = true;
    Serial.println("Device connected");
  }

  void onDisconnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo, int reason) override {
    deviceConnected = false;
    Serial.println("Device disconnected");
    NimBLEDevice::startAdvertising();
  }
};

void setup() {
  Serial.begin(115200);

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

  // Main advertisement: keep it small
  NimBLEAdvertisementData advData;
  advData.addServiceUUID("12345678-1234-1234-1234-1234567890ab");

  // Scan response: put the local name here
  NimBLEAdvertisementData scanData;
  scanData.setName("BikeESP32");

  pAdvertising->setAdvertisementData(advData);
  pAdvertising->setScanResponseData(scanData);
  pAdvertising->enableScanResponse(true);

  pAdvertising->start();

  Serial.println("BLE advertising started");
}

void loop() {
  static float speed = 10.0;
  static int battery = 100;

  speed += 0.4;
  if (speed > 25.0) speed = 8.0;

  battery -= 1;
  if (battery < 60) battery = 100;

  uint8_t buf[7];
  buf[0] = kTelemetryMagic;
  buf[1] = kTelemetryVer;
  std::memcpy(&buf[2], &speed, sizeof(float));
  buf[6] = static_cast<uint8_t>(battery);

  telemetryChar->setValue(buf, sizeof(buf));

  if (deviceConnected) {
    telemetryChar->notify();
    Serial.printf("BLE notify speed=%.1f battery=%d\n", speed, battery);
  }

  delay(1000);
}