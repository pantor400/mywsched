#!/usr/bin/env bash
# Prueba completa: build limpio + APK debug + tests JVM + APK instrumentado.
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew clean :app:assembleDebug :app:testDebugUnitTest :app:assembleAndroidTest
echo
echo "APK debug:         app/build/outputs/apk/debug/app-debug.apk"
echo "APK androidTest:   app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
echo "Reporte tests JVM: app/build/reports/tests/testDebugUnitTest/index.html"
