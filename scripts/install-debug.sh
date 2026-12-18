#!/usr/bin/env bash
# Espera a que un dispositivo esté booteado, instala el APK debug y
# lanza MainActivity.
#
# Uso: scripts/install-debug.sh
set -euo pipefail

: "${ANDROID_SDK_ROOT:=$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT ANDROID_HOME="$ANDROID_SDK_ROOT"
ADB="$ANDROID_SDK_ROOT/platform-tools/adb"
[ -x "$ADB" ] || { echo "adb no encontrado en $ADB" >&2; exit 1; }

cd "$(dirname "$0")/.."
PKG="io.github.pantor400.mysched"
ACT="io.github.pantor400.mysched.MainActivity"
APK="app/build/outputs/apk/debug/app-debug.apk"

echo "[install-debug] ./gradlew :app:assembleDebug"
./gradlew :app:assembleDebug

[ -f "$APK" ] || { echo "[install-debug] Falta $APK" >&2; exit 1; }

echo "[install-debug] adb wait-for-device…"
"$ADB" wait-for-device

echo "[install-debug] Esperando sys.boot_completed…"
for i in $(seq 1 60); do
  BC="$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  if [ "$BC" = "1" ]; then
    echo "[install-debug] BOOT_COMPLETED (iter=$i)"
    break
  fi
  sleep 3
done

echo "[install-debug] adb install -r $APK"
"$ADB" install -r "$APK"

echo "[install-debug] am start -n $PKG/$ACT"
"$ADB" shell am force-stop "$PKG" || true
"$ADB" shell am start -n "$PKG/$ACT"

echo "[install-debug] Listo. Verifica con:  $ADB logcat -s mysched"
