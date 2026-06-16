#include <Wire.h>
#include <math.h>

#ifdef __cplusplus
extern "C"
{
#endif
    uint8_t temperature_sens_read();
#ifdef __cplusplus
}
#endif

// PINS
#define BATTERY_ADC_PIN 34
#define THROTTLE_DAC_PIN 25
#define MAG_KILL_PIN 32
#define MAG_SPEED_PIN 33
#define MOTOR_HALL_PIN 35

// ADXL345
#define ADXL345_ADDR 0x53
#define ADXL345_DEVID 0x00
#define ADXL345_POWER_CTL 0x2D
#define ADXL345_DATA_FORMAT 0x31
#define ADXL345_DATAX0 0x32
#define ADXL345_BW_RATE 0x2C

// VOLTAGE DIVIDER
#define R1 109300.0
#define R2 8250.0
#define DIVIDER_RATIO (R2 / (R1 + R2))

// ADC/DAC
#define ADC_RESOLUTION 4095.0
#define ADC_REF_VOLTAGE 3.3
#define DAC_MAX 255

// BATTERY
#define BATT_FULL 42.0
#define BATT_NOMINAL 36.0
#define BATT_CUTOFF 33.0
#define KNWON_RANGE_MILES 20.0 // ESTIMATED FULL-CHARGE RANGE

// WHEEL
#define WHEEL_CIRCUMFERENCE_M 1.4363
#define WHEEL_DEBOUNCE_MS 50

// MOTOR HALL
#define MOTOR_POLE_PAIRS 23
#define MOTOR_HALL_DEBOUNCE_US 200

// PEDAL ASSIST
#define ENGAGE_MPH 3.0
#define DISENGAGE_MPH 2.0
#define RAMP_STEP 1
#define RAMP_INTERVAL 15
#define MAX_SPEED_PCT 50

// CRASH DETECTION
#define CRASH_G_THRESHOLD 3.0
#define BRAKING_G_THRESHOLD -0.4

// MOTOR
bool motorActive = false;
bool killPressed = false;
int currentDAC = 0;
int targetDAC = 0;
int maxSpeedPct = MAX_SPEED_PCT;

// KILL SWITCH
volatile unsigned long lastKillTrigger = 0;
volatile bool killFlag = false;

// WHEEL SPEED
volatile unsigned long wheelLastPulse = 0;
volatile unsigned long wheelInterval = 0;
volatile unsigned long wheelPulseCount = 0;

// MOTOR HALL
volatile unsigned long motorHallLastPulse = 0;
volatile unsigned long motorHallInterval = 0;
volatile unsigned long motorHallPulseCount = 0;

// ACCELEROMETER
float accelX = 0, accelY = 0, accelZ = 1.0;
bool adxlReady = false;

// SESSION STATS
float sessionMaxSpeed = 0;
float sessionSpeedSum = 0;
unsigned long sessionSpeedSample = 0;
float sessionMaxMotorRPM = 0;
unsigned long motorActiveTime = 0;
unsigned long motorLastActiveStart = 0;

// TRIP
float tripDistanceM = 0;
float odometerM = 0;
unsigned long lastWheelPulseCount = 0;

// BATTERY TRACK
float battIdleVoltage = 0;
float battLoadVoltage = 0;
float prevBattVoltage = 0;
float battVoltageChangeRate = 0;

// ACCELEROMEtER DERIVED
float prevTotalG = 1.0;
float roughnessSum = 0;
unsigned long roughnessSamples = 0;
unsigned long bumpCount = 0;
bool crashDetected = false;
bool brakingDetected = false;

float prevWheelMPH = 0;
float prevMOtorRPM = 0;

// TIMERS
unsigned long lastRampTick = 0;
unsigned long lastTelemetry = 0;
unsigned long lastAccelRead = 0;
unsigned long lastBattTrack = 0;
unsigned long lastDistUpdate = 0;

void IRAM_ATTR killISR()
{
    unsigned long now = millis();
    if (now - lastKillTrigger > 300)
    {
        lastKillTrigger = now;
        killFlag = true;
    }
}

void IRAM_ATTR wheelSpeedISR()
{
    unsigned long now = millis();
    if (now - wheelLastPulse > WHEEL_DEBOUNCE_MS)
    {
        wheelInterval = now - wheelLastPulse;
        wheelLastPulse = now;
        wheelPulseCount++;
    }
}

void IRAM_ATTR motorHallISR()
{
    unsigned long now = millis();
    if (now - motorHallLastPulse > MOTOR_HALL_DEBOUNCE_US)
    {
        motorHallInterval = now - motorHallLastPulse;
        motorHallLastPulse = now;
        motorHallPulseCount++;
    }
}

