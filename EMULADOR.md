# EMULADOR.md — emulador Android en este entorno (funcionando)

Estado medido el **2026-12-15**. El emulador headless arranca, aparece en `adb` como
`device`, instala el APK de mySched, lo lanza y permite capturar pantalla.

## Cómo usarlo

```bash
# Terminal 1: arranca el emulador headless (se queda en primer plano)
scripts/run-emulator.sh

# Terminal 2: espera a que termine el arranque (~30 s de cold boot) y usa adb
A=/home/Pan/Android/Sdk/platform-tools/adb
for i in $(seq 1 60); do
  [ "$($A -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
  sleep 2
done
$A -s emulator-5554 install -r -t app/build/outputs/apk/debug/app-debug.apk
$A -s emulator-5554 shell am start -W -n io.github.pantor400.mysched/.MainActivity
$A -s emulator-5554 exec-out screencap -p > /tmp/pantalla.png
```

Para matar el emulador: `adb -s emulator-5554 emu kill` (si aún está online) o matar el
proceso `qemu-system-x86_64-headless` **por PID** (no usar `pkill -f`).

## Criterio de éxito (verificado)

```bash
$A devices                                              # emulator-5554   device
$A -s emulator-5554 shell getprop sys.boot_completed    # 1
$A -s emulator-5554 install -r -t app/.../app-debug.apk # Success
$A -s emulator-5554 exec-out screencap -p > /tmp/p.png  # PNG 1080x2400 no vacío
```

## Qué estaba fallando y cómo se resolvió

| Causa | Efecto | Solución |
|---|---|---|
| El script detectaba `WAYLAND_DISPLAY=wayland-1` y elegía modo ventana; el Qt del emulador **no trae plugin Wayland** (sí `xcb`/`offscreen`) | Qt abortaba: «Could not find the Qt platform plugin "wayland"» | Headless por defecto (`QT_QPA_PLATFORM=offscreen -no-window`); `--window` exige X11 real en `DISPLAY` |
| `-gpu swiftshader_indirect` | SIGSEGV al inicializar la escena mesh3d / SwiftShader | `-gpu software` (ANGLE + SwiftShader Vulkan, sobrevive y renderiza) |
| AVD `Medium_Phone_API_37.0` con datos corruptos en `userdata` | Zygote en bucle de SIGKILL, `adbd` nunca arranca → `emulator-5554 offline` indefinido | AVD limpio **`mySched_API_37`** (misma imagen `android-37.0/google_apis_playstore/x86_64`, 3 GB RAM, 4 cores, cámara emulada) |
| `-read-only` | Crea un overlay `.qcow2` en `/tmp/android-Pan` (tmpfs de 1,6 GB); al llenarse el guest falla y queda `offline` | No usar `-read-only`; si quedan `emulator-*.qcow2` huérfanos en `/tmp/android-Pan`, se pueden borrar |

Notas:

- El AVD original `Medium_Phone_API_37.0` **no se borró ni se tocó**; su estado `offline`
  proviene de su userdata. Si se quiere recuperar: arrancarlo con `-wipe-data` (pierde los
  datos internos del AVD).
- `scripts/run-emulator.sh` ahora usa `AVD=mySched_API_37` y `EMU_GPU=software` por defecto,
  y añade `-no-snapshot -no-snapshot-save` (el snapshot `default_boot` es incompatible y
  siempre caía a cold boot).
- En el sandbox Flatpak no hay servidor X accesible (`/tmp/.X11-unix` vacío) y Qt no soporta
  Wayland, así que la ventana gráfica no es posible aquí; la verificación visual se hace con
  `screencap` + lectura de la imagen (y `uiautomator dump` para bounds).
- `adb` y `emulator` no están en `PATH`; usar rutas absolutas del SDK en `/home/Pan/Android/Sdk`.

## Diagnóstico útil

```bash
E=/home/Pan/Android/Sdk/emulator/emulator
# Log del arranque y mensajes del kernel/guest
QT_QPA_PLATFORM=offscreen "$E" -avd mySched_API_37 -no-window -no-audio \
  -no-boot-anim -no-snapshot -no-snapshot-save -gpu software -accel on \
  -show-kernel > /tmp/emu.log 2>&1
grep -a -E 'zygote|adbd|ERROR|FATAL|panic' /tmp/emu.log | tail -40
# Comprobar espacio de /tmp (tmpfs de 1,6 GB)
df -h /tmp
```

