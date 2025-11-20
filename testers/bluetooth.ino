/* does not work from what i know */
// int digitalpin =12;
// #include <SoftwareSerial.h>

// SoftwareSerial blue(2,3);

// void setup() {
//   // put your setup code here, to run once:
//   Serial.begin(9600);
//   Serial.println("starting program");
//   blue.begin(9600);
//   pinMode(digitalpin, OUTPUT);
// }

// void loop() {
//   // put your main code here, to run repeatedly:

//   if (blue.available()){
//     char output = blue.read();
//     Serial.println(output);
//     if (output=='1'){
//       digitalWrite(digitalpin, HIGH);
//       Serial.println("LED ON");
//     }else if (output=='0'){
//       digitalWrite(digitalpin,LOW);
//     }

//   }
// 