void setup()
{
    Serial.begin(115200);
    while (!Serial)
        delay(10);

    analogReadResolution(12);
    analogSetAttenuation(ADC_11db);
    dacWrite(THROTTLE_DAC_PIN, 0);

    pinMode(MAG_KILL_PIN, INPUT_PULLUP);
    pinMode(MAG_SPEED_PIN, INPUT_PULLUP);
    attachInterrupt(digitalPinToInterrupt(MAG_KILL_PIN), killISR, FALLING);
    attachInterrupt(digitalPinToInterrupt(MAG_SPEED_PIN), wheelSpeedISR, FALLING);

    pinMode(MOTOR_HALL_PIN, INPUT);
    attachInterrupt(digitalPinToInterrupt(MOTOR_HALL_PIN), motorHallISR, FALLING);

    Wire.begin();
    adxlReady = initADXL345();

    prevBattVoltage = readBatteryVoltage();
    battIdleVoltage = prevBattVoltage;

    Serial.println("=============================");
    Serial.println(" 36V e-bike controller ready");
    Serial.println("=============================");
    Serial.println("Sensors:");
    Serial.println("  GPIO 32 - HW-477 (kill switch)");
    Serial.println("  GPIO 33 - HW-477 (wheel speed)");
    Serial.println("  GPIO 34 - battery voltage");
    Serial.println("  GPIO 35 - monitor hall sensor");
    Serial.println("  GPIO 25 - throttle");

    Serial.print(" I2C - ADXL345 accelerometer ");
    Serial.println(adxlReady ? "[OK]" : "[NOT FOUND]");
    Serial.println("GPIO 34 - BATTERY VOLTAGE(ADC)");
    Serial.println("COMMANDS:");
    Serial.println(" SPEED <0 - 100> - SET MOTOR SPEED %");
    Serial.println(" KILL / RESET    - KILL SWITCH");
    Serial.println(" BATT            - BATTERY DETAILS");
    Serial.println(" ACCEL           - ACCELEROMETER READING");
    Serial.println(" MOTOR           - MOTOR HALL DATA");
    Serial.println(" WHEEL           - WHEEL SPEED DATA");
    Serial.println(" TRIP            - TRIP AND ODOMETER");
    Serial.println(" SESSION         - SESSION STATISTICS");
    Serial.println(" ESP             - ESP SYSTEM INFO");
    Serial.println(" SCAN            - I2C BUS SCAN");
    Serial.println(" STATUS          - ALL DATA");
    Serial.println(" RAW             - RAW SENSOR DATA");
    Serial.println(" TRIPRESET       - RESET TRIP DISTANCE");
}

void loop()
{
    float wheelMPH = getWheelMPH();
    float motorRPM = getMotorRPM();

    if (killFlag)
    {
        killFlag = false;
        killPressed = true;
        targetDAC = 0;
        Serial.println("!! KILL SWITCH - motor stopping");
    }
    if (killPressed && wheelMPH < 0.5 && motorRPM < 1.0)
    {
        killPressed = false;
        Serial.println("KILL LATCH CLEARED (STOPPED)");
    }

    if (!killPressed)
    {
        float battV = readBatteryVoltage();

        if (wheelMPH >= ENGAGE_MPH && battV >= BATT_CUTOFF)
        {
            targetDAC = map(maxSpeedPct, 0, 100, 0, DAC_MAX);
            if (!motorActive)
            {
                motorActive = true;
                motorLastActiveStart = millis();
                Serial.print("ASSIST ON - ");
                Serial.print(wheelMPH, 1);
                Serial.println(" MPH");
            }
        }
        else if(wheelMPH < DISENGAGE_MPH || battV < BATT_CUTOFF)
        {
            targetDAC = 0;
            if (motorActive)
            {
                motorActive = false;
                motorActiveTime += millis() - motorLastActiveStart;
                if (battV < BATT_CUTOFF)
                    Serial.println("ASSIST OFF - BATTERY CUTOFF!");
                else
                {
                    Serial.print("ASSIST OFF - ");
                    Serial.print(wheelMPH, 1);
                    Serial.println(" MPH");
                }
            }
        }
    }
    else
    {
        targetDAC = 0;
        if (motorActive)
        {
            motorActive = false;
            motorActiveTime += millis() - motorLastActiveStart;
        }
    }

    if (millis() - lastRampTick >= RAMP_INTERVAL)
    {
        lastRampTick = millis();
        if (currentDAC < targetDAC)
        {
            currentDAC += RAMP_STEP;
            if (currentDAC > targetDAC)
                currentDAC = targetDAC;
            dacWrite(THROTTLE_DAC_PIN, currentDAC);
        }
        else if (currentDAC > targetDAC)
        {
            currentDAC -= RAMP_STEP;
            if (currentDAC < targetDAC)
                currentDAC = targetDAC;
            dacWrite(THROTTLE_DAC_PIN, currentDAC);
        }
    }
    if (millis() - lastDistUpdate > 500)
    {
        lastDistUpdate = millis();
        unsigned long pulses;
        noInterrupts();
        pulses = wheelPulseCount;
        interrupts();
        unsigned long newPulses = pulses - lastWheelPulseCount;
        if (newPulses > 0)
        {
            float dist = newPulses * WHEEL_CIRCUMFERENCE_M;
            odometerM += dist;
            lastWheelPulseCount = pulses;
        }
    }

    if (wheelMPH > 0.5)
    {
        if (wheelMPH > sessionMaxSpeed)
            sessionMaxSpeed = wheelMPH;
        sessionSpeedSum += wheelMPH;
        sessionSpeedSample++;
    }
    if (motorRPM > sessionMaxMotorRPM)
        sessionMaxMotorRPM = motorRPM;

    if (millis() - lastBattTrack > 1000)
    {
        lastBattTrack = millis();
        float battV = readBatteryVoltage();
        battVoltageChangeRate = (battV - prevBattVoltage) * 6.0;
        prevBattVoltage = battV;
        if (motorActive)
            battLoadVoltage = battV;
        else
            battIdleVoltage = battV;
    }

    if (adxlReady && millis() - lastAccelRead > 100)
    {
        lastAccelRead = millis();
        readADXL345();

        float totalG = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ);
        if (totalG > CRASH_G_THRESHOLD)
        {
            crashDetected = true;
            Serial.println("!! CRASHDETECTED - HIGH G IMPACT !!");
        }

        brakingDetected = (accelX < BRAKING_G_THRESHOLD);
        float vibration = abs(totalG - 1.0);
        roughnessSum += vibration;
        roughnessSamples++;

        if (abs(totalG - prevTotalG) > 3)
        {
            bumpCount++;
        }

        prevTotalG = totalG;
    }

    if (Serial.available() > 0)
    {
        String command = Serial.readStringUntil('\n');
        command.trim();
        command.toUpperCase();

        if (command.startsWith("SPEED"))
        {
            int pct = command.substring(5).toInt();
            if (pct < 0)
                pct = 0;
            if (pct > 100)
                pct = 100;
            maxSpeedPct = pct;
            Serial.print("MAX ASSIST: ");
            Serial.print(maxSpeedPct);
            Serial.println("%");
        }
        else if (command == "KILL")
        {
            killPressed = true;
            targetDAC = 0;
            Serial.println("!!!!!!!!!!!!! KILLED !!!!!!!!!!!!!!!!");
        }
        else if (command == "RESET")
        {
            killPressed = false;
            crashDetected = false;
            Serial.println("KILL & CRASH FLAGS CLEARED");
        }
        else if (command == "BATT")
        {
            printBatteryFull();
        }
        else if (command == "ACCEL")
        {
            if (adxlReady)
            {
                readADXL345();
                printAccelFull();
            }
            else
            {
                Serial.println("ADXL345 NOT CONNECTED");
            }
        }
        else if (command == "MOTOR")
        {
            printMotorHallFull();
        }
        else if (command == "WHEEL")
        {
            printWheelFull();
        }
        else if (command == "TRIP")
        {
            printTripFull();
        }
        else if (command == "SESSION")
        {
            printSessionStats();
        }
        else if (command == "ESP")
        {
            printESP32Info();
        }
        else if (command == "SCAN")
        {
            scanI2C();
        }
        else if (command == "STATUS")
        {
            printAllStatus();
        }
        else if (command == "RAW")
        {
            printRawValues();
        }
        else if (command == "TRIPRESET")
        {
            tripDistanceM = 0;
            Serial.println("TRIP DISTANCE RESET");
        }
        else if (command.length() > 0)
        {
            Serial.print("UKNOWN: ");
            Serial.println(command);
        }
    }
}

