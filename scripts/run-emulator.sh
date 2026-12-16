#!/usr/bin/env bash
# Levanta el AVD de mySched.
#
# Uso:
#   scripts/run-emulator.sh                 # headless (por defecto en el sandbox del IDE)
#   scripts/run-emulator.sh --window        # con UI (requiere servidor X11 en DISPLAY)
#
# Variables:
#   ANDROID_SDK_ROOT  (default: ~/Android/Sdk)
#   AVD               (default: mySched_API_37)
#   EMU_GPU           (default: software; swiftshader_indirect provoca SIGSEGV aquí)
#   QT_QPA_PLATFORM   (default: offscreen en headless, xcb con --window)
#
# Notas del entorno (medidas en este equipo):
#   - El emulador empaquetado NO trae plugin Qt Wayland (sí xcb/offscreen), así que
#     ver el socket wayland-1 no basta para abrir ventana: Qt abortaría.
#   - Por eso el modo headless es el de por defecto y --window es la excepción.
#   - No usar -read-only: el overlay qcow2 se crea en /tmp (tmpfs de 1,6 GB) y al
#     llenarse el guest deja de arrancar (zygote en bucle, adb offline).
set -euo pipefail

: "${ANDROID_SDK_ROOT:=$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT ANDROID_HOME="$ANDROID_SDK_ROOT"
: "${AVD:=mySched_API_37}"
: "${EMU_GPU:=software}"

EMULATOR="$ANDROID_SDK_ROOT/emulator/emulator"
[ -x "$EMULATOR" ] || { echo "emulator no encontrado en $EMULATOR" >&2; exit 1; }

# Modo headless por defecto; --window sólo si el usuario lo pide y hay X11 real.
MODE=headless
for arg in "$@"; do
  case "$arg" in
    --window)    MODE=window ;;
    --no-window) MODE=headless ;;
  esac
done

EXTRA=(-no-snapshot -no-snapshot-save)
if [ "$MODE" = window ]; then
  if [ -n "${DISPLAY:-}" ] && [ -e "/tmp/.X11-unix/X${DISPLAY#:}" ]; then
    export QT_QPA_PLATFORM="${QT_QPA_PLATFORM:-xcb}"
    echo "[run-emulator] Modo ventana → QT_QPA_PLATFORM=$QT_QPA_PLATFORM"
  else
    echo "[run-emulator] --window requiere X11 en DISPLAY; no hay servidor accesible → headless" >&2
    MODE=headless
  fi
fi

if [ "$MODE" = headless ]; then
  export QT_QPA_PLATFORM="${QT_QPA_PLATFORM:-offscreen}"
  EXTRA+=(-no-window -no-audio)
  echo "[run-emulator] Sin ventana → QT_QPA_PLATFORM=$QT_QPA_PLATFORM -no-window"
fi

# Filtrar --window/--no-window del resto.
ARGS=()
for arg in "$@"; do
  case "$arg" in --window|--no-window) ;; *) ARGS+=("$arg") ;; esac
done

echo "[run-emulator] AVD=$AVD  GPU=$EMU_GPU  extra=${EXTRA[*]:-}"
exec "$EMULATOR" \
  -avd "$AVD" \
  -gpu "$EMU_GPU" \
  -accel on \
  -no-boot-anim \
  "${EXTRA[@]}" \
  "${ARGS[@]}"
