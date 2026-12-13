#!/usr/bin/env bash
# 推箱子 / Sokoban —— 无 Gradle 的最小化 Android 构建脚本
# 依赖：JDK 17+、Android SDK（build-tools + platform）
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"

if [ ! -d "$SDK" ]; then
  echo "Android SDK not found. Set ANDROID_SDK_ROOT (e.g. export ANDROID_SDK_ROOT=\$HOME/Android/Sdk)" >&2
  exit 1
fi

BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)"
PLATFORM_DIR="$(ls -d "$SDK"/platforms/android-* 2>/dev/null | sort -V | tail -1)"
PLATFORM="$PLATFORM_DIR/android.jar"
OUT="$ROOT/build"

[ -x "$BT/aapt2" ] || { echo "aapt2 not found in $BT" >&2; exit 1; }
[ -f "$PLATFORM" ] || { echo "android.jar not found in $PLATFORM_DIR" >&2; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "==> aapt2 compile"
"$BT/aapt2" compile --dir "$ROOT/res" -o "$OUT/res.zip"

echo "==> aapt2 link"
"$BT/aapt2" link -o "$OUT/unsigned.apk" \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -R "$OUT/res.zip" \
  --java "$OUT/gen" \
  --min-sdk-version 24 --target-sdk-version 34 \
  --auto-add-overlay

echo "==> javac"
javac -source 8 -target 8 -encoding UTF-8 -nowarn \
  -classpath "$PLATFORM" -d "$OUT/classes" \
  $(find "$ROOT/src" "$OUT/gen" -name "*.java")

echo "==> d8"
"$BT/d8" --release --min-api 24 --lib "$PLATFORM" --output "$OUT/dex" \
  $(find "$OUT/classes" -name "*.class")

(cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex)

echo "==> zipalign"
"$BT/zipalign" -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

KS="${SOKOBAN_KEYSTORE:-$HOME/.sokoban/debug.keystore}"
mkdir -p "$(dirname "$KS")"
if [ ! -f "$KS" ]; then
  echo "==> generate debug keystore at $KS"
  keytool -genkeypair -keystore "$KS" \
    -storepass android -keypass android -alias androiddebugkey \
    -dname "CN=Android Debug,O=Android,C=US" \
    -keyalg RSA -keysize 2048 -validity 10000
fi

echo "==> apksigner"
"$BT/apksigner" sign --ks "$KS" \
  --ks-pass pass:android --key-pass pass:android \
  --out "$OUT/sokoban.apk" "$OUT/aligned.apk"

echo "==> verify"
"$BT/apksigner" verify "$OUT/sokoban.apk"
echo "Built: $OUT/sokoban.apk"
