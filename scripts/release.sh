#!/usr/bin/env bash
# Construye el AAB de release (lo que acepta Google Play), comprueba que va firmado
# con la upload key y deja a la vista el fichero y su huella.
#
# Uso: scripts/release.sh
set -euo pipefail

: "${ANDROID_SDK_ROOT:=$HOME/Android/Sdk}"
: "${JAVA_HOME:=/app/extra/jbr}"
export ANDROID_SDK_ROOT ANDROID_HOME
cd "$(dirname "$0")/.."

PROPS="${MYSCHED_KEYSTORE_PROPS:-$HOME/.config/mysched-release/keystore.properties}"
AAB="app/build/outputs/bundle/release/app-release.aab"
APK="app/build/outputs/apk/release/app-release.apk"

if [ -f "$PROPS" ]; then
  echo "[release] firmando con $PROPS"
else
  echo "[release] AVISO: no existe $PROPS → el AAB sale SIN FIRMAR y Play lo rechaza." >&2
  echo "[release] (así cualquier máquina puede compilar sin tener la clave; ver docs/publicacion.md)" >&2
fi

./gradlew bundleRelease assembleRelease

[ -f "$AAB" ] || { echo "[release] Falta $AAB" >&2; exit 1; }

BT="$(ls -d "$ANDROID_SDK_ROOT"/build-tools/*/ 2>/dev/null | sort -V | tail -1)"
[ -n "$BT" ] || { echo "[release] Sin build-tools: no se puede verificar la firma" >&2; exit 1; }
export PATH="$JAVA_HOME/bin:$PATH"

echo "[release] --- contenido del APK de release ---"
"$BT/aapt2" dump badging "$APK" 2>/dev/null \
  | grep -E "^package:|^targetSdkVersion:|^application-label:" || true

echo "[release] --- firma ---"
"$BT/apksigner" verify --print-certs "$APK" 2>/dev/null \
  | grep -E "Verifies|Signer #1 certificate (DN|SHA-256 digest)" || echo "[release] SIN FIRMAR" >&2

echo "[release] --- artefacto a subir ---"
ls -l "$AAB"
sha256sum "$AAB"
echo "[release] Subir ESE .aab en Play Console → Pruebas → (track elegido) → Crear nueva versión."
