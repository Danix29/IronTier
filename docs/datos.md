# Capa de datos

Todo vive en el almacenamiento privado de la app, sin copia en la nube. El modo online, si se activa, solo publica lo que describe [social.md](social.md).

## Dónde se guarda cada cosa

| Dato | Almacén |
|---|---|
| Ejercicios, movilidad, rutinas, sesiones, series, check-ins, marcas, gimnasios, alimentos y diario | Room, `irontier.db` |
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

## Migración 3 → 4 (v0.2.0)

Solo **añade**: ninguna tabla existente se borra ni se reescribe, así que una base de la v0.1.0 conserva todo.

| Cambio | Contenido |
|---|---|
| `baseline_marks` (nueva) | Una marca por ejercicio: variante, peso, repeticiones o segundos y fecha. No son series: no cuentan para fatiga, volumen ni duelos |
| `gym_profiles` (nueva) | Gimnasios propios y los de serie que hayas cambiado, cada uno en un JSON con puestos, pesos, horario y afluencia: siempre se lee y se escribe entero. Los de serie sin cambios viven en el código, así que corregirlos no exige otra migración |
| `occupancy_reports` (nueva) | Avisos de Vacío, Normal o Lleno por gimnasio |
| `foods` (nueva) | Alimentos de serie y propios, por 100 g, con un nombre sin acentos indexado para buscar |
| `food_entries`, `water_entries` (nuevas) | Diario por día. Cada registro guarda sus nutrientes, así que editar un alimento no cambia el pasado |
| `meals`, `meal_items` (nuevas) | Comidas favoritas |
| `routine_exercises`, `session_exercises` | Columnas nuevas `weight_kg`, `tempo` y `superset`, nulas en lo que ya existía |

Tras crear las tablas, la migración llama a `CatalogSeeder.seed(db)`, que precarga los alimentos. La composición corporal, el gimnasio en uso y los controles del entrenador van en DataStore: una clave ausente se lee como «sin dato».

La **copia de seguridad** pasa a la versión 2. Las copias 1 se siguen importando: los campos nuevos tienen valor por defecto.

## Migración 4 → 5 (v0.2.0)

Solo añade dos índices: `performed_sets(exercise_id, completed_at)`, para el historial de cada ejercicio, y `workout_sessions(ended_at, started_at)`, para la sesión activa y el historial. Es una `AutoMigration`.

## Copia de seguridad

Un único archivo JSON con `format`, `version` y todos los datos del usuario, sin el catálogo, las fotos, los ajustes ni la identidad online, que tiene su propia clave de recuperación. Los ajustes son del móvil y sobreviven a una importación.

- **Importar reemplaza** todos los datos, borra las fotos que quedan sin check-in, sale de la sala y vuelve a enviar el resumen. Antes se valida el archivo entero, incluidas las referencias entre registros. Si algo falla, no se modifica nada.
- **Versiones:** un archivo de una versión futura se rechaza con `UnsupportedVersion`. `backup-v1.json` y `backup-v2.json` (tests) fijan los formatos y deben poder leerse siempre.
- **Límite:** 64 MB, para no agotar la memoria si se elige otro archivo por error.
- **Privacidad:** el archivo no va cifrado e incluye perfil, ubicación del gimnasio y coordenadas de los check-ins.

## CSV

Hay dos, solo como salida: no se pueden importar. `SetCsv` escribe una fila por serie y `DiaryCsv` una por alimento o vaso de agua. Siguen RFC 4180, con coma como separador, punto decimal y fechas UTC. Se escriben fila a fila, sin montar el archivo en memoria. Los textos que empiezan por `=`, `+`, `-` o `@`, también tras espacios, se neutralizan para que una hoja de cálculo no los ejecute como fórmulas.
