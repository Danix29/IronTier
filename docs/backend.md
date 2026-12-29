# Backend

Worker de Cloudflare en [`/backend`](../backend), escrito en TypeScript con Hono. Todo cabe en el plan gratuito. La app funciona igual sin él: solo lo usa quien activa el modo online.

| Pieza | Para qué | Dónde |
|---|---|---|
| Worker + Hono | API HTTP firmada | `src/index.ts`, `accounts.ts`, `sessions.ts`, `rooms.ts` |
| D1 (SQLite) | Perfiles, amistades, Tiers, récords, feed, fantasmas y afluencia | `migrations/` |
| KV | Fotos que se borran solas a las 48 h | `src/photos.ts` |
| Archivos estáticos | Página de descarga y [app web](web.md) | `public/` |
| Durable Object `LiveRoom` | Salas en directo por WebSocket | `src/room.ts` |

## Probar en local

No hacen falta cuenta ni credenciales.

```bash
cd backend
npm ci
npm test          # tipos + Vitest dentro del runtime real de Workers
npm run dev       # http://127.0.0.1:8787, con D1, KV y salas locales
npm run smoke     # recorrido completo contra ese servidor (en otra terminal)
```

Para que la app use el Worker local, añade a `local.properties` y conecta el móvil por USB:

```properties
irontier.apiUrl=http://127.0.0.1:8787
```

```bash
adb reverse tcp:8787 tcp:8787
```

Solo la build de debug acepta HTTP, y solo hacia `127.0.0.1`.

## Autenticación

No hay contraseñas ni proveedores externos. Cada móvil firma todas las peticiones, también la apertura del WebSocket. Desde la v0.4.0, con **Ed25519 y ML-DSA-44** a la vez:

```
X-Auth-Alg: ed25519+mldsa44
Authorization: IronTier <id>.<milisegundos>.<firma base64url>

mensaje = "irontier-v2\ned25519+mldsa44\n" + método + "\n" + ruta y query + "\n" + milisegundos + "\n" + hex(SHA-256(cuerpo))
firma   = Ed25519(mensaje) || ML-DSA-44(mensaje, contexto = "irontier-v2")
clave   = clave Ed25519 || clave ML-DSA-44
id      = base64url(SHA-256(clave))[0..22]
```

