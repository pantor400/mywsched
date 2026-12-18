# Publicar mySched en Google Play

Guía de una sesión: qué está ya resuelto en el repo, qué hay que hacer en la
consola y qué falta de verdad antes de pulsar «Enviar para revisión».

## 1. Estado del proyecto (lo que ya está hecho)

| Cosa | Valor | Dónde |
| --- | --- | --- |
| `applicationId` / `namespace` | `io.github.pantor400.mysched` | `app/build.gradle.kts` |
| `versionCode` / `versionName` | 1 / 1.0 | `app/build.gradle.kts` |
| `minSdk` / `targetSdk` / `compileSdk` | 26 / 37 / 37 | idem (Play exige ≥ 36 desde 2026-08-31) |
| R8 y shrink de recursos | activados en `release`, con `packageScope` limitado a AndroidX/Kotlin | bloque `optimization` |
| Firma de release | configurada, leída fuera del repo | `signingConfigs` |
| Política de privacidad | texto en `PRIVACY.md`, versión web en `docs/privacidad.html`, enlazada dentro de la app en Configuración → Acerca de | `settings_privacy_url` |
| Permisos declarados | `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` + `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE` que arrastra WorkManager | `AndroidManifest.xml` |

El `identityHash` del esquema de Room no cambia con el renombrado, así que la base
de datos sigue siendo válida; lo que **no** se hereda es el almacenamiento, porque
el paquete viejo `com.example.mysched` y el nuevo son dos apps distintas para el
sistema (ver §6).

## 2. La clave de subida

Play App Signing: Google custodia la clave con la que se firman los APKs que llegan
a los teléfonos. Tú sólo necesitas la **upload key**, que es la que firma el AAB.

- Fichero: `~/.config/mysched-release/upload-keystore.p12` (PKCS12, alias `upload`,
  RSA 4096, caducidad 30 años).
- Contraseña: `~/.config/mysched-release/passphrase`; `keystore.properties` reúne
  ambas para Gradle.
- Huella SHA-256 del certificado:
  `91:3D:8D:78:C4:EF:35:29:EA:F5:B3:36:CD:E0:83:38:25:1C:0F:71:26:90:C5:CA:38:FB:24:72:67:91:AF:A5`

Nada de eso va al repositorio: `.gitignore` excluye `*.jks`, `*.p12`,
`*.keystore`, `keystore.properties` y `secrets.properties`.

**Respaldo obligatorio antes de subir nada:** copiar los tres ficheros de
`~/.config/mysched-release/` a un gestor de contraseñas o a un disco cifrado. Si se
pierde la upload key se regenera otra y se cambia en la consola (soporte →
«Resetear clave de subida»), pero si se pierde la *signing key* de Google y la
cuenta no puede recuperarla, la app se pierde para siempre.

Sin ese `keystore.properties`, `bundleRelease` construye un AAB **sin firmar** y
`signingConfig` queda a `null`. Es intencionado: en cualquier máquina que no sea la
de publicación se puede compilar, pero no se sube por error.

## 3. Generar el AAB

```sh
scripts/release.sh              # bundle + APK de release, verifica firma y huella
```

O a mano:

```sh
JAVA_HOME=/app/extra/jbr ./gradlew --offline bundleRelease assembleRelease
# app/build/outputs/bundle/release/app-release.aab   → es lo que se sube a Play
# app/build/outputs/apk/release/app-release.apk      → sólo para probar en el móvil
```

Play sólo acepta **AAB** en producción. El APK firmado sirve para comprobar que R8
no rompe nada en un móvil real antes de subir el bundle.

Comprobado el 2026-12-17 con el AAB/APK firmado (emulador API 37, `app-release.apk`):
instala, arranca sin `FATAL`, la guía de permisos aparece condicional (notificaciones
y «Alarmas exactas»), y **escribir y leer funciona con R8 activado** — se creó un
horario desde la UI y quedó listado. `DemoSeed` no sembró datos, como toca, porque
sólo corre en debug. Queda pendiente repetirlo en el Redmi físico (HyperOS es otro
comportamiento con las alarmas) y colocar allí los dos widgets.