void printTelemetry(float wheelMPH, float motorRPM)
{
    float battV = readBatteryVoltage();
    int battPct = getBatteryPercent(battV);
    int motorPct = map(currentDAC, 0, DAC_MAX, 0, 100);
    float wheelAccel = (wheelMPH - prevWheelMPH) / 2.0;
    float tripMiles = tripDistanceM / 1609.34;

    Serial.println("------------------------------------");

    Serial.print("BAT:");
    Serial.print(battV, 1);
    Serial.print("V(");
    Serial.print(battPct);

    Serial.print("%) | WHL:");
    Serial.print(wheelMPH, 1);
    Serial.print("MPH");
    if (wheelAccel > 0.1)
        Serial.print("+");
    else if (wheelAccel < -0.1)
        Serial.print("-");
    Serial.print(" | MOT:");
    Serial.print(motorRPM, 0);
    Serial.print("RPM | THR:");
    Serial.print(motorPct);

    Serial.print("%) | ");
    Serial.print(motorActive ? "ASSIST" : (killPressed ? "KILLED" : "IDLE"));
    if (brakingDetected)
        Serial.print(" [BRAKE]");
    if (crashDetected)
        Serial.print(" [BRASH]");
    Serial.println();

    Serial.print("TRIP:");
    Serial.print(tripMiles, 2);
    Serial.print("MI  | ODO:");
    Serial.print(odometerM / 1609.34, 2);
    Serial.print("MI");
    if (adxlReady)
    {
        Serial.print(" | TILT:");
        Serial.print(getTiltAngle(), 1);
        Serial.print(" degree | GRADE:");
        Serial.print(getHillGrade(), 1);
        Serial.print("%");
    }
    Serial.println();
}

float getWheelMPH()
{
    unsigned long interval, lastPulse;
    noInterrupts();
    interval = wheelInterval;
    lastPulse = wheelLastPulse;
    interrupts();
    if (millis() - lastPulse > 3000 || interval == 0)
        return 0.0;
    float rpm = 60000.0 / interval;
    return (WHEEL_CIRCUMFERENCE_M * rpm / 60.0) * 2.23694;
}

float getWheelRPM()
{
    unsigned long interval, lastPulse;
    noInterrupts();
    interval = wheelInterval;
    lastPulse = wheelLastPulse;
    interrupts();
    if (millis() - lastPulse > 3000 || interval == 0)
        return 0.0;
    return 60000.0 / interval;
}

float getWheelKPH() { return getWheelMPH() * 1.60934; }

