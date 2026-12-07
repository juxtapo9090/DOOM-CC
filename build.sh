#!/usr/bin/env bash
# gradle-free build: aapt2 → javac → d8 → zipalign → apksigner. Output: out/doom-cc.apk
set -euo pipefail
cd "$(dirname "$0")"
SDK=/opt/android-sdk; BT=$SDK/build-tools/36.0.0; JAR=$SDK/platforms/android-36/android.jar
rm -rf out && mkdir -p out/res out/gen out/classes out/dex
$BT/aapt2 compile --dir app/res -o out/res/res.zip
$BT/aapt2 link -o out/base.apk -I $JAR --manifest app/AndroidManifest.xml -A app/assets \
  --min-sdk-version 33 --target-sdk-version 36 --version-code "${VCODE:-1}" --version-name "${VNAME:-0.1}" \
  --java out/gen out/res/res.zip
javac --release 17 -nowarn -cp $JAR -d out/classes $(find app/src out/gen -name '*.java')
$BT/d8 --min-api 33 --lib $JAR --output out/dex $(find out/classes -name '*.class')
cp out/base.apk out/unsigned.apk && (cd out/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 out/unsigned.apk out/aligned.apk
$BT/apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out out/doom-cc.apk out/aligned.apk
ls -la out/doom-cc.apk
