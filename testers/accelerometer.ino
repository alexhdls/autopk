// does not work
// #inlcude < Wire.h>

// #define acc (0x53)

// byte values[6];
// char output[512];

// void setup()
// {
//     Wire.begin();
//     Serial.begin(9600);

//     Wire.beginTransmission(acc);
//     Wire.write(0x2D);
//     Wire.write(0);
//     Wire.endTransmission();

//     Wire.beginTransmission(acc);
//     Wire.write(0x2D);
//     Wire.write(16);
//     Wire.endTransmission();

//     Wire.beginTransmission(acc);
//     Wire.write(0x2D);
//     Wire.write(8);
//     Wire.endTransmission();
// }

// void loop()
// {
//     int xyz = 0x32;
//     int x, y, z;

//     Wire.beginTransmission(acc);
//     Wire.write(xyz);
//     Wire.endTransmission();

//     Wire.beginTransmission(acc);
//     Wire.requestFrom(acc, 6);

//     int i = 0;
//     while (Wire.available())
//     {
//         values[i] = Wire.read();
//         i++;
//     }
//     Wire.endTransmission();

//     x = (((int)values[1]) << 8) | values[0];
//     y = (((int)values[3]) << 8) | values[2];
//     z = (((int)values[5]) << 8) | values[4];

//     sprintf(output, "%d %d %d", x, y, z);
//     Serial.print(output);
//     Serial.write(10);

//     delay(1000);
// }