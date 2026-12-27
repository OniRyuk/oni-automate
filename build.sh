#!/bin/bash
# Rebuild Karakuri.apk from source. Needs JDK17 + Android build-tools 34 + platform 34
# (defaults below point at a local ~/workspace/tools install; override with env vars).
set -e
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk-17}"
SDK="${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}"
BT="$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)"; BT="${BT%/}"
JAR="$(ls "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)"
export PATH="$JAVA_HOME/bin:$PATH"
rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml \
  --java build/gen --min-sdk-version 26 --target-sdk-version 34 --version-code 33 --version-name 5.5 build/res.zip
find src build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -cp "$JAR" -d build/classes @build/sources.txt
"$BT/d8" --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
cd build && zip -q unsigned.apk -j dex/classes.dex && cd ..
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ "$UNSIGNED" = "1" ]; then cp build/aligned.apk Karakuri-unsigned.apk; echo "OK unsigned: $(pwd)/Karakuri-unsigned.apk"; exit 0; fi
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias oni -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Karakuri, O=OniRyuk"
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out Karakuri.apk build/aligned.apk
"$BT/apksigner" verify Karakuri.apk && echo "OK: $(pwd)/Karakuri.apk"