void printWheelFull()
{
    float mph = getWheelMPH();
    float kph = getWheelKPH();
    float rpm = getWheelRPM();
    float accelMPHs = (mph - prevWheelMPH) / 2.0;
    unsigned long interval, pulses;
    noInterrupts();
    interval = wheelInterval;
    pulses = wheelPulseCount;
    interrupts();

    Serial.println("------ Wheel Speed (Full) ------");
    Serial.print("Speed: ");
    Serial.print(mph, 2);
    Serial.print(" MPH | ");
    Serial.print(kph, 2);
    Serial.println(" KPH");

    Serial.print("RPM: ");
    Serial.println(rpm, 1);

    Serial.print("Acceleration: ");
    Serial.print(accelMPHs, 2);
    Serial.println(" MPH/s");

    Serial.print("Pulse Interval: ");
    Serial.print(interval);
    Serial.println(" ms");

    Serial.print("Total REVOLUTIONS: ");
    Serial.println(pulses);

    Serial.print(" CIRCUMFERENCE: ");
    Serial.print(WHEEL_CIRCUMFERENCE_M, 4);
    Serial.println(" m");
}

float getMotorRPM()
{
    unsigned long interval, lastPulse;
    noInterrupts();
    interval = motorHallInterval;
    lastPulse = motorHallLastPulse;
    interrupts();
    if ((micros() - lastPulse) > 3000000UL || interval == 0)
        return 0.0;
    float freqHz = 1000000.0 / interval;
    return (freqHz / MOTOR_POLE_PAIRS) * 60.0;
}

float getMotorSpeedMPH()
{
    float rpm = getMotorRPM();
    return (WHEEL_CIRCUMFERENCE_M * rpm / 60.0) * 2.23694;
}

float getSlipPercent()
{
    float motorMPH = getMotorSpeedMPH();
    float wheelMPH = getWheelMPH();
    if (motorMPH < 1.0)
        return 0.0;
    return ((motorMPH - wheelMPH) / motorMPH) * 100.0;
}

void printMotorHallFull()
{
    float rpm = getMotorRPM();
    float mph = getMotorSpeedMPH();
    float slip = getSlipPercent();
    unsigned long interval, pulseCount;
    noInterrupts();
    interval = motorHallInterval;
    pulseCount = motorHallPulseCount;
    interrupts();
    unsigned long totalMotorMs = motorActiveTime;
    if (motorActive)
        totalMotorMs += millis() - motorLastActiveStart;

    float freqHz = (interval > 0) ? 1000000.0 / interval : 0;

    float dutyCycle = (millis() > 0) ? (totalMotorMs * 100.0 / millis()) : 0;

    Serial.println("------ Motor Hall (Full) ------");
    Serial.print("RPM: ");
    Serial.println(rpm, 1);

    Serial.print("Speed: ");
    Serial.print(mph, 2);
    Serial.println(" MPH");

    Serial.print("Slip: ");
    Serial.print(slip, 1);
    Serial.println("%");

    Serial.print("Pulse Interval: ");
    Serial.print(interval);
    Serial.println(" µs");

    Serial.print("Frequency: ");
    Serial.print(freqHz, 2);
    Serial.println(" Hz");

    Serial.print("Total Pulses: ");
    Serial.println(pulseCount);

    Serial.print("Active Time: ");
    printDuration(totalMotorMs);
    Serial.println();

    Serial.print("Duty Cycle: ");
    Serial.print(dutyCycle, 1);
    Serial.println("%");

    Serial.print("Status: ");
    Serial.println(motorActive ? "RUNNING" : "STOPPED");
}

void applyMotorSpeed(int percent)
{
    if (percent < 0)
        percent = 0;
    if (percent > 100)
        percent = 100;
    int dacValue = map(percent, 0, 100, 0, DAC_MAX);
    dacWrite(THROTTLE_DAC_PIN, dacValue);
}

void printWheelSpeed()
{
    unsigned long interval;

    noInterrupts();
    interval = wheelInterval;
    interrupts();

    if (millis() - wheelLastPulse > 3000 || interval == 0)
    {
        Serial.println("Wheel: 0 RPM | 0.0 MPH | 0.0 KPH");
        return;
    }

    float rpm = 60000.0 / interval;
    float speed_mps = (WHEEL_CIRCUMFERENCE_M * rpm) / 60.0;
    float speed_mph = speed_mps * 2.23694;
    float speed_kph = speed_mps * 3.6;

    Serial.print("Wheel: ");
    Serial.print(rpm, 0);
    Serial.print("RPM | ");
    Serial.print(speed_mph, 1);
    Serial.print(" MPH | ");
    Serial.print(speed_kph, 1);
    Serial.println(" KPH");
}

bool initADXL345()
{
    Wire.beginTransmission(ADXL345_ADDR);
    Wire.write(ADXL345_DEVID);
    Wire.endTransmission(false);
    Wire.requestFrom(ADXL345_ADDR, 1);
    if (!Wire.available())
        return false;
    uint8_t devId = Wire.read();
    if (devId != 0xE5)
        return false;

    adxWrite(ADXL345_DATA_FORMAT, 0x09);

    adxWrite(ADXL345_BW_RATE, 0x0A);

    adxWrite(ADXL345_POWER_CTL, 0x08);

    Serial.print("ADXL345 found ID: 0x");
    Serial.print(devId, HEX);
    Serial.println(")");
    return true;
}

void adxWrite(uint8_t reg, uint8_t value)
{
    Wire.beginTransmission(ADXL345_ADDR);
    Wire.write(reg);
    Wire.write(value);
    Wire.endTransmission();
}

