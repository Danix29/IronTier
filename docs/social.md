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

- `Identity` es un par Ed25519 creado en el móvil. Cada petición va firmada; no hay contraseñas ni correo.
- Android no ofrece Ed25519 en el Keystore en todas las versiones admitidas. Por eso la semilla se guarda cifrada con una clave AES-GCM que sí vive en el Keystore y no puede salir de él.
- La **clave de recuperación** es esa semilla en base32 con suma de comprobación. Quien la tenga es el usuario: la pantalla que la muestra bloquea las capturas. Al recuperar la cuenta manda la privacidad que guarda el servidor.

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
