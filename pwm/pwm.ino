#include <math.h>
#include <NimBLEDevice.h>
#include <cstring>

// ================= BLE FORMAT =================
static constexpr uint8_t kTelemetryMagic = 0xA5;
static constexpr uint8_t kTelemetryVer = 0x01;

static NimBLECharacteristic *telemetryChar;
static bool deviceConnected = false;

class ServerCallbacks : public NimBLEServerCallbacks
{
    void onConnect(NimBLEServer *, NimBLEConnInfo &) override
    {
        deviceConnected = true;
        Serial.println("Device connected");
    }

    void onDisconnect(NimBLEServer *, NimBLEConnInfo &, int) override
    {
        deviceConnected = false;
        Serial.println("Device disconnected");
        NimBLEDevice::startAdvertising();
    }
};

// ================= PINS =================
#define BATTERY_ADC_PIN 34
#define MOTOR_PWM_PIN 25
#define WHEEL_SENSOR_PIN 32
#define PEDAL_SENSOR_PIN 23
#define BRAKE_LED_PIN 14
#define BRAKE_LED_PIN2 15

// ================= PWM =================
#define PWM_FREQUENCY 20000 // 20 kHz
#define PWM_RESOLUTION 8    // 8-bit: 0-255

// ================= CONSTANTS =================
#define ADC_RESOLUTION 4095.0
#define ADC_REF_VOLTAGE 3.3

#define R1 109300.0
#define R2 8250.0
#define DIVIDER_RATIO (R2 / (R1 + R2))

#define WHEEL_CIRCUMFERENCE_M 1.4363

#define RAMP_STEP 2
#define RAMP_INTERVAL 20

#define PEDAL_MIN_RPM 10
#define BRAKE_DECEL_THRESHOLD -2.0
#define BRAKE_LIGHT_HOLD_MS 500

// ================= STATE =================
volatile unsigned long wheelLastPulse = 0;
volatile unsigned long wheelInterval = 0;

volatile unsigned long pedalLastPulse = 0;
volatile unsigned long pedalInterval = 0;

// Changed from DAC to PWM
int currentPWM = 0;
int targetPWM = 0;

float prevSpeed = 0;
unsigned long lastSpeedCheck = 0;
bool brakingDetected = false;

unsigned long lastRamp = 0;
unsigned long brakeLightTimer = 0;

// ================= INTERRUPTS =================
void IRAM_ATTR wheelISR()
{
    unsigned long now = millis();

    if (now - wheelLastPulse > 50)
    {
        wheelInterval = now - wheelLastPulse;
        wheelLastPulse = now;
    }
}

void IRAM_ATTR pedalISR()
{
    unsigned long now = millis();

    if (now - pedalLastPulse > 50)
    {
        pedalInterval = now - pedalLastPulse;
        pedalLastPulse = now;
    }
}

// ================= SENSOR FUNCTIONS =================
float getWheelMPH()
{

    if (millis() - wheelLastPulse > 3000 || wheelInterval == 0)
        return 0.0;

    float rpm = 60000.0 / wheelInterval;

    return (WHEEL_CIRCUMFERENCE_M * rpm / 60.0) * 2.23694;
}

float getPedalRPM()
{

    if (millis() - pedalLastPulse > 2000 || pedalInterval == 0)
        return 0.0;

    return 60000.0 / pedalInterval;
}

float readBatteryVoltage()
{

    float raw = analogRead(BATTERY_ADC_PIN);

    return (raw / ADC_RESOLUTION) * ADC_REF_VOLTAGE / DIVIDER_RATIO;
}

int getBatteryPercent(float v)
{

    if (v >= 42.0)
        return 100;
    if (v >= 40.0)
        return 80;
    if (v >= 38.0)
        return 50;
    if (v >= 36.0)
        return 25;

    return 10;
}