## Vista semanal: verificada en pantalla (2026-12-15)

Pruebas en `emulator-5554` (1080x2400, density 2.625, API 37) con los datos de `DemoSeed` más
momentos insertados a mano para forzar solapamientos y un rango largo.

| Comprobación | Resultado |
|---|---|
| Botón de la card en Horarios | ✅ el título termina en x=806, «Vista semanal» ocupa 837-921 y el ⋮ 932-1016: no se solapan |
| Cabecera de días vs columnas | ✅ «Lun» centrado en x≈206 sobre la columna 147-280 |
| Dos momentos solapados | ✅ uno al lado del otro, no apilados |
| Tres solapados (columna de 50 dp) | ⚠️→✅ los carriles salen correctos pero el nombre se partía a **una letra por línea**. Se añadió `MIN_CHARS_PER_LINE` a `WeeklyScheduleView`: el carril estrecho se pinta sin texto y sigue siendo tocable |
| Toque en un recuadro | ✅ abre `MomentDetailSheet` del momento pulsado (con su fila resaltada) y «Editar» lleva a `editMomentFragment` con los datos correctos |
| Scroll | ✅ con rango 10:00-23:00 se desplaza y la última línea de hora cae al final del contenido, sin hueco vacío |
| Horizontal | ✅ cabecera y columnas siguen alineadas; con carriles anchos el texto vuelve a dibujarse |
| Formato de hora | ✅ las etiquetas pasan a 08:00-16:00 con `time_format=24h`; **pero no hay control en Configuración**: `AppPrefs.setTimeFormat` no se llama desde ninguna UI |

Tarea abierta que dejó la prueba: exponer el formato de hora (auto / 12 h / 24 h) en
`fragment_settings.xml`, porque hoy esa preferencia no es alcanzable desde la app.

Nota: **un solo emulator a la vez**. Levantar una segunda instancia mientras la primera corría
dejó `emulator-5556 offline` y el proceso murió.

## Truco para montar escenarios de prueba sin pasar por la UI

No hay `sqlite3` en la imagen, pero el build es `debuggable` y en el sandbox sí hay `python3`:

```bash
A=/home/Pan/Android/Sdk/platform-tools/adb; P=io.github.pantor400.mysched
$A -s emulator-5554 shell am force-stop $P
# 1) sacar la BD (el WAL suele tener todos los datos)
for f in mysched.db mysched.db-wal mysched.db-shm; do
  $A -s emulator-5554 exec-out "run-as $P cat databases/$f" > /tmp/$f 2>/dev/null; done
# 2) editar /tmp/mysched.db con el snippet de abajo
# 3) subir y descartar el WAL viejo
$A -s emulator-5554 push /tmp/mysched.db /data/local/tmp/mysched.db
$A -s emulator-5554 shell "chmod 644 /data/local/tmp/mysched.db; run-as $P sh -c 'cp /data/local/tmp/mysched.db databases/mysched.db; rm -f databases/mysched.db-wal databases/mysched.db-shm'"
```

El paso 2, en un fichero (`build/` está en `.gitignore`, así que no ensucia el repo):

```python
import sqlite3
con = sqlite3.connect("/tmp/mysched.db")
con.execute("PRAGMA journal_mode=delete")      # vuelca el WAL al .db
con.execute(
    "INSERT INTO moments (activityId, dayOfWeek, startMin, endMin, description,"
    " tags, customFields, createdAt, updatedAt) VALUES (?,?,?,?,?,?,?,?,?)",
    (6, 3, 1260, 1350, "escenario de prueba", "", "{}", 0, 0),
)
con.commit(); con.close()
```

Detalles que cuestan descubrir: `run-as` **no** lee `/sdcard` (usar `/data/local/tmp`); hay que
pasarse a `journal_mode=delete` antes de subir el `.db` o el WAL viejo gana; `tags` y
`customFields` son `NOT NULL` (se guardan como `''` y `'{}'`). Lo mismo sirve para
`shared_prefs/settings.xml` (p. ej. `time_format`).