void readADXL345()
{
    Wire.beginTransmission(ADXL345_ADDR);
    Wire.write(ADXL345_DATAX0);
    Wire.endTransmission(false);
    Wire.requestFrom(ADXL345_ADDR, 6, true);

    if (Wire.available() == 6)
    {
        int16_t rawX = Wire.read() | (Wire.read() << 8);
        int16_t rawY = Wire.read() | (Wire.read() << 8);
        int16_t rawZ = Wire.read() | (Wire.read() << 8);

        accelX = rawX * 0.0039;
        accelY = rawY * 0.0039;
        accelZ = rawZ * 0.0039;
    }
}

float getTiltAngle()
{
    float total = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ);
    if (total < 0.01)
        return 0.0;
    float ratio = accelZ / total;
    if (ratio > 1.0)
        ratio = 1.0;
    if (ratio < -1.0)
        ratio = -1.0;
    return acos(ratio) * 57.2958;
}

float getPitchAngle()
{
    return atan2(accelX, sqrt(accelY * accelY + accelZ * accelZ)) * 57.2958;
}

float getRollAngle()
{
    return atan2(accelY, sqrt(accelX * accelX + accelZ * accelZ)) * 57.2958;
}

float getHillGrade()
{
    float pitchRad = atan2(accelX, sqrt(accelY * accelY + accelZ * accelZ));
    return tan(pitchRad) * 100.0;
}

String getOrientation()
{
    float absX = abs(accelX);
    float absY = abs(accelY);
    float absZ = abs(accelZ);

    if (absZ > absX && absZ > absY)
    {
        return (accelZ > 0) ? "FLAT (UPRIGHT)" : "FLIPPED";
    }
    else if (absX > absY)
    {
        return (accelX > 0) ? "TITLTED FORWARD" : "TILTED BACK";
    }
    else
    {
        return (accelY > 0) ? "LEANING LEFT " : "LEANING RIGHT";
    }
}

void printAccelFull()
{
    float totalG = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ);
    float avgRoughness = (roughnessSamples > 0) ? roughnessSum / roughnessSamples : 0;
    float vib = abs(totalG - 1.0);

    Serial.println("------ Accelerometer (Full) ------");

    // Raw acceleration values
    Serial.print("ACCEL: X=");
    Serial.print(accelX, 3);
    Serial.print("g Y=");
    Serial.print(accelY, 3);
    Serial.print("g Z=");
    Serial.print(accelZ, 3);
    Serial.println("g");

    // Total G force
    Serial.print("Total G: ");
    Serial.println(totalG, 3);

    // Angles
    Serial.print("Tilt: ");
    Serial.print(getTiltAngle(), 1);
    Serial.println("°");

    Serial.print("Pitch: ");
    Serial.print(getPitchAngle(), 1);
    Serial.println("°");

    Serial.print("Roll: ");
    Serial.print(getRollAngle(), 1);
    Serial.println("°");

    Serial.print("Hill Grade: ");
    Serial.print(getHillGrade(), 1);
    Serial.println("%");

    // Orientation
    Serial.print("Orientation: ");
    Serial.println(getOrientation());

    // Vibration analysis
    Serial.print("Vibration: ");
    if (vib < 0.05)
        Serial.println("LOW");
    else if (vib < 0.2)
        Serial.println("MEDIUM");
    else
        Serial.println("HIGH");

    // Road roughness
    Serial.print("Avg Roughness: ");
    Serial.print(avgRoughness, 3);
    Serial.print(" g | Bumps Detected: ");
    Serial.println(bumpCount);

    // Event detection
    Serial.print("Crash Detected: ");
    Serial.println(crashDetected ? "YES" : "NO");

    Serial.print("Braking Detected: ");
    Serial.println(brakingDetected ? "YES" : "NO");
}

void printTripFull()
{
    float tripMiles = tripDistanceM / 1609.34;
    float tripKm = tripDistanceM / 1000.0;
    float odoMiles = odometerM / 1609.34;
    float odoKm = odometerM / 1000.0;
    unsigned long pulses;
    noInterrupts();
    pulses = wheelPulseCount;
    interrupts();
    float avgSpeed = (sessionSpeedSample > 0) ? sessionSpeedSum / sessionSpeedSample : 0;
    unsigned long uptimeSec = millis() / 1000;
    float battVoltage = readBatteryVoltage();
    int battPercent = getBatteryPercent(battVoltage);

    Serial.println("------ Trip Data (Full) ------");

    // Trip distance
    Serial.println("\n--- TRIP DISTANCE ---");
    Serial.print("Trip: ");
    Serial.print(tripMiles, 2);
    Serial.print(" mi | ");
    Serial.print(tripKm, 2);
    Serial.print(" km | ");
    Serial.print(tripDistanceM, 1);
    Serial.println(" m");

    // Odometer
    Serial.println("\n--- ODOMETER ---");
    Serial.print("Total: ");
    Serial.print(odoMiles, 2);
    Serial.print(" mi | ");
    Serial.print(odoKm, 2);
    Serial.print(" km | ");
    Serial.print(odometerM, 1);
    Serial.println(" m");

    // Wheel revolutions
    Serial.print("\nWheel Revolutions: ");
    Serial.println(pulses);

    // Speed statistics
    Serial.println("\n--- SPEED STATS ---");
    Serial.print("Max Speed: ");
    Serial.print(sessionMaxSpeed, 1);
    Serial.println(" MPH");

    Serial.print("Avg Speed: ");
    Serial.print(avgSpeed, 1);
    Serial.println(" MPH");

    Serial.print("Max Motor RPM: ");
    Serial.print(sessionMaxMotorRPM, 1);
    Serial.println(" RPM");

    // Time and range
    Serial.println("\n--- TIME & RANGE ---");
    Serial.print("Uptime: ");
    printDuration(uptimeSec * 1000);
    Serial.println();

    Serial.print("Motor Active: ");
    unsigned long totalMotorMs = motorActiveTime;
    if (motorActive)
        totalMotorMs += millis() - motorLastActiveStart;
    printDuration(totalMotorMs);
    Serial.println();

    // Battery and range
    Serial.println("\n--- BATTERY & RANGE ---");
    Serial.print("Battery: ");
    Serial.print(battVoltage, 2);
    Serial.print("V (");
    Serial.print(battPercent);
    Serial.println("%)");

    Serial.print("Estimated Range: ");
    float remainMiles = KNWON_RANGE_MILES * (getBatteryPercent(readBatteryVoltage()) / 100.0);
    Serial.print(remainMiles, 1);
    Serial.println(" miles");

    if (avgSpeed > 0)
    {
        Serial.print("Est. Time at Avg Speed: ");
        float hoursLeft = remainMiles / avgSpeed;
        Serial.print(hoursLeft, 1);
        Serial.println(" hrs remaining");
    }

    // Distance covered in this session
    float sessionMiles = (tripMiles > 0) ? tripMiles : 0;
    Serial.print("\nThis Session: ");
    Serial.print(sessionMiles, 2);
    Serial.println(" miles");
}

