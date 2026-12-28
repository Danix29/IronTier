# Interfaz

Compose y Material 3, sin XML. Pensada para una pantalla alta (384 x 823 dp) y una sola mano.

## Reglas de diseño

- **El color es un dato.** Todo es blanco tiza sobre `#000000`; solo tienen color los rangos, la recuperación y quién gana un duelo (`theme/Color.kt`). El rojo de error se reserva para borrar y para los fallos.
- **Superficies:** `#0D0D0D` y `#161616` con borde de 1 dp. Sin sombras. Detrás hay roca con el color de tu rango, casi toda en negro puro: ver [Movimiento](movimiento.md).
- **Lo que se toca, abajo.** `IronScreen` separa el contenido, que se desplaza, de las acciones, fijas junto al pulgar. Cada pantalla tiene como máximo un `MainButton`.
- **Objetivos táctiles** de 48 dp o más.
- **Tipografía:** Big Shoulders para títulos y cifras; Instrument Sans para el resto.

## Navegación

```mermaid
flowchart LR
    A[Primer arranque: perfil] --> C[Cuerpo]
    C --- E[Entrenar] --- O[Círculo] --- N[Nutrición] --- S[Ajustes]
    E -->|Empezar| K[Check-in] -->|verificado| T[Sesión]
    E --> R[Editor de rutina]
    S --> P[Perfil]
    S --> X[Mis ejercicios]
    S --> H[Check-ins]
    S --> V[Modo online y privacidad]
    O --> D[Duelo con un amigo]
    O --> F[Añadir amigo]
    O --> L[Sala en directo]
    T --> L
```

Con una sesión abierta, una franja sobre las pestañas devuelve a ella.

## Mapa anatómico

`BodyPaths` contiene media figura en rutas SVG sobre un lienzo de 200 x 460; `BodyFigure` la refleja y resuelve qué músculo hay bajo el dedo, con 14 dp de tolerancia. Para retocar un músculo basta con cambiar su ruta. `BodyFigureTest` comprueba que todos se pueden tocar.

Cada músculo es una **gema tallada** del material de su rango. Las facetas se calculan una vez por tamaño y se dibujan en una capa que se reutiliza: tocar un músculo no vuelve a dibujarlas y, en reposo, no se dibuja ningún fotograma. No hay destellos en bucle: el brillo solo cambia cuando se mueve la luz.

## Compartir la app

Ajustes muestra un QR y un enlace fijo a la página de descarga del Worker, que ofrece el APK en Android y la [app web](web.md) en iPhone. El QR se genera en el móvil, sin red.

## Check-in

1. La foto sale de CameraX a memoria. No hay acceso a la galería.
2. A la vez se comprime a WebP y se pide **una** lectura con `getCurrentLocation()`.
3. `StartWorkout` verifica la ubicación al mostrar el resultado y otra vez al empezar. Hasta entonces no se guarda nada.

## Aviso de descanso

`AlarmRestTimer` programa una sola alarma por descanso, sin servicio ni wake lock. La cuenta atrás solo se dibuja con la pantalla visible.

| Permiso de alarmas exactas | Comportamiento |
|---|---|
| Concedido | `setAlarmClock()`: exacto también en Doze |
| Denegado | Alarma exacta mientras la app sigue en memoria y otra inexacta de respaldo, que puede llegar tarde |

La sesión y Ajustes ofrecen conceder el permiso cuando falta. La vibración usa el canal de alarma, para notarse en silencio; el sonido respeta el modo silencio.
