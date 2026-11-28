#!/usr/bin/env bash
# 手工构建（不依赖 Gradle）：aapt2 → javac → d8 → zipalign → apksigner
set -e
export PATH=/home/user/android-sdk/jdk17/bin:$PATH
export JAVA_HOME=/home/user/android-sdk/jdk17

SDK=/home/user/android-sdk
BT=$SDK/build-tools/33.0.2
PLAT=$SDK/platforms/android-33/android.jar
ROOT=/home/user/replica-xiaoyuan
SRC=$ROOT/app/src/main
OUT=$ROOT/build
KS=$ROOT/keystore/release.jks
APK=$ROOT/out/xiaoben-ai-1.49.1.apk

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$ROOT/out" "$(dirname "$KS")"

echo "==> aapt2 compile"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res"

echo "==> aapt2 link"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$PLAT" \
  --manifest "$SRC/AndroidManifest.xml" \
  --java "$OUT/gen" \
  --min-sdk-version 24 --target-sdk-version 33 \
  -A "$SRC/assets" \
  "$OUT"/res/*.flat

echo "==> javac"
find "$SRC/java" "$OUT/gen" -name "*.java" > "$OUT/sources.txt"
javac --release 8 -encoding UTF-8 -nowarn -cp "$PLAT" -d "$OUT/classes" @"$OUT/sources.txt"

echo "==> 自测（Robolectric 在 JVM 上真跑 Activity，失败则停止打包）"
bash "$ROOT/tools_tmp/selftest/run.sh" || { echo "!! 自测失败，已停止打包"; exit 1; }

echo "==> d8"
find "$OUT/classes" -name "*.class" > "$OUT/classes.txt"
"$BT/d8" --release --min-api 24 --lib "$PLAT" --output "$OUT/dex" @"$OUT/classes.txt"

echo "==> package dex"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT" && zip -q -j unsigned.apk dex/classes.dex)

echo "==> zipalign"
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f "$KS" ]; then
  echo "==> generate keystore"
  keytool -genkeypair -v -keystore "$KS" -storetype JKS -storepass android123 \
    -keypass android123 -alias leo -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Leo Replica, OU=Demo, O=Demo, L=Shenzhen, S=Guangdong, C=CN" >/dev/null
fi

echo "==> sign"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android123 --key-pass pass:android123 \
  --min-sdk-version 24 --out "$APK" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$APK" | head -5

ls -lh "$APK"
echo "OK: $APK"
