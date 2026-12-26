#!/bin/bash
# Builds the APK without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Needs JAVA_HOME (JDK 17+), ANDROID_SDK (with platforms/android-35 and build-tools) and a keystore.
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")"
JAVA_HOME="${JAVA_HOME:-$(ls -d "$HOME"/jdk/jdk-17* | head -1)}"
SDK="${ANDROID_SDK:-$HOME/android-sdk}"
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
JAR="$SDK/platforms/android-35/android.jar"
KEYSTORE="${KEYSTORE:-../keys/release.jks}"
KEYPASS_FILE="${KEYPASS_FILE:-../keys/release.pass}"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf build && mkdir -p build/res build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen build/res/res.zip
javac -source 11 -target 11 -Xlint:-options -nowarn -cp "$JAR:libs/core-3.6.0.jar" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class') libs/core-3.6.0.jar
cp build/base.apk build/unaligned.apk
(cd build/dex && zip -q -j ../unaligned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unaligned.apk build/aligned.apk
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "file:$KEYPASS_FILE" --out build/pi-remote-control.apk build/aligned.apk
"$BT/apksigner" verify --print-certs build/pi-remote-control.apk | head -2
ls -la build/pi-remote-control.apk
