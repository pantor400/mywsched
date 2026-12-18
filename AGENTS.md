# mySched — guía para agentes

Planificador de horarios Android (horarios → actividades → momentos, con etiquetas
heredadas y campos personalizados). Kotlin + Views (XML, sin Compose) + Room +
Navigation + Material 3. Un solo módulo `:app`.

Todo el texto visible y los comentarios del código están **en español**. Mantenerlo así.

## Construir y verificar

```bash
./gradlew assembleDebug                 # APK debug → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest             # tests JVM (BackupManager, TagOps, RoomConverters, WeeklyScheduleModel)
./gradlew lintDebug                     # informe en app/build/reports/lint-results-debug.{txt,html}
./gradlew assembleAndroidTest           # tests instrumentados (MergeBackupTest)
scripts/test-all.sh                     # clean + assembleDebug + tests JVM + assembleAndroidTest
scripts/install-debug.sh                # espera dispositivo, instala y lanza MainActivity
scripts/run-emulator.sh                 # AVD mySched_API_37 headless (ver EMULADOR.md)
./gradlew bundleRelease                 # AAB para Google Play → app/build/outputs/bundle/release/
scripts/release.sh                      # bundleRelease + assembleRelease y verifica la firma
```

Estado de referencia: **0 errores de lint, ~73 warnings** preexistentes (sobre todo
`SetTextI18n` y `UnusedResources`). Un cambio no debe subir esa cifra.

Antes de dar por terminado un cambio de UI: compilar, instalar en el móvil y **medir**,
no suponer (ver "Comprobación en dispositivo").

## Configuración del build

- `namespace`/`applicationId` = `io.github.pantor400.mysched`; AGP 9.5.3, KSP, `compileSdk 37`,
  `minSdk 26`, `targetSdk 37`, JVM target 11. El paquete era `com.example.mysched`
  hasta el 2026-12-17: para Play no se puede publicar con `com.example`.
- **La firma de release no está en el repo.** `app/build.gradle.kts` lee
  `~/.config/mysched-release/keystore.properties` (o `$MYSCHED_KEYSTORE_PROPS`); si no
  existe, `release` se compila sin firmar. Todo lo relacionado (`*.jks`, `*.p12`,
  `keystore.properties`) está en `.gitignore`. Procedimiento completo en
  `docs/publicacion.md`.
- Activados `viewBinding` y `buildConfig`. No hay DataBinding ni Compose.
- Versiones centralizadas en `gradle/libs.versions.toml`; no fijar versiones en el `.kts`.
- `gradle.properties` activa configuration cache y build cache; `kotlin.code.style=official`.

## Arquitectura

Flujo: `MainActivity` (un `NavHostFragment` + `BottomNavigationView` de 3 pestañas:
Hoy / Horarios / Configuración) → `nav_graph.xml`.

- **Hoy** (`ui/home`): chips de día en `HorizontalScrollView`, `RecyclerView` de momentos
  del día y `MomentDetailSheet` (bottom sheet) al tocar una tarjeta. `HomeViewModel` es
  `activityViewModels` para que el sheet comparta los datos. Deslizar en horizontal sobre
  la lista mueve de día (`DaySwipeListener`, sin dar la vuelta a la semana), y `HomeClock`
  atenúa lo ya terminado y orla lo que está en curso en el día de hoy.
- **Horarios** (`ui/horarios`): `ScheduleListFragment` → `ActivityListFragment` →
  `MomentListFragment`, más `EditScheduleFragment` / `EditActivityFragment` /
  `EditMomentFragment` y `ui/horarios/weekly` (vista semanal dibujada a mano en
  `WeeklyScheduleView`, con la lógica pura y testeable en `WeeklyScheduleModel`).
- **Configuración** (`ui/configuracion/SettingsFragment`): tema, avisos, exportar/
  importar/borrar datos y el bloque **Acerca de** con el enlace a la política de
  privacidad (obligatorio para publicar; la URL vive en `@string/settings_privacy_url`).
- Capa de datos (`data`): `ScheduleDatabase` (Room, **versión 1**, `exportSchema` a
  `app/schemas/`, `fallbackToDestructiveMigration(false)`) → DAOs → `ScheduleRepository`
  como única puerta desde los ViewModels. Entidades: `Schedule` (`schedules`),
  `ScheduledActivity` (`scheduled_activities`), `Moment` (`moments`); `tags` es
  `List<String>` y `customFields` un `Map<String,String>` vía `RoomConverters`.