void printSessionStats()
{
    float avgSpeed = (sessionSpeedSample > 0) ? sessionSpeedSum / sessionSpeedSample : 0;
    unsigned long totalMotorMs = motorActiveTime;
    if (motorActive)
        totalMotorMs += millis() - motorLastActiveStart;
    float dutyCycle = (millis() > 0) ? (totalMotorMs * 100.0 / millis()) : 0;

    unsigned long pulses;
    noInterrupts();
    pulses = wheelPulseCount;
    interrupts();

    unsigned long mPulses;
    noInterrupts();
    mPulses = motorHallPulseCount;
    interrupts();

    float tripMiles = tripDistanceM / 1609.34;
    float battVoltage = readBatteryVoltage();
    int battPercent = getBatteryPercent(battVoltage);

    Serial.println("------ Session Statistics ------");
    // Speed statistics
    Serial.println("\n--- SPEED DATA ---");
    Serial.print("Max Speed: ");
    Serial.print(sessionMaxSpeed, 1);
    Serial.println(" MPH");

    Serial.print("Avg Speed: ");
    Serial.print(avgSpeed, 1);
    Serial.println(" MPH");

    Serial.print("Speed Samples: ");
    Serial.println(sessionSpeedSample);

    // Motor statistics
    Serial.println("\n--- MOTOR DATA ---");
    Serial.print("Max Motor RPM: ");
    Serial.print(sessionMaxMotorRPM, 1);
    Serial.println(" RPM");

    Serial.print("Motor Pulses: ");
    Serial.println(mPulses);

    // Wheel statistics
    Serial.println("\n--- WHEEL DATA ---");
    Serial.print("Wheel Pulses: ");
    Serial.println(pulses);

    Serial.print("Distance Covered: ");
    Serial.print(tripMiles, 2);
    Serial.println(" miles");

    // Time statistics
    Serial.println("\n--- TIME DATA ---");
    Serial.print("Session Uptime: ");
    printDuration(millis());
    Serial.println();

    Serial.print("Motor Active Time: ");
    printDuration(totalMotorMs);
    Serial.println();

    Serial.print("Duty Cycle: ");
    Serial.print(dutyCycle, 1);
    Serial.println("%");

    // Event detection
    Serial.println("\n--- EVENTS ---");
    Serial.print("Bumps Detected: ");
    Serial.println(bumpCount);

    Serial.print("Crashes: ");
    Serial.println(crashDetected ? "YES" : "NO");

    Serial.print("Braking Events: ");
    Serial.println(brakingDetected ? "YES" : "NO");

    // Battery status
    Serial.println("\n--- BATTERY ---");
    Serial.print("Current: ");
    Serial.print(battVoltage, 2);
    Serial.print("V (");
    Serial.print(battPercent);
    Serial.println("%)");
}

float readBatteryVoltage()
{
    long sum = 0;
    for (int i = 0; i < 10; i++)
    {
        sum += analogRead(BATTERY_ADC_PIN);
        delay(2);
    }

    float adcAvg = sum / 10.0;
    return (adcAvg / ADC_RESOLUTION) * ADC_REF_VOLTAGE / DIVIDER_RATIO;
}

int getBatteryPercent(float voltage)
{
    if (voltage >= 42.0)
        return 100;
    if (voltage >= 41.0)
        return 90;
    if (voltage >= 40.0)
        return 80;
    if (voltage >= 39.0)
        return 65;
    if (voltage >= 38.0)
        return 50;
    if (voltage >= 37.0)
        return 35;
    if (voltage >= 36.0)
        return 20;
    if (voltage >= 35.0)
        return 10;
    if (voltage >= 34.0)
        return 5;
    return 0;
}

