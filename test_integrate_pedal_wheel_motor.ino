#include <Servo.h>

// -------- PIN SETUP --------
#define ESC_PIN 9          
#define POT_PIN A0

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
const int magnetsPerPedalRev = 1; // adjust if needed

void setup() {
  Serial.begin(9600);
  Serial.println("Starting system...");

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
  // -------- MOTOR CONTROL --------
  int potValue = analogRead(POT_PIN);
  int throttleUs = map(potValue, 0, 1023, 1000, 2000);
  throttleUs = constrain(throttleUs, 1000, 2000);
  esc.writeMicroseconds(throttleUs);

  // -------- SPEED --------
  float speed = 0;
  if (wheelPeriod > 0 && (millis() - lastWheelTime / 1000) < 2000) {
    float timeSeconds = wheelPeriod / 1000000.0;
    float circumference = 3.1416 * wheelDiameter;
    speed = circumference / timeSeconds;
  }

  // -------- CADENCE --------
  float cadence = 0;
  if (pedalPeriod > 0 && (millis() - lastPedalTime / 1000) < 2000) {
    float timeSeconds = pedalPeriod / 1000000.0;
    cadence = (60.0 / timeSeconds) / magnetsPerPedalRev;
  }

  // -------- SERIAL OUTPUT --------
  Serial.print("Throttle(us): ");
  Serial.print(throttleUs);

  Serial.print(" | Speed(m/s): ");
  Serial.print(speed);

  Serial.print(" | Cadence(RPM): ");
  Serial.println(cadence);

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

  if (now - lastPedalTime > 5000) { // debounce (~5ms)
    pedalPeriod = now - lastPedalTime;
    lastPedalTime = now;
  }
}