- Utilidades (`util`): `BackupManager` (JSON), `ScheduleShare` (intent de compartir),
  `JsonDocuments`, `TagOps` (renombrar/eliminar en cascada), `TimeFormat`.
- `MySchedApp` sostiene el repositorio; `DemoSeed.seedIfEmpty` sólo se ejecuta en debug
  (`BuildConfig.DEBUG`) y nunca pisa datos existentes.

### Jerarquía y herencia

`Schedule` → `ScheduledActivity` → `Moment`. Las etiquetas son **transitivas**: un momento
muestra las suyas más las de su actividad y las del horario. Un elemento nuevo necesita un
padre ya elegido; por eso los menús `+` de pantallas sin contexto muestran el aviso
`R.string.pick_parent_first` ("Primero elige dónde debe ir") en lugar de abrir el editor.

### Backup / compartir

- `BackupManager.VERSION = 1`. El formato v1 es **idéntico** para un volcado completo y para
  un solo horario: `exportSchedule` emite el mismo esquema con una entrada en `schedules`.
- Recibir un JSON (`ACTION_SEND`, `application/json`) **añade** con ids nuevos
  (`importMerge`); reemplazar todo queda tras un diálogo de confirmación (`importReplace`).
  El `intent-filter` está en el manifest y se gestiona en `MainActivity.handleIncomingShare`.
- "Compartir" escribe en `cacheDir/shared` y entrega un `content://` por
  `FileProvider` (`${applicationId}.fileprovider`, `res/xml/file_paths.xml`). Nunca `file://`.

## Comprobación en dispositivo

El shell del agente vive dentro del sandbox Flatpak de Android Studio: `adb` **no** está en
el `PATH`. Usar la ruta absoluta:

```bash
A=/home/Pan/Android/Sdk/platform-tools/adb
$A devices
$A shell uiautomator dump /sdcard/x.xml && $A shell cat /sdcard/x.xml   # bounds exactos en px
$A exec-out screencap -p > /tmp/pantalla.png                            # luego leer la imagen
$A shell input tap X Y ; $A shell input swipe X1 Y1 X2 Y2 DUR
$A shell "settings put system accelerometer_rotation 0; settings put system user_rotation 1"  # forzar horizontal
$A shell "run-as io.github.pantor400.mysched tar -c -C databases mysched.db mysched.db-wal" > /tmp/db.tar  # inspeccionar la BD
```

Dispositivo de prueba: Redmi físico 720×1640 px, densidad 2.0 (360×820 dp; horizontal
820×360 dp). Cosas ya observadas:

- HyperOS **revierte** `user_rotation` solo y a veces cancela instalaciones
  (`INSTALL_FAILED_USER_RESTRICTED`): reintentar `adb install` en primer plano suele funcionar.
- `uiautomator dump` solo vuelca la ventana activa y devuelve clases genéricas
  (`NestedScrollView` aparece como `android.widget.ScrollView`).
- **Emulador sí sirve como plan B sin móvil** (verificado 2026-12-15): `scripts/run-emulator.sh`
  arranca headless (`QT_QPA_PLATFORM=offscreen -no-window`) con `-gpu software` el AVD
  `mySched_API_37`; `adb devices` lo ve como `emulator-5554 device` y `boot_completed=1` en
  ~30 s. No usar `-read-only` (el overlay qcow2 llena el tmpfs de `/tmp` y el guest deja de
  arrancar) ni `-gpu swiftshader_indirect` (SIGSEGV). El AVD `Medium_Phone_API_37.0` tiene
  datos corruptos (zygote en bucle, `offline`); no se tocó.
- Es el móvil en uso del usuario: no borrar sus datos ni sus archivos de prueba sin pedirlo.

## Convenciones de UI

- **Alturas de card fijas y contenidas** (no acercarse a media pantalla):
  `item_home_moment` 188dp, `item_activity` 180dp, `item_moment` 136dp. Dentro de la card,
  el cuerpo usa `wrap_content` (nunca `layout_weight="1"` con `0dp`, que despega las chips
  del texto) y `chipSpacingVertical="2dp"`.
- **`MomentDetailSheet`**: altura **fija** (vertical 45% de la pantalla, horizontal 72%),
  lista interior `androidx.core.widget.NestedScrollView` y `behavior.isDraggable = false`,
  de modo que solo los momentos se desplazan y la tarjeta no se cierra arrastrando.
- **Menús de card**: usar `View.showCardMenu(...)` (`ui/common/CardMenu.kt`), un
  `PopupWindow` propio que se ancla **sobre** el botón ⋮. No volver a `PopupMenu`: no permite
  elegir la dirección y se recorta en horizontal.
