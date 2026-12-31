// declarations only: used to type-check sketches
#pragma once
#include <stdint.h>
#include <stddef.h>
#include <string.h>
typedef uint8_t byte; typedef bool boolean;
#define HIGH 1
#define LOW 0
#define INPUT 0
#define OUTPUT 1
#define INPUT_PULLUP 2
#define LED_BUILTIN 13
#define A0 14
#define HEX 16
#define WIFI_STA 1
#define WL_CONNECTED 3
void pinMode(int,int); void digitalWrite(int,int); int digitalRead(int); int analogRead(int); void analogWrite(int,int);
void delay(unsigned long); void delayMicroseconds(unsigned); unsigned long millis(); unsigned long micros(); void tone(int,unsigned,unsigned long=0);
void neopixelWrite(int,int,int,int); void* ps_malloc(size_t);
struct String { String(const char* =""); String(int); unsigned length() const; const char* c_str() const; String operator+(const String&) const; };
struct SerialT { void begin(long); int available(); int read(); template<class T> void print(T,int=10); template<class T> void println(T,int=10); void println(); } inline Serial;
struct WireT { void begin(); void beginTransmission(int); int endTransmission(); int requestFrom(int,int); int read(); void write(int); } inline Wire;
struct WiFiT { void mode(int); void begin(const char*,const char* =nullptr); int status(); String localIP(); int scanNetworks(); String SSID(int); } inline WiFi;
struct EspT { uint32_t getPsramSize(); uint32_t getFlashChipSize(); uint32_t getFreePsram(); uint32_t getFreeHeap(); } inline ESP;
struct ArduinoLEDMatrix { void begin(); void loadFrame(const uint32_t*); };
inline const uint32_t LEDMATRIX_HEART_BIG[3] = {};
