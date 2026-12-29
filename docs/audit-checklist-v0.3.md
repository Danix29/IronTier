# Lista de auditoría de la v0.3.0

Incluye toda la v0.2.0, que no llegó a publicarse, y el [movimiento](movimiento.md) de la v0.3.0.

Para la auditoría externa de eficiencia, batería, memoria y errores. Cifras del 28 de diciembre de 2026.

## Cifras

| Medida | Valor |
|---|---|
| APK release, R8, sin firmar | 3,84 MB (la v0.1.0: 3,49 MB) |
| APK debug | 25,5 MB |
| App web | 1,2 MB de JavaScript, 333 KB comprimido |
| `verifyNetworkHygiene` | Correcto |
| `lintDebug` | 0 errores, 2 avisos: hay versiones más nuevas de Gradle y JUnit |

| Suite | Pruebas | Fallos |
|---|---|---|
| `:domain` | 622 | 0 |
| `:app` (JVM y Robolectric) | 396 | 0 |
| `:web` en la JVM | 16 | 0 |
| `/web` en WebKit | 16 | 0 |
| `/backend` en el runtime de Workers | 145 | 0 |
| **Total** | **1195** | **0** |

```bash
./gradlew testDebugUnitTest :web:jvmTest verifyNetworkHygiene lintDebug assembleDebug assembleRelease
cd web && npm test
cd backend && npm test
```

## Primera pasada

Auditoría externa sobre la v0.1.0 (`6023557`), corregida sobre la v0.2.0. Las correcciones de comportamiento tienen su prueba. La recomposición (BUG-15) no la tiene, y el manifiesto (BUG-16, BUG-18) lo vigilan `verifyNetworkHygiene` y lint.

| ID | Estado |
|---|---|
| BUG-01 | La sala se desconecta con la app en segundo plano |
| BUG-02, BUG-10 | La privacidad de una cuenta recuperada la dice el servidor; un nombre invisible se rechaza |
| BUG-03 | Terminar o descartar una sesión se completa aunque la pantalla se cierre |
| BUG-04, BUG-05, BUG-07, BUG-11 | Cupos de amistades y solicitudes, salas con conexiones rotas, límites por IP y firmas de un solo uso |
| BUG-06, BUG-08, BUG-09 | WebP comprobado por dentro, imágenes liberadas siempre, cámara y lector de QR |
| BUG-12, BUG-13, BUG-14 | Índices de Room (v5), restauración completa, CSV por filas y `ETag` en las fotos |
| BUG-15 | Fotos y cálculo fuera del hilo principal; menos recomposición |
| BUG-16, BUG-18 | Lista cerrada de permisos y componentes; datos excluidos de las copias y traspasos del sistema |
| BUG-17, BUG-19 | Datos dañados que cerraban la app, orden de solicitudes, reloj adelantado y avisos de lint |

Tres decisiones distintas de las propuestas:

- **`@Immutable`** no se añade: el compilador ya infiere estables esas clases. Lo que faltaba era recordar las acciones.
- **CSV:** los datos se leen dentro de la transacción y se escriben fuera. Un archivo en una nube lenta bloquearía la base de datos.
- **Entrar en una sala** admite 60 intentos por minuto e IP, no 10: un gimnasio entero comparte WiFi.

## Segunda pasada

Auditoría externa sobre la v0.2.0 (`7b9e115`), corregida sobre la v0.3.0. Cada corrección de comportamiento tiene una prueba que fallaba antes.

