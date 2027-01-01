#!/bin/sh
set -e
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
BT="$HOME/Android/build-tools/36.0.0"
AJ="$HOME/Android/platforms/android-36/android.jar"
rm -rf gen classes dex unz
mkdir -p gen classes dex unz

"$BT/aapt2" compile --dir res -o res.zip
"$BT/aapt2" link --manifest AndroidManifest.xml --java gen -o unsigned.apk \
  -I "$AJ" res.zip --min-sdk-version 26 --target-sdk-version 36 --version-code 2 --version-name 1.1.0

find src gen -name "*.java" > sources.txt
javac -source 17 -target 17 -cp "$AJ" -d classes @sources.txt

"$BT/d8" --lib "$AJ" --min-api 26 --output dex $(find classes -name '*.class')
unzip -o -q unsigned.apk -d unz
cp dex/classes.dex unz/classes.dex
(cd unz && zip -q -0 ../app-unsigned.apk resources.arsc && zip -q -r ../app-unsigned.apk . -x resources.arsc)
"$BT/zipalign" -f 4 app-unsigned.apk app-aligned.apk

if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -alias floatask -keyalg RSA -keysize 2048 \
    -validity 3650 -storepass 123456 -keypass 123456 -dname "CN=FloatAsk" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:123456 --key-pass pass:123456 app-aligned.apk
mv app-aligned.apk FloatAsk.apk
echo "Built: FloatAsk.apk"