Las apps anteriores no envían `X-Auth-Alg`. Firman solo con Ed25519 un mensaje que empieza por `irontier-v1\n` y sigue con el método. El servidor las acepta mientras la cuenta no haya cambiado de clave. Por qué es híbrida, sus tamaños y cómo se migra: [social.md](social.md#identidad).

- El identificador sale de la clave, así que nadie puede registrar el de otra persona. Registrar otra vez la misma clave devuelve la misma cuenta: así funciona la recuperación.
- Una cuenta que viene de la primera versión conserva su id, que salía de la clave antigua. La nueva está en `hybrid_keys` y `users.public_key` queda vacía.
- El servidor solo guarda la clave pública. Una copia robada de D1 no permite suplantar a nadie.
- Se rechazan firmas con más de 2 minutos de desfase (`clock_skew`). La respuesta lleva la hora del servidor y la app se corrige sola.
- Cada firma de escritura vale **una vez**: `used_signatures` la recuerda mientras seguiría siendo válida y una copia recibe `replayed`. En v1 solo se acepta su escritura canónica: en base64url, 16 textos distintos darían la misma firma. En v2 se recuerda un resumen de la petición firmada, 43 caracteres en vez de 3.312, porque ML-DSA da una firma distinta cada vez.

## API

Los errores son `{"error": "<código>"}`. Las lecturas de JSON llevan `ETag` y responden `304` sin cuerpo si nada ha cambiado.

| Ruta | Qué hace |
|---|---|
| `POST /v1/users` | Registra la clave pública y asigna el código `IRON-XXXX`. Si ya existía, devuelve la cuenta con su privacidad. Con `previous` cambia la clave de una cuenta v1; sin `name` no crea ninguna |
| `PUT /v1/me` | Cambia el nombre y los ajustes de privacidad |
| `PUT /v1/me/summary` | Sincroniza Tiers, volumen semanal, racha y récords |
| `DELETE /v1/me` | Borra la cuenta y todo lo que compartió |
| `GET /v1/friends` | Amigos con su resumen y solicitudes pendientes |
| `POST /v1/friends` | Pide amistad con un código |
| `POST /v1/friends/:id/accept`, `DELETE /v1/friends/:id` | Acepta, rechaza o elimina |
| `POST /v1/sessions`, `DELETE /v1/sessions/:id` | Publica o borra una sesión |
| `GET /v1/feed?before=` | Sesiones propias y de amigos, solo texto, de 30 en 30 |
| `GET /v1/users/:id/sessions/:id/ghost` | Sesión serie a serie para el modo fantasma |
| `PUT /v1/sessions/:id/photo`, `GET /v1/users/:id/sessions/:id/photo` | Sube o descarga la foto, solo bajo demanda |
| `GET /v1/gyms/:id/occupancy`, `POST` | Afluencia media por hora, o un aviso nuevo |
| `GET /android` | Lleva al APK de la última release de GitHub. Sin firma. Si aún no hay, vuelve a la página y lo dice |
| `GET /android/version` | Lleva a `irontier.json`, con el que la app decide si se actualiza. Sin firma |
| `GET /android/signature` | Lleva a `irontier.json.sig`, la firma ML-DSA-65 de ese archivo |
| `POST /v1/rooms`, `GET /v1/rooms/:code/socket` | Crea una sala o entra en ella |

## Salas en directo

El servidor pone siempre el remitente (`u`) a partir de la firma, diga lo que diga el mensaje.

| Mensaje | Contenido |
|---|---|
| `{t:"here", m:[[id, nombre]]}` | Quién está dentro, al entrar |
| `{t:"join", u, n}`, `{t:"left", u}` | Entradas y salidas |
| `{t:"set", u, ex, w, r, rir, pr}` | Serie terminada; `pr` avisa de un récord |
| `{t:"rest", u, s}` | Pulso de descanso |

La sala usa la **WebSocket Hibernation API**: entre mensajes se descarga de memoria sin cortar las conexiones, y los `ping` se responden sin despertarla. Admite 8 personas y 30 mensajes por minuto y persona. Se borra 10 minutos después de quedar vacía, o a las 6 horas, lo que llegue antes. Una conexión rota no impide que el mensaje llegue al resto.

## Privacidad en el servidor

La app ya no envía lo que está oculto, y el Worker lo comprueba otra vez antes de guardar:

- **Peso corporal y ubicación:** se descartan si están ocultos. Al volver a ocultar la ubicación se borran también las guardadas.
- **Fotos:** solo WebP de 80 KB como máximo, con una única imagen, comprobando sus cabeceras, y sin metadatos. Se rechazan si no has activado compartirlas. Al desactivarlo dejan de verse en el acto, aunque KV tarde en borrarlas.
- **Modo invisible:** no acepta sesiones nuevas, ni crear salas o entrar en ellas, y tus amigos dejan de ver las anteriores.
- **Afluencia:** la firma demuestra que avisa una cuenta real, pero no se guarda cuál. Cuenta un aviso al día por persona, solo para la hora actual del club (una más o una menos), y se suma por la noche: quien consultara sin parar no vería entrar a nadie. Una hora solo se publica desde 3 avisos. Para no contar dos veces a nadie se guarda un resumen con una sal que cambia cada noche.
- **Quién lee:** cada consulta comprueba la amistad en SQL. A un extraño se le responde `404`, sin revelar si algo existe.

Las marcas las calcula el móvil. El servidor valida rangos, pero no puede demostrar que alguien levantó de verdad ese peso.

## Límites y coste

Sin tarjeta ni plan de pago, pasarse de una cuota hace fallar peticiones hasta medianoche UTC; nunca genera un cobro.

- Por minuto: 120 peticiones por IP, 60 por usuario y 10 en registro, códigos de amigo, salas y fotos. Cloudflare aplica estos límites de forma aproximada y en cada centro de datos por separado.
- Las acciones que crear cuentas podría multiplicar se limitan además por IP: 10 por minuto para códigos de amigo, crear salas, fotos y avisos de afluencia, y 60 para entrar en una, porque un gimnasio comparte WiFi.
- **CPU:** el plan gratuito da 10 ms por petición. Con la firma híbrida, una lectura usa entre 1 y 3 ms y un registro, hasta 7. [Mediciones](social.md#lo-que-cuesta).
- Por usuario: 50 amistades y, aparte, 50 solicitudes recibidas, las últimas 60 sesiones y 10 fotos activas, una por sesión.
- Cada noche, a las 4:00 UTC, un **cron** borra las firmas caducadas y suma los avisos de afluencia del día.
- `GET /android` pregunta a GitHub como mucho cada 5 minutos por instancia. Si GitHub no contesta, vale la última respuesta.
- Un test ejecuta `EXPLAIN QUERY PLAN` sobre todas las consultas y falla si alguna recorre una tabla entera.

## Despliegue

Cada push a `main` que cambie `/backend` o el código que compila la app web pasa los tests, aplica las migraciones, despliega y, 90 segundos después, ejecuta el smoke test. La espera es porque en el primer minuto parte de la red aún responde con la versión anterior. Usa dos secretos de GitHub: `CLOUDFLARE_ACCOUNT_ID` y `CLOUDFLARE_API_TOKEN`, este con los permisos *Workers Scripts: Edit*, *D1: Edit* y *Workers KV Storage: Edit* y nada más. Sin el token, el flujo avisa y no despliega. Para lanzarlo a mano: `gh workflow run backend-ci.yml`. Desde el ordenador, con sesión de Wrangler:

```bash
npm run deploy
npm run smoke -- https://<worker>.workers.dev
```

El smoke test crea dos cuentas, una v1 que migra y otra v2, usa todos los servicios y las borra al terminar.
