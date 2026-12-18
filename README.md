# mySched

Planificador de horarios personales para Android que funciona **por completo en el
teléfono**: sin cuentas, sin servidor y sin permiso de internet. Organiza tu tiempo en
una jerarquía simple —**horario → actividad → momento**— con etiquetas heredadas,
campos personalizados, avisos puntuales y widgets de pantalla de inicio.

Los datos que introduces (horarios, actividades, momentos, etiquetas, colores y ajustes)
viven en una base de datos local; lo único que sale del dispositivo lo decides tú,
exportando un JSON o compartiendo un horario suelto. La política de privacidad que
describe esto con detalle está en [PRIVACY.md](PRIVACY.md) y enlazada desde
**Configuración → Acerca de** de la propia app.

## Funciones

- **Hoy**: chips de día, lista de momentos del día seleccionada, deslizar en horizontal
  cambia de día, lo ya terminado se atenúa y lo que está en curso se resalta siguiendo
  el reloj.
- **Horarios**: lista de horarios con sus actividades y momentos, edición completa y
  **vista semanal** dibujada a mano con carriles para solapamientos.
- **Etiquetas y campos personalizados** por actividad, con heredencia transitiva a los
  momentos.
- **Avisos**: notificaciones con antelación configurable y alarmas exactas en
  `AlarmManager`; sin exención de optimización de batería, ROMs agresivas como HyperOS
  los retrasan.
- **Widgets**: «Próximos momentos» y «Semana»; al tocarlos abren la app en el día o el
  horario correspondiente.
- **Datos**: exportar/importar JSON (todo o un horario suelto), compartir por el selector
  de Android y respaldo automático del sistema opcional.
- **Tema** claro, oscuro o automático.

## Stack

Kotlin con Views (XML, sin Compose), Room, Navigation Component, Material 3 y
ViewBinding. R8 activado en release.

| | |
|---|---|
| `applicationId` / `namespace` | `io.github.pantor400.mysched` |
| `minSdk` / `targetSdk` / `compileSdk` | 26 / 37 / 37 |
| AGP + KSP | 9.5.3 |
| Versión de la app | 1.0 (versionCode 1) |

Un solo módulo `:app`; las versiones viven en [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## Estructura

```
app/src/main/java/io/github/pantor400/mysched/
├── data/            Room (ScheduleDatabase v1), DAOs, repositorio, prefs, backup JSON
├── notifications/   AlarmManager, receptores, canales y logs de avisos
├── ui/home/         pestaña Hoy + MomentDetailSheet
├── ui/horarios/     listas, edición y vista semanal (weekly/)
├── ui/configuracion/ tema, avisos, datos y «Acerca de»
├── widget/          providers y configure de los dos widgets
└── util/            formato de backup, operaciones de etiquetas
```

## Compilar y verificar

```bash
./gradlew assembleDebug          # APK debug
./gradlew testDebugUnitTest      # 83 pruebas JVM (backup, etiquetas, convertidores, semanal)
./gradlew lintDebug              # 0 errores; 73 avisos preexistentes como línea de base
scripts/test-all.sh              # clean + debug + pruebas JVM + instrumentadas
scripts/install-debug.sh         # espera un dispositivo, instala y lanza la app
scripts/run-emulator.sh          # emulador headless mySched_API_37 (ver EMULADOR.md)
```

Convenciones del repo: todo el texto visible y los comentarios van **en español**;
un cambio no debe subir la cifra de avisos de lint; y [`AGENTS.md`](AGENTS.md)
documenta la arquitectura y las trampas conocidas para quien toque el código.

## Release y firma

El AAB que acepta Google Play se genera con `scripts/release.sh` (`bundleRelease` +
`assembleRelease` + verificación de firma). **La clave de subida no está en el repo**:
`app/build.gradle.kts` la lee de `~/.config/mysched-release/keystore.properties` (o de
`$MYSCHED_KEYSTORE_PROPS`); si el fichero no existe, el release se compila pero sale sin
firmar, que es el comportamiento esperado en cualquier otra máquina. El procedimiento
completo, el checklist de la ficha y los bloqueantes pendientes de Play están en
[`docs/publicacion.md`](docs/publicacion.md).

## Instalar

- **Debug**: `scripts/install-debug.sh` con un dispositivo conectado por adb.
- **Release**: `app/build/outputs/apk/release/app-release.apk` (o el `.aab` para la
  tienda). En HyperOS la instalación por USB muestra un diálogo «Instalar vía USB» que
  se auto-cancela a los ~5 s: hay que pulsar **Instalar** dentro de la cuenta atrás.

## Estado

Preparado para publicar: paquete definitivo, release firmada, política de privacidad
(redactada y enlazada en la app). Pendiente de la ficha de Play: icono y capturas,
hospedar la URL de privacidad y los formularios de la consola. Ruta futura: Google
Calendar u otros servicios externos.