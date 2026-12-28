# Capa de datos

Todo vive en el almacenamiento privado de la app, sin copia en la nube. El modo online, si se activa, solo publica lo que describe [social.md](social.md).

## Dónde se guarda cada cosa

| Dato | Almacén |
|---|---|
| Ejercicios, movilidad, rutinas, sesiones, series y check-ins | Room, `irontier.db` |
| Perfil biométrico, gimnasio habitual, ajustes y descanso en curso | DataStore Preferences, `user.preferences_pb` |
| Fotos de check-in | WebP en `files/checkins/`. Room solo guarda el nombre |
| Copia de amigos, feed, reto y fantasma; sesiones por enviar | Room, `social_cache` y `social_outbox` |
| Identidad online (cifrada con el Keystore) y privacidad | DataStore Preferences |

## Reglas

- **Catálogo:** `CatalogSeeder` lo escribe al crear la base de datos. Es idempotente y no usa `INSERT OR REPLACE`, porque reemplazar un ejercicio lo borra antes y arrastraría las rutinas que lo usan.
- **Ejercicios de serie:** son de solo lectura. Solo se editan y borran los propios.
- **Borrar un ejercicio propio** lo quita de las rutinas y conserva las series hechas. Por eso `performed_sets.exercise_id` no tiene clave foránea.
- **Sesión activa:** solo puede haber una. `startSession` devuelve la que ya esté abierta.
- **Plan de la sesión:** al empezar se copia en `session_exercises`, así que editar o borrar la rutina no altera la sesión en curso.
- **Borrar un check-in** borra su foto y conserva la sesión.
- **Edad:** se guarda la fecha de nacimiento y la edad se calcula en cada uso.
- **Preferencias dañadas:** se leen como ausentes y la app vuelve a pedirlas.

## Cambiar el esquema

1. Sube `version` en `AppDatabase` y escribe la `Migration`. Nunca uses migración destructiva: es la única copia de los datos.
2. Compila para generar `app/schemas/…/<versión>.json` y súbelo a git. No edites los esquemas ya publicados.
3. Añade un test que migre desde la versión anterior.

Si solo cambia el catálogo, también hace falta una versión nueva, con una migración que llame a `CatalogSeeder.seed(db)`.

## Copia de seguridad

Un único archivo JSON con `format`, `version` y todos los datos del usuario, sin el catálogo, las fotos, los ajustes ni la identidad online, que tiene su propia clave de recuperación. Los ajustes son del móvil y sobreviven a una importación.

- **Importar reemplaza** todos los datos. Antes se valida el archivo entero, incluidas las referencias entre registros. Si algo falla, no se modifica nada.
- **Versiones:** un archivo de una versión futura se rechaza con `UnsupportedVersion`. `backup-v1.json` (tests) fija el formato 1 y debe poder leerse siempre.
- **Límite:** 64 MB, para no agotar la memoria si se elige otro archivo por error.
- **Privacidad:** el archivo no va cifrado e incluye perfil, ubicación del gimnasio y coordenadas de los check-ins.

## CSV

`SetCsv` exporta una fila por serie, solo como salida: no se puede importar. Sigue RFC 4180, con coma como separador, punto decimal y fechas UTC. Los textos que empiezan por `=`, `+`, `-` o `@` se neutralizan para que una hoja de cálculo no los ejecute como fórmulas.