void printBatteryFull()
{
    float voltage = readBatteryVoltage();
    int percent = getBatteryPercent(voltage);
    int rawADC = analogRead(BATTERY_ADC_PIN);
    float dividerVoltage = (rawADC / ADC_RESOLUTION) * ADC_REF_VOLTAGE;
    float current_mA = (dividerVoltage / (R1 + R2)) * 1000.0;
    float voltageSag = battIdleVoltage - battLoadVoltage;
    float estRange = KNWON_RANGE_MILES * (percent / 100.0);

    Serial.println("------ Battery (Full) ------");

    // Voltage section
    Serial.println("\n--- VOLTAGE ---");
    Serial.print("Battery Voltage: ");
    Serial.print(voltage, 2);
    Serial.println(" V");

    Serial.print("Divider Voltage: ");
    Serial.print(dividerVoltage, 3);
    Serial.println(" V");

    Serial.print("Idle Voltage: ");
    Serial.print(battIdleVoltage, 2);
    Serial.println(" V");

    Serial.print("Load Voltage: ");
    Serial.print(battLoadVoltage, 2);
    Serial.println(" V");

    Serial.print("Voltage Sag: ");
    Serial.print(voltageSag, 2);
    Serial.println(" V");

    // ADC section
    Serial.println("\n--- ADC ---");
    Serial.print("Raw ADC: ");
    Serial.println(rawADC);

    Serial.print("ADC Ref: ");
    Serial.print(ADC_REF_VOLTAGE, 2);
    Serial.println(" V");

    // Battery percentage and health
    Serial.println("\n--- BATTERY STATE ---");
    Serial.print("Charge: ");
    Serial.print(percent);
    Serial.println("%");

    Serial.print("Status: ");
    if (voltage >= BATT_FULL)
        Serial.println("FULL");
    else if (voltage >= BATT_NOMINAL)
        Serial.println("GOOD");
    else if (voltage >= BATT_CUTOFF)
        Serial.println("LOW");
    else
        Serial.println("CRITICAL");

    // Current and capacity
    Serial.println("\n--- CAPACITY ---");
    Serial.print("Current Draw: ");
    Serial.print(current_mA, 2);
    Serial.println(" mA");

    Serial.print("Voltage Change Rate: ");
    Serial.print(battVoltageChangeRate, 3);
    Serial.println(" V/sec");

    // Range estimation
    Serial.println("\n--- RANGE ---");
    Serial.print("Estimated Range: ");
    Serial.print(estRange, 1);
    Serial.println(" miles");

    Serial.print("Known Range: ");
    Serial.print(KNWON_RANGE_MILES, 1);
    Serial.println(" miles @ full charge");

    // Battery limits
    Serial.println("\n--- LIMITS ---");
    Serial.print("Full: ");
    Serial.print(BATT_FULL, 1);
    Serial.println(" V");

    Serial.print("Nominal: ");
    Serial.print(BATT_NOMINAL, 1);
    Serial.println(" V");

    Serial.print("Cutoff: ");
    Serial.print(BATT_CUTOFF, 1);
    Serial.println(" V");
}

void printESP32Info()
{
    float temp = (temperature_sens_read() - 32) / 1.8;
    uint32_t freeHeap = ESP.getFreeHeap();
    uint32_t totalHeap = ESP.getHeapSize();
    uint32_t usedHeap = totalHeap - freeHeap;
    uint8_t heapPercent = (usedHeap * 100) / totalHeap;

    Serial.println("------ ESP32 System Info ------");

    // CPU and performance
    Serial.println("\n--- CPU & PERFORMANCE ---");
    Serial.print("CPU Frequency: ");
    Serial.print(ESP.getCpuFreqMHz());
    Serial.println(" MHz");

    Serial.print("Chip Revision: ");
    Serial.println(ESP.getChipRevision());

    Serial.print("Cores: ");
    Serial.println(2); // ESP32 has 2 cores

    // Memory information
    Serial.println("\n--- MEMORY ---");
    Serial.print("Total Heap: ");
    Serial.print(totalHeap);
    Serial.println(" bytes");

    Serial.print("Free Heap: ");
    Serial.print(freeHeap);
    Serial.println(" bytes");

    Serial.print("Used Heap: ");
    Serial.print(usedHeap);
    Serial.println(" bytes");

    Serial.print("Heap Usage: ");
    Serial.print(heapPercent);
    Serial.println("%");

    // Flash information
    Serial.println("\n--- FLASH ---");
    Serial.print("Flash Size: ");
    Serial.print(ESP.getFlashChipSize() / 1024 / 1024);
    Serial.println(" MB");

    Serial.print("Flash Speed: ");
    Serial.print(ESP.getFlashChipSpeed() / 1000000);
    Serial.println(" MHz");

    // Temperature
    Serial.println("\n--- TEMPERATURE ---");
    Serial.print("Internal Temp: ");
    Serial.print(temp, 1);
    Serial.println(" °C");

    // Timing and uptime
    Serial.println("\n--- UPTIME ---");
    Serial.print("System Uptime: ");
    printDuration(millis());
    Serial.println();

    // System status
    Serial.println("\n--- SYSTEM STATUS ---");
    Serial.print("SDK Version: ");
    Serial.println(ESP.getSdkVersion());

    uint64_t chipid = ESP.getEfuseMac();
    Serial.print("Chip ID: ");
    Serial.printf("%04X%08X\n", (uint16_t)(chipid >> 32), (uint32_t)chipid);
}

