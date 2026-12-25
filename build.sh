#!/bin/bash
set -e
SDK=/opt/android-sdk; BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-34/android.jar
cd "$(dirname "$0")"; rm -rf out; mkdir -p out/classes out/dex
$BT/aapt2 compile --dir res -o out/res.zip
$BT/aapt2 link -o out/base.apk -I $JAR --manifest AndroidManifest.xml --java out/gen out/res.zip
javac -source 8 -target 8 -Xlint:-options -cp $JAR -d out/classes $(find src out/gen -name '*.java')
$BT/d8 --lib $JAR --min-api 21 --output out/dex $(find out/classes -name '*.class')
cp out/base.apk out/unsigned.apk
(cd out/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 out/unsigned.apk out/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias key -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=NeonArrowMaze" 
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out NeonArrowMaze.apk out/aligned.apk
ls -la NeonArrowMaze.apk
