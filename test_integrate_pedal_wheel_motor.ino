#include <Servo.h>

// -------- PIN SETUP --------
#define ESC_PIN 9          

const int speedSensorPin = 2;   // wheel
const int pedalSensorPin = 3;   // pedals

// -------- ESC --------
Servo esc;

// -------- SPEED --------
volatile unsigned long lastWheelTime = 0;
volatile unsigned long wheelPeriod = 0;

// -------- CADENCE --------
volatile unsigned long lastPedalTime = 0;
volatile unsigned long pedalPeriod = 0;

float wheelDiameter = 0.12; // meters
const int magnetsPerPedalRev = 1;

// -------- PEDAL ASSIST TUNING --------
const float minCadence = 20.0;   // RPM → start assisting
const float maxCadence = 100.0;  // RPM → full assist

void setup() {
  Serial.begin(9600);
  Serial.println("Starting pedal-assist system...");

  // ESC setup
  esc.attach(ESC_PIN, 1000, 2000);
  esc.writeMicroseconds(1000);
  delay(3000); // arm ESC

  // Sensor setup
  pinMode(speedSensorPin, INPUT_PULLUP);
  pinMode(pedalSensorPin, INPUT_PULLUP);

  attachInterrupt(digitalPinToInterrupt(speedSensorPin), wheelDetected, FALLING);
  attachInterrupt(digitalPinToInterrupt(pedalSensorPin), pedalDetected, FALLING);
}

void loop() {
  // -------- CADENCE CALC --------
  float cadence = 0;

  if (pedalPeriod > 0 && (millis() - lastPedalTime / 1000) < 2000) {
    float timeSeconds = pedalPeriod / 1000000.0;
    cadence = (60.0 / timeSeconds) / magnetsPerPedalRev;
  }

  // -------- PEDAL → THROTTLE --------
  int throttleUs = 1000; // default = off

  if (cadence > minCadence) {
    float clampedCadence = constrain(cadence, minCadence, maxCadence);

    // map cadence → throttle
    throttleUs = map(clampedCadence, minCadence, maxCadence, 1100, 2000);
  }

  esc.writeMicroseconds(throttleUs);

  // -------- SPEED CALC --------
  float speed = 0;

  if (wheelPeriod > 0 && (millis() - lastWheelTime / 1000) < 2000) {
    float timeSeconds = wheelPeriod / 1000000.0;
    float circumference = 3.1416 * wheelDiameter;
    speed = circumference / timeSeconds;
  }

  // -------- SERIAL OUTPUT --------
  Serial.print("Cadence(RPM): ");
  Serial.print(cadence);

  Serial.print(" | Throttle(us): ");
  Serial.print(throttleUs);

  Serial.print(" | Speed(m/s): ");
  Serial.println(speed);

  delay(100);
}

// -------- INTERRUPTS --------

// Wheel speed
void wheelDetected() {
  unsigned long now = micros();
  wheelPeriod = now - lastWheelTime;
  lastWheelTime = now;
}

// Pedal cadence
void pedalDetected() {
  unsigned long now = micros();

  if (now - lastPedalTime > 5000) { // debounce
    pedalPeriod = now - lastPedalTime;
    lastPedalTime = now;
  }
}