# Modo online en la app

Apagado por defecto. Sin cuenta, la única petición de la app es [buscar versiones nuevas](release.md#cómo-se-actualiza-la-app). El servidor está en [backend.md](backend.md).

## Cuándo usa la red

| Momento | Qué hace |
|---|---|
| Abrir Círculo, o su botón Sincronizar | Envía lo pendiente y descarga amigos y feed. Al abrir, como mucho una vez por minuto |
| Terminar una sesión | La pone en `social_outbox` e intenta enviarla. Si no hay conexión, sale con la siguiente sincronización |
| Ver foto, usar de fantasma, gestionar amigos | Una petición cada vez |
| Decir cómo está el gimnasio en el check-in | Un aviso anónimo de afluencia, sin reintentos. No sale en modo invisible |
| Estar en una sala, con la app a la vista | Un único WebSocket. En segundo plano se cierra, sin pings ni reintentos |

No hay trabajo periódico ni sondeos. Las respuestas llevan `ETag`: si nada cambió, el servidor contesta 304 sin cuerpo.

## Orden de envío

`SocialSender` envía de uno en uno y siempre así:

1. Nombre y privacidad, si cambiaron. Si falla, no se envía nada más, así que ningún dato sale con una privacidad antigua.
2. Sesiones pendientes.
3. Resumen: puntuaciones, series de la semana, racha y récords.

En modo invisible solo sale el paso 1. Lo entrenado en ese modo no se publica al desactivarlo.

## Identidad

Cada petición va firmada; no hay contraseñas ni correo. Desde la v0.4.0 la firma es **híbrida**: Ed25519 y ML-DSA-44 (FIPS 204) sobre el mismo mensaje. Un ordenador cuántico podría romper Ed25519; ML-DSA es más reciente y se ha estudiado menos. Con las dos, hay que romper ambas.

| | v1, hasta la v0.3 | v2, desde la v0.4.0 |
|---|---|---|
| Algoritmos | Ed25519 | Ed25519 **y** ML-DSA-44 |
| Clave pública | 32 B | 32 + 1.312 B, 1.792 caracteres |
| Firma | 64 B, 86 caracteres | 64 + 2.420 B, 3.312 caracteres |
| Cabecera `Authorization` | 132 caracteres | 3.358 caracteres |
| Cabecera `X-Auth-Alg` | No la lleva | `ed25519+mldsa44` |

El formato exacto está en [backend.md](backend.md#autenticación).

### Una sola semilla

Todo sale de una **raíz** aleatoria de 32 bytes:

```
semilla Ed25519   = HKDF-SHA256(raíz, salt = "irontier-identity-v2", info = "ed25519",   32 B)
semilla ML-DSA-44 = HKDF-SHA256(raíz, salt = "irontier-identity-v2", info = "ml-dsa-44", 32 B)
```

- **La clave de recuperación no cambia.** Es la raíz en base32 con suma de comprobación, 56 símbolos en las dos versiones, porque FIPS 204 genera el par de claves a partir de una semilla de 32 bytes. La clave privada desarrollada, de 2.560 bytes, no se guarda nunca.
- **La clave que ya esté apuntada sigue valiendo.** La raíz de una cuenta v1 es la misma semilla que usaba directamente con Ed25519. Romper esa clave da su escalar, que sale de SHA-512, y no la raíz. Por eso no compromete las claves v2.
- **Cada `info` da una semilla independiente:** conocer una no dice nada de la otra.
- La raíz se guarda cifrada con una clave AES-GCM que vive en el Android Keystore y no puede salir de él. Ella no puede vivir ahí, porque el Keystore no deja exportar sus claves y no habría recuperación. La pantalla que la muestra bloquea las capturas. Al recuperar la cuenta manda la privacidad que guarda el servidor.

### Paso de v1 a v2

1. Al sincronizar, y solo con el modo online activo, `SocialSender` registra la clave v2 y adjunta su clave v1 con una firma sobre la nueva: `"irontier-upgrade\n" + clave v2`.
2. El servidor cambia la clave en una sola operación. El id, el código, los amigos y la privacidad no cambian.
3. Si la respuesta se pierde, repetir la petición da el mismo resultado. Si no hay conexión, la clave v1 sigue valiendo hasta la próxima vez.

Esta petición va sin nombre, y así el servidor solo puede encontrar una cuenta, nunca crearla: no resucita la que se borró desde otro móvil.

### Sin vuelta atrás

- El servidor exige **las dos** firmas. Si falla una, responde `401`.
- Al migrar se borra la clave v1 del servidor. Una firma v1 de esa cuenta recibe `identity_upgraded`, también al registrarse.
- El algoritmo forma parte del mensaje firmado y ML-DSA usa además el contexto `irontier-v2`. Quitar la cabecera o media firma no convierte una petición v2 en una v1.
- Un algoritmo desconocido recibe `unsupported_algorithm`. Añadir otro es una entrada más en `SCHEMES`, en el servidor, y otra implementación de `Identity`, en la app.

### Lo que cuesta

Medido en producción el 30 de diciembre de 2026 con `GET /v1/friends`, 28 peticiones de cada tipo. El plan gratuito da 10 ms de CPU por petición:

| | Mediana | p95 | Máximo |
|---|---|---|---|
| CPU con v1 | 1 ms | 2 ms | 2 ms |
| CPU con v2 | 2 ms | 3 ms | 3 ms |
| Ida y vuelta con v1 | 89 ms | 106 ms | |
| Ida y vuelta con v2 | 92 ms | 111 ms | |

ML-DSA se verifica con el WebCrypto nativo de Workers (`webcrypto_modern_algorithms`). La primera versión usaba `@noble/post-quantum`, en JavaScript: llegó a 15 ms en esa misma ruta, y a 20 ms en un nodo recién arrancado. Se conserva de respaldo, porque Cloudflare avisa de que su API puede cambiar. Si un día entra en juego, algunas peticiones podrían pasar del límite.

### Límites

- **Dos móviles con la misma cuenta:** cuando uno migra, el que tenga una app anterior a la v0.4.0 pierde el modo online hasta actualizarse.
- **Recuperar en una app antigua** la clave de una cuenta nacida en v2 no la encuentra: crea otra vacía.
- Una cuenta que no se actualiza sigue protegida solo por Ed25519.
- Esto protege la identidad. El cifrado de la conexión depende de TLS, entre el móvil y Cloudflare.

`backend/test/vectors/identity-v2.json` contiene la misma petición firmada por la app y por el cliente de pruebas del servidor. Cada lado verifica la firma del otro.

## Privacidad

| Ajuste | Por defecto | Efecto |
|---|---|---|
| Ocultar peso corporal exacto | Sí | No se envía, y las puntuaciones se redondean para que no se pueda deducir |
| Ocultar coordenadas GPS | Sí | Solo se envía que el check-in está verificado |
| Compartir fotos de check-in | No | Copia WebP sin metadatos, de 600 px y 60 KB como máximo, que se borra a las 48 h |
| Modo invisible | No | No se envía nada y el servidor deja de mostrar el perfil |

## Mecánicas

- **Duelo:** compara lo que cada uno publica, así que los dos ven el mismo resultado. Verde donde ganas, ámbar a menos de 10 puntos, rojo el resto.
- **Fantasma:** se descarga una vez y se guarda. Durante la sesión no hace falta conexión.
- **Coronas:** fuerza relativa al peso y al sexo, nunca kilos.
- **Racha:** semanas que cumplen los días objetivo con check-in verificado.
- **Reto semanal:** el músculo más atrasado del grupo. Cada móvil lo calcula con su propio círculo y lo fija hasta el lunes, así que dos amigos con círculos distintos pueden tener retos distintos.
- **Sala:** `OkHttpLiveRooms` reintenta si se corta la conexión. Al dejar la app en segundo plano se desconecta y, al volver, se reconecta.

Las marcas se calculan en el móvil: el servidor valida los límites, pero no puede demostrar que sean ciertas. Es un juego entre amigos, no una clasificación oficial.