| ID | Estado |
|---|---|
| V2-01, V2-12 | Solo se acepta la escritura canónica de cada firma; un cron borra las caducadas y el límite se mira antes de escribir |
| V2-02 | Ya corregido en la v0.3.0: buscar sustitutos no bloquea el registro de series |
| V2-03, V2-04, V2-05, V2-15 | Actualización: espera tras un fallo, redirecciones y firma comprobadas, resultado recibido aunque la app se hubiera cerrado |
| V2-06, V2-07, V2-13, V2-14 | Afluencia con un aviso al día por persona, fotos ocultas en el acto, salas cerradas al modo invisible y respuesta de GitHub en caché |
| V2-08, V2-17 | Tocar un músculo repintaba todas las gemas (44 piezas en tres toques, ahora ninguna); un solo sombreador y brillo en cada pieza |
| V2-09, V2-20 | La app web reabre el almacén que iOS cierra y guarda por turnos; girar el móvil no cuenta como caída de la sala |
| V2-10, V2-11, V2-18 | Discos exactos, tope de peso, recetas ajustadas ya redondeadas y horas cerradas |
| V2-16 | Instantánea, firma, sonido y lectura del círculo fuera del hilo principal; la limpieza al importar siempre termina |
| V2-19 | Rutinas con un ejercicio repetido, cintura menor que el cuello, pistol e hidratación |
| V2-21 | Cabeceras del Worker, sala, botón de instalar, gema suelta, temporizador, sonido web, semana generada una sola vez y nombre propio de la build de debug |
| R001-R100 | Corregidas las reglas que no hacían lo que decían; las cuatro que quedan como estaban se explican debajo |

Decisiones distintas de las propuestas:

- **Actualización automática activada** (V2-03): es una petición expresa. Se apaga en Ajustes y el README ya dice qué pide la app a la red.
- **Datos móviles** (V2-03): en vez de no descargar, el APK tiene un tope de 10 MB. Una versión ocupa unos 4.
- **Instalador de origen** (V2-15): Android 12 permite actualizar sin preguntar a la app que se actualiza a sí misma, aunque la instalara otra.
- **Fórmula de Epley:** con una repetición se mantiene `1 + reps/30`, para que el salto de una a dos repeticiones sea continuo.
- **R019:** los seis días anteriores más el de hoy ya suman siete.
- **R082, R083:** sin fuerza para la primera dominada o el primer fondo, el jalón y la máquina valen; la regla lo dice así.
- **R084:** la búlgara sigue siendo un ejercicio de mancuernas; en la escalera cuenta el peso corporal.
- **R057:** la primera carga calculada desde una marca de muchas repeticiones se queda corta a propósito.

## Novedades de la v0.3.0

Posteriores a la segunda pasada, así que ninguna auditoría externa las ha visto:

- **Reposo.** La luz, la tiza y la inclinación tienen que pararse solas. Medido en el emulador: 0 fotogramas en 3 s en Cuerpo y en la sesión.
- **Sensor.** Solo encendido con Cuerpo o un duelo a la vista.
- **Celebración de rangos.** Una vez por músculo, al acabar la sesión y nunca al importar una copia (`CelebrateRanks`).
- **Corregido:** una serie registrada mientras se buscaba un sustituto se perdía (`SessionViewModel.findSubstitutes`).

## Migración