- **Los menús XML son compartidos**: `menu_add.xml` se infla en 4 pantallas y
  `menu_item_longpress.xml` en 2. Una acción exclusiva de una pantalla necesita su propio
  menú (`menu_schedule_longpress.xml`, `menu_schedule_list_add.xml`, `menu_moment_longpress.xml`).
- **Adaptación horizontal solo con recursos**, no con `layout-land`: `values-land/dimens.xml`
  (`toolbar_height` 44dp) y `values-land/styles.xml` (bottom-nav compacto). `Theme.MySched`
  → `Base.Theme.MySched` → `Theme.Material3.DayNight.NoActionBar`, con variante en `values-night/`.
- `minSdk = 24`: el proyecto ya usa `android:paddingHorizontal`/`paddingVertical` de forma
  generalizada (se ignoran en API < 26, Android 7 no recibe ese padding); mantener la misma
  convención salvo que se decida lo contrario.

## Estilo de código

- Kotlin `official`; comentarios en español explicando el **porqué** (las decisiones de
  medición y las trampas de librería se documentan en el sitio del cambio).
- ~120 columnas; funciones privadas pequeñas por pantalla (`showAddMenu`, `showLongMenu`,
  `showDeleteDialog`…).
- Los `when` de ids de menú devuelven `true` si consumaron la acción y `false` en `else`.
- Strings siempre en `res/values/strings.xml` con placeholders `%1$s`; nada de concatenar
  texto para `setText` (lint `SetTextI18n`).
- Binding por vista (`FragmentXxxBinding`), sin `findViewById`.

## Git

- Rama `master` = lo estable; el trabajo nuevo va a **`dev`** y sólo se empuja/mergea cuando
  el usuario lo pide. Remoto `origin` = `git@github.com:pantor400/mywsched.git` por SSH con la
  deploy key de `git config core.sshCommand` (sin passphrase; las credenciales del host no
  funcionan dentro del sandbox).
- Mensajes de commit en español, imperativos y describiendo el cambio de comportamiento
  (p. ej. «El sheet de detalle no se arrastra: la lista de momentos recupera el gesto»).
- **No commitear ni empujar sin que el usuario lo pida.** Al hacerlo, dejar el árbol limpio y
  `master` sincronizado con `origin/master` (0 ahead / 0 behind).
- Etiquetas de referencia existentes: `v1.0`, `estable-2026-12-15`.

## Trampas conocidas (no volver a caer)

- `android.widget.ScrollView` no implementa `NestedScrollingChild`, así que
  `BottomSheetBehavior` no lo reconoce y la hoja roba el gesto a la lista → usar
  `NestedScrollView`.
- `behavior.isHideable = false` rompe el botón Atrás del `BottomSheetDialog` (enlaza
  hideable a `cancelable` y `handleBackInvoked` cae en `STATE_COLLAPSED`). Para impedir
  arrastrar, usar `isDraggable = false`.
- `PopupWindow.setClipToScreen` es `@hide` (no compila): la posición se calcula a mano
  contra `getLocationInWindow()` y los insets del root.
- Antes de prometer una API de librería, verificarla contra el artefacto resuelto
  (`~/.gradle/caches/modules-2/.../*.aar` → `classes.jar` → `javap`), no de memoria.
- `BottomNavigationView` Material3 fija `android:minHeight` a 80dp: para encogerlo hay que
  anularlo en el estilo propio de `values-land`.
- `pkill -f <patrón>` puede matar el propio shell si el patrón coincide con la línea de
  comando; matar por PID explícito.
- `MaterialTimePicker` **y rotación** (corregido 2026-12-17 en `EditMomentFragment`): el
  `FragmentManager` recrea el diálogo, pero el `addOnPositiveButtonClickListener` vivía en la
  instancia descartada, así que aceptar no escribía nada. La solución es darle una etiqueta
  por campo (`time_picker_start` / `time_picker_end`), reenganchar el listener en `onStart`
  tras `childFragmentManager.executePendingTransactions()` y guardar día y horas en
  `savedInstanceState`; además la recarga del momento desde Room tiene que condicionarse a
  `savedInstanceState == null`, o revierte lo que el usuario ya había tocado.
- **Conocido y NO corregido (decisión del usuario, 2026-12-17)**: los `AlertDialog` de texto
  de `EditMomentFragment` (etiqueta y campo personalizado) se cierran al girar y lo escrito se
  pierde; son diálogos anónimos sin fragmento ni estado, y las etiquetas/campos de la sesión
  se recargan desde la base de datos. Arreglarlo exige convertirlos a `DialogFragment`.
