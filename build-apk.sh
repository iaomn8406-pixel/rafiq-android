#!/usr/bin/env bash
# بناء APK من غير Gradle: aapt2 + javac + d8 + apksigner
# محتاج: JDK 17 (أو 11)، و Android SDK فيه build-tools + platform.
#   ANDROID_SDK=/path/to/sdk ./build-apk.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK:-${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/tmp/sdk}}}"
BUILD="$ROOT/build"
OUT="$ROOT/dist"

# التوقيع اختياري: مفيش أي مفتاح ولا باسورد جوه المشروع.
#   RAFIQ_KEYSTORE=/path/to/key.jks RAFIQ_KS_PASS=... ./build-apk.sh
#   لو مش موجودين، البناء يطلع APK مش موقّع (لازم توقّعه قبل التثبيت).
KS="${RAFIQ_KEYSTORE:-}"
KSPASS="${RAFIQ_KS_PASS:-}"
KSPASS_KEY="${RAFIQ_KEY_PASS:-${RAFIQ_KS_PASS:-}}"
KS_ALIAS="${RAFIQ_KS_ALIAS:-rafiq}"
VERSION_NAME="${VERSION_NAME:-0.9.0}"
VERSION_CODE="${VERSION_CODE:-10}"

# --- JDK (محتاجين javac و keytool)
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/javac" ]; then
  for c in /tmp/jdk-17*/bin /tmp/jdk-21*/bin /usr/lib/jvm/*/bin; do
    if [ -x "$c/javac" ]; then JAVA_HOME="$(dirname "$c")"; break; fi
  done
fi
[ -x "${JAVA_HOME:-}/bin/javac" ] || { echo "مفيش JDK (javac). حدد JAVA_HOME."; exit 1; }
JAVAC="$JAVA_HOME/bin/javac"
KEYTOOL="$JAVA_HOME/bin/keytool"
[ -x "$KEYTOOL" ] || KEYTOOL=keytool

# --- build-tools (ندور على أحدث نسخة فيها aapt2 و d8)
BT="${BUILD_TOOLS:-}"
if [ -z "$BT" ] || [ ! -x "$BT/aapt2" ]; then
  BT=""
  for d in "$SDK"/build-tools/*/ "$SDK"/android-*/; do
    if [ -x "$d/aapt2" ] && [ -x "$d/d8" ]; then BT="${d%/}"; fi
  done
fi
[ -n "$BT" ] && [ -x "$BT/aapt2" ] || { echo "مفيش build-tools في $SDK"; exit 1; }

# --- android.jar (أحدث platform متاح)
PLATFORM_JAR="${PLATFORM_JAR:-}"
if [ -z "$PLATFORM_JAR" ] || [ ! -f "$PLATFORM_JAR" ]; then
  PLATFORM_JAR=""
  for j in "$SDK"/platforms/android-*/android.jar "$SDK"/android-*/android.jar; do
    [ -f "$j" ] && PLATFORM_JAR="$j"
  done
fi
[ -n "$PLATFORM_JAR" ] && [ -f "$PLATFORM_JAR" ] || { echo "مفيش android.jar في $SDK"; exit 1; }

echo "== SDK: $SDK"
echo "== build-tools: $BT"
echo "== android.jar: $PLATFORM_JAR"
echo "== javac: $JAVAC"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/obj" "$BUILD/dex" "$OUT"

echo "== aapt2 compile"
"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD/res.zip"

echo "== aapt2 link"
"$BT/aapt2" link \
  -o "$BUILD/base.apk" \
  -I "$PLATFORM_JAR" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  -R "$BUILD/res.zip" \
  --java "$BUILD/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  --auto-add-overlay

echo "== javac"
find "$ROOT/app/src/main/java" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -nowarn \
  -bootclasspath "$PLATFORM_JAR" \
  -d "$BUILD/obj" \
  @"$BUILD/sources.txt"

echo "== d8"
find "$BUILD/obj" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --lib "$PLATFORM_JAR" --min-api 26 --release --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "== package"
(cd "$BUILD/dex" && zip -q -j "$BUILD/base.apk" classes.dex)

echo "== zipalign"
"$BT/zipalign" -p -f 4 "$BUILD/base.apk" "$BUILD/aligned.apk"

if [ -n "$KS" ] && [ -f "$KS" ] && [ -n "$KSPASS" ]; then
  echo "== sign with $KS"
  "$BT/apksigner" sign --ks "$KS" --ks-key-alias "$KS_ALIAS" \
    --ks-pass "pass:$KSPASS" --key-pass "pass:$KSPASS_KEY" \
    --out "$OUT/rafiq-$VERSION_NAME.apk" "$BUILD/aligned.apk"
  echo "== verify"
  "$BT/apksigner" verify --print-certs "$OUT/rafiq-$VERSION_NAME.apk" | head -3
  echo "تم: $OUT/rafiq-$VERSION_NAME.apk"
else
  echo "== مفيش مفتاح توقيع (RAFIQ_KEYSTORE / RAFIQ_KS_PASS) — بناء غير موقّع"
  cp "$BUILD/aligned.apk" "$OUT/rafiq-$VERSION_NAME-unsigned.apk"
  echo "ملاحظة: الـAPK ده مش هيتثبت على الموبايل غير بعد ما توقّعه:"
  echo "  apksigner sign --ks <your.jks> --ks-key-alias rafiq --out dist/rafiq-$VERSION_NAME.apk dist/rafiq-$VERSION_NAME-unsigned.apk"
  echo "تم: $OUT/rafiq-$VERSION_NAME-unsigned.apk"
fi

ls -la "$OUT"
