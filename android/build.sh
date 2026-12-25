#!/usr/bin/env bash
# Builds the offline Noor Al-Bayan APK from the web app at the repository root.
#
# No Gradle, no AndroidX, no Capacitor: the app is one Activity plus a WebView, built with
# aapt2 / javac / d8 / zipalign / apksigner straight from the Android SDK build-tools.
#
# Needs: JAVA (11+), ANDROID_HOME or ANDROID_SDK_ROOT with build-tools and a platform.
# Output: android/build/app-debug.apk
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
OUT="$HERE/build"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] || [ ! -d "$SDK" ]; then
  echo "ANDROID_HOME / ANDROID_SDK_ROOT is not set" >&2
  exit 1
fi

# Newest numeric build-tools.
BT="$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sed 's:/*$::' | grep -E '/[0-9]+(\.[0-9]+)*$' | sort -V | tail -1)"
if [ -z "$BT" ]; then
  echo "build-tools not found under $SDK/build-tools" >&2
  exit 1
fi

# Prefer a stable platform jar: android-34, then 35, 36, else the highest numeric one.
PLAT=""
for api in 34 35 36; do
  if [ -d "$SDK/platforms/android-$api" ]; then PLAT="$SDK/platforms/android-$api"; break; fi
done
if [ -z "$PLAT" ]; then
  PLAT="$(ls -d "$SDK"/platforms/android-*/ 2>/dev/null | sed 's:/*$::' | grep -E '/android-[0-9]+$' | sort -V | tail -1)"
fi
if [ -z "$PLAT" ]; then
  echo "android platform not found under $SDK/platforms" >&2
  exit 1
fi

JAR="$PLAT/android.jar"
[ -f "$JAR" ] || { echo "android.jar not found at $JAR" >&2; exit 1; }

MIN_SDK="${MIN_SDK:-21}"
TARGET_SDK="${TARGET_SDK:-34}"
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0}"

echo "build-tools: $BT"
echo "platform:    $PLAT"
echo "version:     $VERSION_NAME ($VERSION_CODE)"

rm -rf "$OUT"
mkdir -p "$OUT/assets" "$OUT/gen" "$OUT/classes" "$OUT/dex"

# 1) Stage the web app exactly as published: index.html + assets/.
cp "$ROOT/index.html" "$OUT/assets/index.html"
cp -R "$ROOT/assets" "$OUT/assets/assets"

# 2) Compile resources.
"$BT/aapt2" compile --dir "$HERE/app/src/main/res" -o "$OUT/res.zip"

# 3) Link manifest + resources + the staged web app.
"$BT/aapt2" link \
  -o "$OUT/base.apk" \
  -I "$JAR" \
  --manifest "$HERE/app/src/main/AndroidManifest.xml" \
  -A "$OUT/assets" \
  --java "$OUT/gen" \
  --min-sdk-version "$MIN_SDK" \
  --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  --no-compress-regex '\.(mp3|m4a|wav|ogg|webp|png|jpg|jpeg|woff2)$' \
  "$OUT/res.zip"

# 4) Java -> class -> dex.
find "$HERE/app/src/main/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$JAR" -classpath "$JAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --lib "$JAR" --min-api "$MIN_SDK" --output "$OUT/dex" @"$OUT/classes.txt"

# 5) Package, align, sign (debug key, installable straight from a link).
cp "$OUT/base.apk" "$OUT/unsigned.apk"
( cd "$OUT/dex" && zip -q -X "$OUT/unsigned.apk" classes.dex )
"$BT/zipalign" -p -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign \
  --ks "$HERE/debug.keystore" \
  --ks-key-alias androiddebugkey \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out "$OUT/app-debug.apk" \
  "$OUT/aligned.apk"

"$BT/apksigner" verify --print-certs "$OUT/app-debug.apk" | head -4
echo "APK: $OUT/app-debug.apk"
echo "APK bytes: $(wc -c < "$OUT/app-debug.apk")"
