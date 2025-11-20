int digitalpin = 12;
void setup()
{
    pinMode(digitalpin, INPUT);
    Serial.begin(9600);
}

void loop()
{
    int value = digitalRead(digitalpin);
    Serial.print("digital read: ");
    Serial.println(value);
}
// https://www.youtube.com/watch?v=wVDju7Pea2Y