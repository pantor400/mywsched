#!/usr/bin/env bash
# Levanta el AVD de mySched.
#
# Uso:
#   scripts/run-emulator.sh                 # headless por defecto en CI/ssh
#   scripts/run-emulator.sh --window        # con UI (requiere DISPLAY/Wayland)
#
# Variables:
#   ANDROID_SDK_ROOT  (default: ~/Android/Sdk)
#   AVD               (default: Medium_Phone_API_37.0)
#   EMU_GPU           (default: swiftshader_indirect  → sin Vulkan, evita SIGSEGV
#                                    con lavapipe en Fedora + Flatpak sin GPU)
#   QT_QPA_PLATFORM   (default: offscreen si no hay DISPLAY/WAYLAND)
set -euo pipefail

: "${ANDROID_SDK_ROOT:=$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT ANDROID_HOME="$ANDROID_SDK_ROOT"
: "${AVD:=Medium_Phone_API_37.0}"
: "${EMU_GPU:=swiftshader_indirect}"

EMULATOR="$ANDROID_SDK_ROOT/emulator/emulator"
[ -x "$EMULATOR" ] || { echo "emulator no encontrado en $EMULATOR" >&2; exit 1; }

# Detección robusta del display gráfico.
HAS_DISPLAY=0
if [ -n "${DISPLAY:-}" ] && [ -e "/tmp/.X11-unix/X${DISPLAY#:}" ]; then HAS_DISPLAY=1; fi
if [ -n "${WAYLAND_DISPLAY:-}" ] && [ -e "${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/$WAYLAND_DISPLAY" ]; then HAS_DISPLAY=1; fi

EXTRA=()
if [ "$HAS_DISPLAY" -eq 0 ]; then
  export QT_QPA_PLATFORM="${QT_QPA_PLATFORM:-offscreen}"
  EXTRA+=(-no-window)
  echo "[run-emulator] Sin display gráfico accesible → QT_QPA_PLATFORM=$QT_QPA_PLATFORM -no-window"
fi

# Permite al usuario forzar modo ventana con --window o headless con --no-window.
for arg in "$@"; do
  case "$arg" in
    --window)    # eliminar -no-window de EXTRA
      EXTRA=("${EXTRA[@]/-no-window/}")
      unset QT_QPA_PLATFORM
      ;;
    --no-window) EXTRA+=(-no-window); export QT_QPA_PLATFORM="${QT_QPA_PLATFORM:-offscreen}" ;;
  esac
done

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