void scanI2C()
{
    Serial.println("SCANNING I2C BUS...");
    int count = 0;
    for (uint8_t addr = 1; addr < 127; addr++)
    {
        Wire.beginTransmission(addr);
        if (Wire.endTransmission() == 0)
        {
            Serial.print(" Found: 0x");
            if (addr < 16)
                Serial.print("0");
            Serial.println(addr, HEX);
            count++;
        }
    }
    if (count == 0)
        Serial.println(" NO DEVICES FOUND!");
    else
    {
        Serial.print(" ");
        Serial.print(count);
        Serial.println(" DEVICE(S) FOUND");
    }
    Serial.println(" EXPECTED: 0x53 = ADXL345");
}

void printAllStatus()
{
    Serial.println("========================================");
    Serial.println("            FULL SYSTEM STATUS ");
    Serial.println("========================================\n");

    Serial.println(">>> MOTOR CONTROL\n");
    Serial.print("Motor State: ");
    Serial.println(motorActive ? "ACTIVE" : "INACTIVE");

    Serial.print("Kill Switch: ");
    Serial.println(killPressed ? "PRESSED" : "READY");

    Serial.print("Kill Flag: ");
    Serial.println(killFlag ? "TRIGGERED" : "CLEAR");

    Serial.print("Current DAC: ");
    Serial.print(currentDAC);
    Serial.print("/255 (");
    Serial.print((currentDAC / 255.0) * 3.3, 2);
    Serial.println("V)");

    Serial.print("Target DAC: ");
    Serial.println(targetDAC);

    Serial.print("Max Speed %: ");
    Serial.println(maxSpeedPct);

    Serial.print("Engage Threshold: ");
    Serial.print(ENGAGE_MPH, 1);
    Serial.println(" MPH");

    Serial.print("Disengage Threshold: ");
    Serial.print(DISENGAGE_MPH, 1);
    Serial.println(" MPH");

    int motorPercent = map(currentDAC, 0, DAC_MAX, 0, 100);
    Serial.print("Motor Output: ");
    Serial.print(motorPercent);
    Serial.println("%\n");

    Serial.println(">>> BATTERY STATUS\n");
    printBatteryFull();
    Serial.println();

    Serial.println(">>> WHEEL SPEED\n");
    printWheelFull();
    Serial.println();

    Serial.println(">>> MOTOR HALL SENSOR\n");
    printMotorHallFull();
    Serial.println();

    if (adxlReady)
    {
        Serial.println(">>> ACCELEROMETER\n");
        readADXL345();
        printAccelFull();
    }
    else
    {
        Serial.println("------ ADXL345: NOT CONNECTED ------");
    }
    Serial.println();

    Serial.println(">>> TRIP DATA\n");
    printTripFull();
    Serial.println();

    Serial.println(">>> SESSION STATISTICS\n");
    printSessionStats();
    Serial.println();

    Serial.println(">>> ESP32 SYSTEM INFO\n");
    printESP32Info();
    Serial.println();

    Serial.println("========================================");
    Serial.println("         STATUS UPDATE COMPLETE");
    Serial.println("========================================");
}

void printRawValues()
{
    unsigned long wInterval, mInterval, mPulseCount, wPulseCount;
    noInterrupts();
    wInterval = wheelInterval;
    mInterval = motorHallInterval;
    mPulseCount = motorHallPulseCount;
    wPulseCount = wheelPulseCount;
    interrupts();

    int battRaw = analogRead(BATTERY_ADC_PIN);
    int killState = digitalRead(MAG_KILL_PIN);
    int wheelState = digitalRead(MAG_SPEED_PIN);
    int hallState = digitalRead(MOTOR_HALL_PIN);

    Serial.println("------------ RAW SENSOR VALUES -----------");
    Serial.print(" BATTERY ADC (GPIO 34): ");
    Serial.println(battRaw);
    Serial.print(" KILL SWITCH (GPIO 32): ");
    Serial.println(killState ? "HIGH(NO MAGNET)" : "LOW(MAGNET)");
    Serial.print(" MOTOR HALL (GPIO 35): ");
    Serial.println(hallState ? "HIGH" : "LOW");
    Serial.print(" WHEEL PULSE INTERVAL: ");
    Serial.println(wInterval);
    Serial.print(" WHEEL PULSE COUNT: ");
    Serial.println(wPulseCount);
    Serial.print(" MOTOR HALL INTERVAL: ");

    Serial.print(mInterval);
    Serial.println(" US");

    Serial.print(" MOTOR HALL PUSLE COUNT: ");
    Serial.println(mPulseCount);
    Serial.print(" DAC OUTPUT: ");
    Serial.println(currentDAC);
    Serial.print(" MILLIS(): ");
    Serial.println(millis());
    Serial.print(" MICROS(): ");
    Serial.println(micros());

    if (adxlReady)
    {
        readADXL345();
        Serial.print(" ADXL345 raw: X=");
        Serial.print((int)(accelX / 0.0039));
        Serial.print(" Y=");
        Serial.print((int)(accelY / 0.0039));
        Serial.print(" Z=");
        Serial.println((int)(accelZ / 0.0039));
    }
}

void printDuration(unsigned long ms)
{
    unsigned long sec = ms / 1000;
    unsigned long min = sec / 60;
    unsigned long hr = min / 60;
    Serial.print(hr);
    Serial.print("h ");
    Serial.print(min % 60);
    Serial.print("m ");
    Serial.print(sec % 60);
    Serial.print("s ");
}