#!/bin/sh
set -e
BT=~/sdk/build-tools-34
AJ=~/sdk/platforms/android-35/android.jar
V=${1:-1}
cd ~/usbformat
rm -rf build gen classes
mkdir -p build gen classes
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/USBFormat.apk -I "$AJ" --manifest AndroidManifest.xml --java gen --min-sdk-version 23 --target-sdk-version 34 build/res.zip
find src gen -name '*.java' > build/sources.txt
~/jdk17/bin/javac -encoding UTF-8 -source 8 -target 8 -nowarn -classpath "$AJ" -d classes @build/sources.txt
mkdir -p build/dex
$BT/d8 --lib "$AJ" --min-api 23 --output build/dex $(find classes -name '*.class')
(cd build/dex && $BT/aapt add ../USBFormat.apk classes.dex >/dev/null)
$BT/zipalign -f 4 build/USBFormat.apk "build/USBFormat-v$V-unsigned.apk"
ls -la "build/USBFormat-v$V-unsigned.apk"