Room pasa de la versión 3 a la 4 con una `AutoMigration` que **solo añade**: 8 tablas y 3 columnas nulas en `routine_exercises` y `session_exercises`. Ninguna tabla se borra ni se reescribe. La 5 añade dos índices. Detalle en [datos.md](datos.md#migración-3--4-v020). `MigrationTest` cubre los saltos.

- La copia de seguridad pasa a la versión 2 y sigue leyendo la 1.
- D1: `0002` y `0003` crean una tabla cada una. `0004_nightly.sql` crea dos y rehace `used_signatures`, que solo guarda firmas de los últimos minutos.
- **Falta probar** la actualización de la v0.1.0 firmada a la v0.3.0 en un móvil: exige la clave de firma. Conviene exportar antes una copia.

## Rendimiento

Medido en un Galaxy S23 Ultra a 1440 × 3088 con la build de **debug** de la v0.2.0, antes de añadir el movimiento. La build de debug es más lenta que la de release.

| Medida | Resultado |
|---|---|
| Arranque en frío | 0,64-0,66 s (3 mediciones) |
| Fotogramas del mapa de gemas en 5 s de reposo | 0 |
| Memoria (PSS) en el mapa, recién abierto | 249 MB, 127 de ellos gráficos |
| Memoria durante una sesión | 306 MB, 189 de ellos gráficos |
| Memoria 5 s después de pasar a segundo plano | 197 MB, 81 de ellos gráficos |
| Servicios, alarmas y tareas programadas en segundo plano, sin descanso en curso | 0 |
| Cierres inesperados en `logcat` | 0 |

**Memoria gráfica.** 71 MB son los búferes de pantalla que reserva el sistema a esa resolución. Del resto, la caché de la GPU medía 98 MB y 80 eran liberables: capas de las transiciones entre pantallas. Conviene confirmarlo con la build de release.

**GPU.** Las gemas se dibujan una vez en una capa reutilizada; solo cambia con el tamaño o los rangos. El brillo es un shader AGSL sin entrada de tiempo (Android 13 o posterior) que solo se ejecuta al grabar esa capa; en versiones anteriores lo sustituyen degradados. No hay animaciones infinitas.

**Batería.** GPS de un solo disparo, una alarma por descanso y ningún servicio, `WorkManager`, sondeo ni wake lock. En la web, la pantalla solo se mantiene encendida durante un descanso.

**Red.** Sin modo online solo sale la [búsqueda de versiones](release.md#cómo-se-actualiza-la-app), sin datos del usuario y como mucho cada 12 horas. La afluencia se descarga con la sincronización del círculo; nunca se consulta Basic-Fit. Alimentos y recetas van en el APK.

## Dónde mirar

| Área | Archivos |
|---|---|
| Mapa de gemas | `presentation/body/BodyMap.kt`, `GemPainter.kt` |
| Movimiento | `presentation/motion/`, `presentation/body/RankUpMoment.kt`, `domain/usecase/CelebrateRanks.kt` |
| Entrenador | `domain/coach/`, `RoutineCoach` |
| Afluencia | `domain/gym/TrainingTimeAdvisor.kt`, `CrowdModel`; `data/social/CloudCrowd.kt`; `backend/src/gyms.ts` |
| Migración | `data/local/AppDatabase.kt`, `MigrationTest` |
| Guardado en la web | `web/src/jsUi/…/Saver.kt`, `Storage.kt` |
| Actualización automática | `data/update/`, `presentation/update/`, `backend/src/download.ts` |

## Sin verificar

- En un móvil real con la v0.3.0, la memoria, la inclinación y el descanso sin el cable USB. El mapa, una serie, el aviso con la pantalla apagada y la copia de seguridad sí se han probado.
- iPhone real: instalación, sonido, pantalla encendida y hoja de compartir. Solo se ha probado WebKit en un ordenador.
- En un móvil: leer con otra cámara el QR de descarga y recuperar la cuenta con la clave. Restaurar una copia, la sala en segundo plano y la actualización automática se han probado en un emulador con Android 14.
- La actualización automática con builds firmadas y en One UI.
- Afluencia compartida con varias personas reales.
- Las unidades por máquina, el peso máximo y los saltos de Basic-Fit Calle Hilados son **estimaciones**: el club no las publica.

## Trazabilidad R001-R100

El motivo de cada regla y el nombre exacto de su prueba están en [rutinas-100-mejoras.md](rutinas-100-mejoras.md). `TraceabilityTest` falla si falta una regla, su clase o su prueba.

| ID | Mejora | Motor | Test |
|---|---|---|---|
| R001 | Mesociclos de 6, 5 o 4 semanas según el nivel; la última es de descarga | `Periodizer` | `PeriodizerTest` |
| R002 | El esfuerzo sube dentro del bloque: RIR +1 en la primera semana y −1 en la última de carga | `Periodizer` | `PeriodizerTest` |
| R003 | La semana de descarga reduce las series al 60 % | `Periodizer` | `PeriodizerTest` |
| R004 | La semana de descarga baja el peso un 10 % y añade 2 al RIR | `Periodizer` | `PeriodizerTest` |
| R005 | Ondulación diaria: la segunda vez que se repite un tipo de día sube 3 repeticiones el rango | `Periodizer` | `PeriodizerTest` |
| R006 | Una serie más en el primer básico cada dos semanas de carga | `Periodizer` | `PeriodizerTest` |
| R007 | Los principiantes progresan en línea recta, sin ondulación | `Periodizer` | `PeriodizerTest` |
| R008 | Tras 14 días sin entrenar, la primera semana usa el 60 % de las series | `Periodizer` | `PeriodizerTest` |
| R009 | Con objetivo de fuerza, la última semana de carga baja 1 repetición del rango en básicos | `Periodizer` | `PeriodizerTest` |
| R010 | Un patrón entrenado pesado hace menos de 48 h pasa a rango moderado | `Periodizer` | `PeriodizerTest` |
| R011 | Un mal día (sueño o ánimo) baja el peso un 5 % y añade 1 al RIR | `Autoregulator` | `AutoregulatorTest` |
| R012 | Un gran día permite apurar una repetición más en los accesorios | `Autoregulator` | `AutoregulatorTest` |
| R013 | Si el 1RM estimado cae un 5 % o más, se quita una serie a ese ejercicio | `Autoregulator` | `AutoregulatorTest` |
| R014 | Tres ejercicios en caída a la vez adelantan la descarga | `Autoregulator` | `AutoregulatorTest` |
| R015 | Un músculo fatigado pierde una serie; uno muy fatigado se queda en dos | `Autoregulator` | `AutoregulatorTest` |
| R016 | Si una serie sale 2 RIR más dura de lo previsto, la siguiente baja un 5 % | `Autoregulator` | `AutoregulatorTest` |
| R017 | Si sale 2 RIR más fácil, la siguiente sube al peso siguiente disponible | `Autoregulator` | `AutoregulatorTest` |
| R018 | Si las repeticiones caen más del 25 %, el descanso crece 30 s | `Autoregulator` | `AutoregulatorTest` |
| R019 | Ningún músculo pasa de 20 series semanales contando lo ya hecho; ayudar cuenta media serie | `Autoregulator` | `AutoregulatorTest` |
| R020 | Tres sesiones seguidas al fallo en un básico devuelven 1 al RIR | `Autoregulator` | `AutoregulatorTest` |
| R021 | Las series de tirón igualan al menos a las de empuje en la semana | `BalanceEngine` | `BalanceEngineTest` |
| R022 | Los cuádriceps no superan 1,5 veces a los isquiosurales | `BalanceEngine` | `BalanceEngineTest` |
| R023 | La semana incluye tirón vertical y horizontal si hay material | `BalanceEngine` | `BalanceEngineTest` |
| R024 | Los ejercicios se ordenan por exigencia neural | `BalanceEngine` | `BalanceEngineTest` |
| R025 | Dos ejercicios seguidos no repiten músculo principal si se puede evitar | `BalanceEngine` | `BalanceEngineTest` |
| R026 | A igual músculo, primero el que carga en estiramiento | `BalanceEngine` | `BalanceEngineTest` |
| R027 | Lo unilateral cuenta el doble de tiempo y empieza por el lado débil | `BalanceEngine` | `BalanceEngineTest` |
| R028 | Dos ejercicios que cargan la columna no van seguidos | `BalanceEngine` | `BalanceEngineTest` |
| R029 | El trabajo directo de antebrazo va después de todo tirón o bisagra | `BalanceEngine` | `BalanceEngineTest` |
| R030 | El trabajo directo de abdomen va después de los básicos con carga axial | `BalanceEngine` | `BalanceEngineTest` |
| R031 | Una molestia articular sustituye los ejercicios que más cargan esa articulación | `JointGuard` | `JointGuardTest` |
| R032 | Sin sustituto, baja el peso un 20 % y sube 4 repeticiones el rango; lo que va por tiempo dura un 20 % menos | `JointGuard` | `JointGuardTest` |
| R033 | Con molestia de hombro, el empuje vertical pasa a una máquina o a un empuje horizontal | `JointGuard` | `JointGuardTest` |
| R034 | La extensión de rodilla nunca baja de 12 repeticiones | `JointGuard` | `JointGuardTest` |
| R035 | Con más de 50 años o molestia lumbar, un solo ejercicio con carga axial alta por sesión | `JointGuard` | `JointGuardTest` |
| R036 | Con más de 60 años se evita la maniobra de Valsalva | `JointGuard` | `JointGuardTest` |
| R037 | Con molestia de codo o muñeca, la excéntrica del brazo dura 4 s | `JointGuard` | `JointGuardTest` |
| R038 | Con dos o más empujes en el día, el calentamiento añade trabajo de hombro posterior | `JointGuard` | `JointGuardTest` |
| R039 | El peso no sube más de un 10 % de una sesión a otra, salvo el salto mínimo del material | `JointGuard` | `JointGuardTest` |
| R040 | Si el volumen de 7 días supera 1,5 veces la media de 28, se quita una serie por ejercicio | `JointGuard` | `JointGuardTest` |
| R041 | La sesión se ajusta a los minutos disponibles quitando antes los accesorios | `GymLogistics` | `GymLogisticsTest` |
| R042 | Los básicos conservan siempre al menos dos series | `GymLogistics` | `GymLogisticsTest` |
| R043 | Con poco tiempo, los accesorios antagonistas se hacen en superserie, y la sesión alterna entre los dos | `GymLogistics` | `GymLogisticsTest` |
| R044 | Nunca hay superseries entre dos puestos distintos con cola | `GymLogistics` | `GymLogisticsTest` |
| R045 | A igual exigencia, van juntos los ejercicios de la misma zona | `BalanceEngine` | `GymLogisticsTest` |
| R046 | En hora punta se empieza por el puesto con menos cola | `BalanceEngine` | `GymLogisticsTest` |
| R047 | El modo Hora Punta cambia los puestos saturados por equivalentes con menos cola | `GymLogistics` | `GymLogisticsTest` |
| R048 | Lo que el gimnasio no tiene se sustituye antes de mostrar la rutina | `GymLogistics` | `GymLogisticsTest` |
| R049 | El montaje de cada puesto cuenta en el tiempo | `GymLogistics` | `GymLogisticsTest` |
| R050 | La duración desglosa calentamiento, trabajo efectivo y descanso | `GymLogistics` | `GymLogisticsTest` |
| R051 | Cada peso se redondea al material real, y los botones de la sesión saltan de un peso disponible al siguiente | `LoadMath` | `LoadMathTest` |
| R052 | Se indica qué discos van por lado | `LoadMath` | `LoadMathTest` |
| R053 | Con barra nunca se propone menos que la barra vacía | `LoadMath` | `LoadMathTest` |
| R054 | Todo redondeo es hacia abajo | `LoadMath` | `LoadMathTest` |
| R055 | Si el siguiente salto supera el 10 %, primero se añaden repeticiones | `LoadMath` | `LoadMathTest` |
| R056 | El tren inferior sube dos escalones si no pasan del 10 %, y el superior uno | `ProgressionEngine` | `LoadMathTest` |
| R057 | El peso de trabajo sale del 1RM estimado, las repeticiones y el RIR | `LoadMath` | `LoadMathTest` |
| R058 | Con objetivo de fuerza, la primera serie es la pesada y el resto baja un 10 % | `LoadMath` | `LoadMathTest` |
| R059 | La primera carga sale de tus marcas, con un 10 % de margen | `LoadMath` | `LoadMathTest` |
| R060 | Si pasa de la mancuerna más pesada, se queda en ella y suben las repeticiones | `LoadMath` | `LoadMathTest` |
| R061 | Tres minutos de cardio suave como base | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R062 | Movilidad dinámica solo de los músculos del día | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R063 | Más series de aproximación cuanto más pesado es el trabajo | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R064 | Las repeticiones de aproximación bajan al subir el peso | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R065 | Solo el primer ejercicio de cada patrón lleva la aproximación completa | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R066 | Activación escapular antes de colgarse y de glúteo antes de sentadilla o bisagra | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R067 | Antes de las 9 h, dos minutos más | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R068 | Desde los 40 años, dos minutos más | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R069 | El descanso entre aproximaciones cuenta en la duración | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R070 | Los estiramientos estáticos van al final, nunca antes | `WarmUpDesigner` | `WarmUpDesignerTest` |
| R071 | Propone una sesión mínima, de tres básicos como mucho, si llevas 5 días parado o es un mal día; también se pide a mano | `AdherenceCoach` | `AdherenceCoachTest` |
| R072 | Los ejercicios que ya haces se mantienen durante el bloque | `AdherenceCoach` | `AdherenceCoachTest` |
| R073 | Al terminar un bloque rotan los accesorios, no los básicos | `AdherenceCoach` | `AdherenceCoachTest` |
| R074 | Cuatro sesiones sin mejorar un ejercicio proponen una variante | `AdherenceCoach` | `AdherenceCoachTest` |
| R075 | Se muestra el músculo más cerca del siguiente tier | `AdherenceCoach` | `AdherenceCoachTest` |
| R076 | Cada ejercicio propone superar en una repetición la última marca | `AdherenceCoach` | `AdherenceCoachTest` |
| R077 | En un mal día se empieza por el ejercicio que más has hecho | `BalanceEngine` | `AdherenceCoachTest` |
| R078 | Los músculos que se quedaron sin entrenar pasan delante | `AdherenceCoach` | `AdherenceCoachTest` |
| R079 | La sesión termina con un accesorio | `BalanceEngine` | `AdherenceCoachTest` |
| R080 | Tope de 8 ejercicios y 90 minutos | `GymLogistics` | `AdherenceCoachTest` |
| R081 | La variante de flexión se elige por tu máximo de repeticiones | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R082 | Sin dominadas completas, se proponen asistidas o jalón | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R083 | Los fondos siguen la misma escalera: asistidos, estrictos y lastrados | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R084 | La pierna avanza de zancada a búlgara y a pistol | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R085 | Con tres repeticiones por encima del rango se añade lastre, como mucho un 10 % | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R086 | Con menos de 8 repeticiones de máximo, las series son al 70 % | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R087 | El peso corporal cuenta como carga según la variante | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R088 | La asistencia baja 5 kg cada vez que se completa el rango | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R089 | Desde 90 s de plancha se propone una variante más dura | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R090 | Dominadas y fondos van antes que las máquinas si haces 5 o menos | `CalisthenicsLadder` | `CalisthenicsLadderTest` |
| R091 | El descanso exacto depende de la exigencia neural, el rango y el objetivo | `BiometricAdapter` | `BiometricAdapterTest` |
| R092 | En mujeres el descanso baja un 15 % | `BiometricAdapter` | `BiometricAdapterTest` |
| R093 | Desde los 45 años, un 20 % más de descanso y una serie menos en básicos de 4 o más | `BiometricAdapter` | `BiometricAdapterTest` |
| R094 | Por encima de 1,88 m cada repetición cuenta un 10 % más de tiempo | `BiometricAdapter` | `BiometricAdapterTest` |
| R095 | En recomposición, una serie menos en accesorios y la misma intensidad | `BiometricAdapter` | `BiometricAdapterTest` |
| R096 | Con 30 % de grasa o más, la calistenia empieza un peldaño antes | `BiometricAdapter` | `BiometricAdapterTest` |
| R097 | La fuerza relativa usa la masa magra cuando se conoce | `BodyComposition` | `BiometricAdapterTest` |
| R098 | Cada ejercicio lleva su cadencia según objetivo y perfil de resistencia | `BiometricAdapter` | `BiometricAdapterTest` |
| R099 | Valsalva solo en básicos por encima del 80 % del 1RM; el resto, exhalando | `BiometricAdapter` | `BiometricAdapterTest` |
| R100 | Con menos de 18 años, nunca menos de 6 repeticiones ni de 2 RIR | `BiometricAdapter` | `BiometricAdapterTest` |