## 4. Antes de mandar a revisión (bloqueantes)

1. **Iconos y capturas.** El APK lleva su launcher icon (vector + mipmaps), así que
   la compilación no depende de los logos nuevos, pero la ficha sí: icono de
   512×512 PNG, al menos dos capturas de pantalla del móvil y, si se quiere,
   gráfico de características 1024×500. Mientras los logos no estén listos no hay
   ficha completa.
2. **Hospedar la política de privacidad.** Play exige una URL pública, sin login, en
   página web normal (no PDF) **y** un enlace dentro de la app. El texto está en
   `PRIVACY.md` y su versión web lista para subir en `docs/privacidad.html`; la app
   enlaza `https://pantor400.github.io/mywsched/privacidad.html`
   (`@string/settings_privacy_url`). Esa URL **no existe todavía**: hay que activar
   GitHub Pages del repo (Settings → Pages → origen `main`/`master` + carpeta `/docs`).
   Como el repo es privado, Pages pide plan de pago; si no, se sube
   `docs/privacidad.html` a cualquier otro sitio (repo público, Google Sites, una
   página propia) y se cambia la string. Es bloqueante: un enlace roto en la app es
   motivo de rechazo.
3. **Declaración de permisos.** `SCHEDULE_EXACT_ALARM` y sobre todo
   `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` piden justificación en el formulario de
   Play Console. El argumento real es el que está escrito en el manifiesto: avisos
   puntuales de horarios en ROMs que retrasan las alarmas en segundo plano.
4. **Data safety.** Marcar «no se recopila ni se comparte datos», coherente con
   `PRIVACY.md`. Si se activa el respaldo de Android hay que declararlo como
   tratamiento en el dispositivo.
5. **Público objetivo y clasificación de contenido.** App de productividad para
   cualquier edad; incluir menores en el público sin necesidad real añade
   requisitos de la política de familias, mejor excluirlos.
6. **Anuncios:** no. **Compras dentro de la app:** no.
7. **Correo de soporte** en la ficha de Play (el de `PRIVACY.md` vale).

## 5. Qué track usar

Regla que decide el calendario, no la app:

- **Cuentas de desarrollador personales creadas después del 2023-11-13**: para
  llegar a producción hay que pasar una **prueba cerrada de 14 días consecutivos
  con al menos 12 testers** apuntados a la prueba. La prueba interna no cuenta.
- Si la cuenta no está afectada, se puede ir directo a producción.

En la consola: *Crear app* → nombre público **mySched** → el `applicationId` se fija
subiendo el primer AAB (no se puede elegir otro después sin crear una app nueva).
Ruta recomendada si hay duda: subir a **interna** primero, probar en el Redmi, y
abrir la cerrada en paralelo mientras se preparan logos y textos.

## 6. El cambio de paquete, en el móvil de diario

`com.example.mysched` (la que lleva los datos) e `io.github.pantor400.mysched` son
dos apps distintas: conviven, no se heredan datos ni widgets.

Migración limpia:

1. En la app vieja: Configuración → Datos → **Exportar JSON**.
2. Instalar la nueva, importar ese JSON (modo *añadir*).
3. Volver a colocar los dos widgets (los del launcher anterior apuntan a la app
   vieja) y quitar la app vieja cuando ya no haga falta.

## 7. Siguiente versión

- Subir `versionCode` (entero, **siempre mayor** que el publicado) y `versionName`
  (el texto que ve la gente). Regla usada aquí: `versionName` 1.0 → 1.1 → 1.2 para
  hitos, y `versionCode` +1 por release subido.
- Volver a firmar con la misma upload key.
- `git tag` del hito antes de subir, para poder comparar qué había dentro del AAB.
