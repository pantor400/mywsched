# Política de privacidad de mySched

**Última actualización:** 2026-12-17

mySched es una agenda de horarios personales que funciona **por completo en tu
teléfono**. Esta política describe qué trata la app; no es un formulario legal
genérico, es lo que el código hace.

## Datos que se recogen

**Ninguno.** mySched no tiene cuentas de usuario, no inicia sesión, no envía
información a un servidor y no incluye analítica ni publicidad. La app no declara
el permiso de internet: no puede enviar tus datos aunque quisiera.

## Datos que se guardan

Todo lo que introduces —horarios, actividades, momentos, etiquetas, campos
personalizados, descripciones, colores y los ajustes de avisos— se guarda en una
base de datos local dentro de la app (`/data/data/io.github.pantor400.mysched`).

Esa información es tuya y permanece en el dispositivo.

## Copias de seguridad y migración

Hay tres caminos por los que tus datos pueden salir del teléfono, y los tres los
decides tú:

1. **Exportar JSON** (pestaña Configuración → Datos): la app escribe un archivo
   que tú guardas donde quieras y que puedes compartir con quien quieras. mySched
   no lo envía a ningún sitio.
2. **Copia de seguridad de Android**: la app admite el respaldo automático del
   sistema (Google One / transferencia a un dispositivo nuevo). Si desactivas el
   respaldo de esta app en los ajustes de Android, tus horarios no salen del
   teléfono.
3. **Compartir un horario**: al usar «Compartir horario» desde la app se genera
   un archivo JSON y se abre el selector de apps de Android; sólo lo recibe la
   aplicación que elijas.

## Avisos y alarmas

Los recordatorios se programan en el *AlarmManager* del propio dispositivo. No
hay servidores de notificaciones push. Para que los avisos suenen a la hora
exacta la app necesita permisos de notificaciones, alarmas programadas y, si lo
concedes, no ser optimizada por el ahorro de batería; ninguno de ellos expone
tus datos.

## Menores

mySched no recopila datos de nadie, por lo que no recoge datos de menores. La app
no tiene contenido inapropiado ni comunicaciones entre usuarios.

## Eliminar tus datos

Basta con borrar los horarios desde Configuración → Datos → **Borrar todos los
datos**, o desinstalar la app: el sistema elimina su almacenamiento. Si activaste
el respaldo de Android, borra también la copia del servicio de Google One desde
los ajustes de respaldo del dispositivo.

## Cambios en esta política

Si la app cambia de comportamiento respecto a los datos, se actualizará este
texto y su fecha, y el enlace quedará publicado en la misma dirección.

## Contacto

Cualquier duda: **antorhurtado@gmail.com**.