// ================= SETUP =================
void setup()
{

    Serial.begin(115200);

    analogReadResolution(12);
    analogSetAttenuation(ADC_11db);

    // -------- Sensors --------
    pinMode(WHEEL_SENSOR_PIN, INPUT_PULLUP);
    pinMode(PEDAL_SENSOR_PIN, INPUT_PULLUP);

    attachInterrupt(
        digitalPinToInterrupt(WHEEL_SENSOR_PIN),
        wheelISR,
        FALLING);

    attachInterrupt(
        digitalPinToInterrupt(PEDAL_SENSOR_PIN),
        pedalISR,
        FALLING);

    // -------- LEDs --------
    pinMode(BRAKE_LED_PIN, OUTPUT);
    pinMode(BRAKE_LED_PIN2, OUTPUT);

    digitalWrite(BRAKE_LED_PIN, LOW);
    digitalWrite(BRAKE_LED_PIN2, LOW);

    // -------- PWM --------

    // Configure GPIO25 as a 20 kHz, 8-bit PWM output
    ledcAttach(
        MOTOR_PWM_PIN,
        PWM_FREQUENCY,
        PWM_RESOLUTION);

    // Motor initially off
    ledcWrite(MOTOR_PWM_PIN, 0);

    // -------- BLE --------
    NimBLEDevice::init("BikeESP32");

    NimBLEServer *server = NimBLEDevice::createServer();
    server->setCallbacks(new ServerCallbacks());

    NimBLEService *svc =
        server->createService(
            "12345678-1234-1234-1234-1234567890ab");

    telemetryChar = svc->createCharacteristic(
        "abcdefab-1234-1234-1234-abcdefabcdef",
        NIMBLE_PROPERTY::READ |
            NIMBLE_PROPERTY::NOTIFY);

    uint8_t initBuf[7] = {
        kTelemetryMagic,
        kTelemetryVer,
        0, 0, 0, 0,
        100};

    telemetryChar->setValue(
        initBuf,
        sizeof(initBuf));

    svc->start();

    NimBLEAdvertising *adv =
        NimBLEDevice::getAdvertising();

    adv->clearData();

    NimBLEAdvertisementData advData;

    advData.addServiceUUID(
        "12345678-1234-1234-1234-1234567890ab");

    NimBLEAdvertisementData scanData;

    scanData.setName("BikeESP32");

    adv->setAdvertisementData(advData);
    adv->setScanResponseData(scanData);
    adv->enableScanResponse(true);

    adv->start();

    Serial.println("BLE advertising started");
}

// ================= LOOP =================
void loop()
{

    // ---- READ SENSORS ----

    float speed = getWheelMPH();
    float cadence = getPedalRPM();

    float battV = readBatteryVoltage();
    int battery = getBatteryPercent(battV);

    // ---- BRAKING DETECTION ----

    if (millis() - lastSpeedCheck > 200)
    {

        float accel =
            (speed - prevSpeed) / 0.2;

        brakingDetected =
            (accel < BRAKE_DECEL_THRESHOLD);

        prevSpeed = speed;
        lastSpeedCheck = millis();
    }

    // ---- MOTOR CONTROL ----

    if (
        cadence > PEDAL_MIN_RPM &&
        !brakingDetected &&
        speed > 2.0)
    {

        // 120 / 255 ≈ 47% duty cycle
        targetPWM = 120;
    }
    else
    {

        // 0% duty cycle
        targetPWM = 0;
    }

    // ---- SMOOTH PWM RAMP ----

    if (millis() - lastRamp > RAMP_INTERVAL)
    {

        lastRamp = millis();

        if (currentPWM < targetPWM)
            currentPWM += RAMP_STEP;

        if (currentPWM > targetPWM)
            currentPWM -= RAMP_STEP;

        ledcWrite(
            MOTOR_PWM_PIN,
            currentPWM);
    }

    // ---- BRAKE LED CONTROL ----

    if (brakingDetected)
    {
        brakeLightTimer = millis();
    }

    if (
        millis() - brakeLightTimer < BRAKE_LIGHT_HOLD_MS)
    {

        digitalWrite(
            BRAKE_LED_PIN,
            HIGH);

        digitalWrite(
            BRAKE_LED_PIN2,
            HIGH);
    }
    else
    {

        digitalWrite(
            BRAKE_LED_PIN,
            LOW);

        digitalWrite(
            BRAKE_LED_PIN2,
            LOW);
    }

    // ---- BLE TELEMETRY ----

    uint8_t buf[7];

    buf[0] = kTelemetryMagic;
    buf[1] = kTelemetryVer;

    std::memcpy(
        &buf[2],
        &speed,
        sizeof(float));

    buf[6] = battery;

    telemetryChar->setValue(
        buf,
        sizeof(buf));

    if (deviceConnected)
    {

        telemetryChar->notify();

        Serial.printf(
            "Speed=%.1f | Cadence=%.1f | Brake=%d | PWM=%d | Duty=%.1f%%\n",
            speed,
            cadence,
            brakingDetected,
            currentPWM,
            (currentPWM / 255.0) * 100.0);
    }

    delay(50);
}