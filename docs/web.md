# App web para iPhone

La misma app, instalable desde Safari y sin tienda: <https://irontier-api.dani-del-nogal.workers.dev/app/>. Funciona sin conexión desde la primera visita. Apple no permite instalar un APK, y publicar una app nativa exige una cuenta de pago.

## Qué comparte con Android

`:web` es un módulo Kotlin Multiplatform. Compila a JavaScript **el mismo código**, no una copia:

| Compartido | Propio de la web |
|---|---|
| `:domain` entero: rangos, las 100 reglas, nutrición y afluencia | Pantallas, con Preact y CSS |
| Los `ViewModel` de `:app` y sus etiquetas | Dibujo de las gemas en Canvas 2D, con la misma geometría |
| `strings.xml` | `Storage`, sobre IndexedDB |
| Formato de la copia de seguridad | Aviso de descanso, con WebAudio |
| Cálculo de la roca, la tiza y la subida de rango | Su dibujo, más ligero: ver [Movimiento](movimiento.md) |

`web/src/core/kotlin/standin` sustituye lo mínimo de Android que usan los `ViewModel`, y `web/src/shim`, lo que falta de `java.time`. `EngineReportTest` ejecuta el mismo escenario en la JVM y en JavaScript y exige un resultado idéntico, byte a byte.

## Qué no tiene

Check-in con foto y GPS, círculo de amigos, salas y editor de ejercicios propios. El descanso solo avisa con la app abierta: iOS no deja programar alarmas a una web, así que la pantalla se mantiene encendida mientras dura.

Para pasar datos entre Android y iPhone, exporta la copia de seguridad en uno e impórtala en el otro.

## Datos

- Todo queda en el dispositivo, en la base IndexedDB `irontier`. No hay ninguna petición con datos.
- **Cada cambio se guarda al momento.** WebKit descarta lo que se escribe mientras la página se cierra, así que no se puede dejar nada para después.
- Si los datos guardados no se entienden, no se tocan: la app ofrece exportarlos o empezar de cero.
- Solo trabaja una pestaña a la vez (Web Locks), para que dos no se pisen.
- **Borrar los datos de Safari borra los de la app.** Es la única copia: exporta de vez en cuando desde Ajustes.

## Batería y datos

- En reposo no hay animaciones, temporizadores ni redibujado; una prueba lo mide.
- La primera visita descarga unos 320 KB de código comprimido y las tipografías. Después, el service worker responde desde la caché y solo comprueba si hay versión nueva. Se actualiza entera o nada.

## Comandos

| Objetivo | Comando |
|---|---|
| Generar la app en `backend/public/app` | `./gradlew :web:bundle` |
| Verla en `http://localhost:8787/app/` | lo anterior y `npm run dev` en `/backend` |
| Comparar el motor con la JVM y probar el almacén | `./gradlew :web:jvmTest` |
| Probarla en WebKit | `./gradlew :web:engineReport` y `npm test` en `/web` |

La primera vez, en `/web`: `npm ci` y `npx playwright install webkit`. `backend/public/app` se genera, no se sube a git; la CI despliega los mismos archivos que ha probado.

## Sin comprobar

Las pruebas usan WebKit en un ordenador con el tamaño de un iPhone, no un iPhone. Queda por confirmar en uno real: la instalación, el sonido con el interruptor de silencio, la pantalla encendida durante el descanso y la hoja de compartir.
