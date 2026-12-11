#!/usr/bin/env bash
# اختبار طبقة الموديل ومخطط الأدوات على JVM (مش محتاج موبايل).
# محتاج JDK 17 + android.jar + org.json jar.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JH="${JAVA_HOME:-/tmp/jdk-17.0.21.1+2}"
SDK="${ANDROID_SDK:-/tmp/sdk}"
ANDROID_JAR="${PLATFORM_JAR:-$SDK/android-36/android.jar}"
JSON_JAR="${JSON_JAR:-/tmp/json-20240303.jar}"

[ -f "$JSON_JAR" ] || curl -sS -o "$JSON_JAR" https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar

cd "$ROOT"
mkdir -p build/test
"$JH/bin/javac" -encoding UTF-8 -nowarn \
  -cp "$JSON_JAR:$ANDROID_JAR:build/obj" \
  -d build/test test/jvm/SmokeTest.java
"$JH/bin/java" -cp "build/test:$JSON_JAR:$ANDROID_JAR:build/obj" SmokeTest
