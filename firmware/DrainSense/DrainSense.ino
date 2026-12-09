#include <WiFi.h>
#include <WebServer.h>
#include <HTTPClient.h>
#include <WiFiClientSecure.h>
#include <time.h>
#include "secrets.h"
WebServer server(80);
int methane=0,airQuality=0; unsigned long startTime,lastRead; bool warmingUp=true;
int readSensor(int pin){long sum=0;for(int i=0;i<20;i++){sum+=analogRead(pin);delay(2);}return sum/20;}
void readSensors(){methane=readSensor(4);airQuality=readSensor(5);warmingUp=millis()-startTime<120000;}
String payload(){return String("{\"methane\":")+methane+",\"airQuality\":"+airQuality+",\"methaneHigh\":"+(methane>2000?"true":"false")+",\"airHigh\":"+(airQuality>2000?"true":"false")+",\"warmingUp\":"+(warmingUp?"true":"false")+"}";}
void sendCloud(){if(WiFi.status()!=WL_CONNECTED||strlen(ROOT_CA)==0||time(nullptr)<1700000000)return;WiFiClientSecure tls;tls.setCACert(ROOT_CA);HTTPClient http;http.setTimeout(3000);if(http.begin(tls,CLOUD_URL)){http.addHeader("Content-Type","application/json");http.addHeader("Authorization",String("Bearer ")+DEVICE_TOKEN);Serial.println(http.POST(payload()));http.end();}}
void setup(){Serial.begin(115200);pinMode(4,INPUT);pinMode(5,INPUT);analogReadResolution(12);startTime=millis();WiFi.mode(WIFI_AP_STA);WiFi.softAP("DrainSense-AI",AP_PASSWORD);WiFi.begin(WIFI_SSID,WIFI_PASSWORD);WiFi.setAutoReconnect(true);configTime(0,0,"pool.ntp.org","time.nist.gov");readSensors();server.on("/data",[]{server.sendHeader("Cache-Control","no-store");server.send(200,"application/json",payload());});server.on("/",[]{server.send(200,"text/plain","DrainSense AI Server Running");});server.begin();}
void loop(){server.handleClient();if(millis()-lastRead>=2000){lastRead=millis();readSensors();Serial.println(payload());sendCloud();}}
