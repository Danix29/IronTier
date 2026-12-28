# Las 100 mejoras del motor de rutinas

Cada regla es **automática y determinista**: mismas entradas, misma rutina. Viven en `domain/coach`, un motor por bloque, y `RoutineCoach` las encadena. A la vista solo quedan cuatro controles: cómo estás hoy, molestias, minutos disponibles y Hora Punta.

Los umbrales sin fuente citada son **decisiones propias**, coherentes con la práctica habitual pero no normas publicadas. Es orientación para personas sanas, no consejo médico.

## Cómo se aplican

```mermaid
flowchart LR
  P[Plan semanal] --> A[Perfil y periodización]
  A --> S[Material, molestias y hora punta]
  S --> C[Calistenia]
  C --> F[Fatiga y estado de hoy]
  F --> L[Peso real y discos]
  L --> O[Orden y equilibrio]
  O --> T[Tiempo y superseries]
  T --> W[Calentamiento]
  W --> D[Rutina detallada]
```

Una rutina **escrita por ti** no cambia de ejercicios, series ni repeticiones: solo recibe peso, discos, cadencia, tiempos y técnica.

## Fuentes

- Carga de las flexiones por variante: Ebben et al. (2011), *Kinetic analysis of several variations of push-ups*. Diamante y arquero son estimación propia.
- Grasa corporal por perímetros: Hodgdon y Beckett (1984), método de la Marina de EE. UU.
- 1RM: fórmula de Epley. Metabolismo basal con masa magra: Katch-McArdle.

## Trazabilidad

`TraceabilityTest` lee estas tablas y falla si falta una regla, su clase o su test.

### Periodización y ondulación

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R001 | Mesociclos de 6, 5 o 4 semanas según el nivel; la última es de descarga | Cuanto más avanzado, más carga absoluta y antes aparece la fatiga acumulada | `Periodizer` | `PeriodizerTest` · R001 the block lasts longer for beginners and always ends with a deload |
| R002 | El esfuerzo sube dentro del bloque: RIR +1 en la primera semana y −1 en la última de carga | Acerca al fallo solo cuando el bloque ya ha dado su adaptación | `Periodizer` | `PeriodizerTest` · R002 effort rises along the block |
| R003 | La semana de descarga reduce las series al 60 % | Disipa fatiga y mantiene el patrón de movimiento | `Periodizer` | `PeriodizerTest` · R003 the deload keeps sixty percent of the sets |
| R004 | La semana de descarga baja el peso un 10 % y añade 2 al RIR | Descarga también articular, no solo de volumen | `Periodizer` | `PeriodizerTest` · R004 the deload also takes weight off and leaves more in reserve |
| R005 | Ondulación diaria: la segunda vez que se repite un tipo de día sube 3 repeticiones el rango | Reparte el estrés pesado y el metabólico en la semana | `Periodizer` | `PeriodizerTest` · R005 the second time a kind of day repeats it moves to higher repetitions |
| R006 | Una serie más en el primer básico cada dos semanas de carga | Sobrecarga de volumen gradual, con techo | `Periodizer` | `PeriodizerTest` · R006 the first compound gains one set every two weeks of load |
| R007 | Los principiantes progresan en línea recta, sin ondulación | Aprenden el gesto repitiéndolo igual | `Periodizer` | `PeriodizerTest` · R007 beginners do not undulate |
| R008 | Tras 14 días sin entrenar, la primera semana usa el 60 % de las series | Evita agujetas incapacitantes y sobrecarga del tejido | `Periodizer` | `PeriodizerTest` · R008 after two weeks away the first one uses sixty percent of the sets |
| R009 | Con objetivo de fuerza, la última semana de carga baja 1 repetición del rango en básicos | Intensificación antes de descargar | `Periodizer` | `PeriodizerTest` · R009 with a strength goal the last loading week lowers the repetitions of the compounds |
| R010 | Un patrón entrenado pesado hace menos de 48 h pasa a rango moderado | Da tiempo a recuperar el sistema nervioso y el tejido conectivo | `Periodizer` | `PeriodizerTest` · R010 a pattern trained heavy in the last two days becomes moderate |

### Autorregulación y fatiga

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R011 | Un mal día (sueño o ánimo) baja el peso un 5 % y añade 1 al RIR | Mantiene la sesión sin cavar más fatiga | `Autoregulator` | `AutoregulatorTest` · R011 a bad day takes five percent off and leaves one more in reserve |
| R012 | Un gran día permite apurar una repetición más en los accesorios | Aprovecha la disponibilidad donde el riesgo es menor | `Autoregulator` | `AutoregulatorTest` · R012 a great day only pushes the isolation work |
| R013 | Si el 1RM estimado cae un 5 % o más, se quita una serie a ese ejercicio | La caída de rendimiento es la señal más directa de fatiga | `Autoregulator` | `AutoregulatorTest` · R013 a five percent drop in strength removes one set |
| R014 | Tres ejercicios en caída a la vez adelantan la descarga | Distingue un mal día de una fatiga general | `Autoregulator` | `AutoregulatorTest` · R014 three exercises declining at once bring the deload forward |
| R015 | Un músculo fatigado pierde una serie; uno muy fatigado se queda en dos | Usa el mismo modelo de recuperación que el mapa | `Autoregulator` | `AutoregulatorTest` · R015 a fatigued muscle loses a set and an exhausted one keeps two |
| R016 | Si una serie sale 2 RIR más dura de lo previsto, la siguiente baja un 5 % | Corrige dentro de la sesión, no la semana que viene | `Autoregulator` | `AutoregulatorTest` · R016 a set two repetitions harder than planned lowers the next one |
| R017 | Si sale 2 RIR más fácil, la siguiente sube al peso siguiente disponible | Evita series que no estimulan | `Autoregulator` | `AutoregulatorTest` · R017 a set two repetitions easier than planned raises the next one |
| R018 | Si las repeticiones caen más del 25 %, el descanso crece 30 s | Recupera el rendimiento sin bajar el peso | `Autoregulator` | `AutoregulatorTest` · R018 losing a quarter of the repetitions adds thirty seconds of rest |
| R019 | Ningún músculo pasa de 20 series semanales contando lo ya hecho; ayudar cuenta media serie | Más allá, el rendimiento extra es dudoso y la fatiga no | `Autoregulator` | `AutoregulatorTest` · R019 no muscle goes over twenty sets in a week counting what is already done |
| R020 | Tres sesiones seguidas al fallo en un básico devuelven 1 al RIR | Frena el hábito de llegar siempre al límite | `Autoregulator` | `AutoregulatorTest` · R020 three sessions to failure in a compound give one back to the reserve |

### Biomecánica y proporciones

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R021 | Las series de tirón igualan al menos a las de empuje en la semana | Equilibrio del hombro | `BalanceEngine` | `BalanceEngineTest` · R021 pulling catches up with pushing |
| R022 | Los cuádriceps no superan 1,5 veces a los isquiosurales | Equilibrio de la rodilla | `BalanceEngine` | `BalanceEngineTest` · R022 quadriceps never exceed one and a half times the hamstrings |
| R023 | La semana incluye tirón vertical y horizontal si hay material | Cubre dorsal y espalda media | `BalanceEngine` | `BalanceEngineTest` · R023 a week with two horizontal pulls swaps one for a vertical pull |
| R024 | Los ejercicios se ordenan por exigencia neural | Lo que pide técnica y fuerza va fresco | `BalanceEngine` | `BalanceEngineTest` · R024 the most demanding exercises go first |
| R025 | Dos ejercicios seguidos no repiten músculo principal si se puede evitar | Alterna antagonistas y conserva el rendimiento | `BalanceEngine` | `BalanceEngineTest` · R025 two exercises for the same muscle are kept apart |
| R026 | A igual músculo, primero el que carga en estiramiento | La tensión en longitudes largas es la más productiva | `BalanceEngine` | `BalanceEngineTest` · R026 for one muscle the stretched exercise goes first |
| R027 | Lo unilateral cuenta el doble de tiempo y empieza por el lado débil | Corrige asimetrías y da una duración real | `BalanceEngine` | `BalanceEngineTest` · R027 one-sided work says so and takes twice the time |
| R028 | Dos ejercicios que cargan la columna no van seguidos | Descansa la zona lumbar entre ambos | `BalanceEngine` | `BalanceEngineTest` · R028 two exercises that load the spine are not consecutive |
| R029 | El trabajo directo de antebrazo va después de todo tirón o bisagra | El agarre no debe limitar la espalda | `BalanceEngine` | `BalanceEngineTest` · R029 direct grip work waits for every pull |
| R030 | El trabajo directo de abdomen va después de los básicos con carga axial | El tronco debe estar fresco para estabilizar | `BalanceEngine` | `BalanceEngineTest` · R030 direct trunk work waits for the axial lifts |

### Prevención y fisioterapia

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R031 | Una molestia articular sustituye los ejercicios que más cargan esa articulación | Cambia el estímulo mecánico sin abandonar el músculo | `JointGuard` | `JointGuardTest` · R031 a sore joint replaces what loads it most |
| R032 | Sin sustituto, baja el peso un 20 % y sube 4 repeticiones el rango; lo que va por tiempo dura un 20 % menos | Mantiene el estímulo con menos carga absoluta | `JointGuard` | `JointGuardTest` · R032 without a substitute it gets lighter and longer |
| R033 | Con molestia de hombro, el empuje vertical pasa a una máquina o a un empuje horizontal | Evita el rango más comprometido | `JointGuard` | `JointGuardTest` · R033 with a sore shoulder the overhead press changes to a friendlier push |
| R034 | La extensión de rodilla nunca baja de 12 repeticiones | Limita la fuerza de cizalla con cargas altas | `JointGuard` | `JointGuardTest` · R034 the knee extension never goes under twelve repetitions |
| R035 | Con más de 50 años o molestia lumbar, un solo ejercicio con carga axial alta por sesión | Reduce compresión acumulada | `JointGuard` | `JointGuardTest` · R035 over fifty or with a sore back only one heavy spinal exercise stays |
| R036 | Con más de 60 años se evita la maniobra de Valsalva | Limita el pico de presión arterial | `JointGuard` | `JointGuardTest` · R036 over sixty nobody holds their breath |
| R037 | Con molestia de codo o muñeca, la excéntrica del brazo dura 4 s | Carga lenta, mejor tolerada por el tendón | `JointGuard` | `JointGuardTest` · R037 a sore elbow slows the lowering of arm work |
| R038 | Con dos o más empujes en el día, el calentamiento añade trabajo de hombro posterior | Prepara el manguito y la escápula | `JointGuard` | `JointGuardTest` · R038 two pushes add rear shoulder work to the warm-up |
| R039 | El peso no sube más de un 10 % de una sesión a otra, salvo el salto mínimo del material | El tejido conectivo se adapta más despacio que el músculo | `JointGuard` | `JointGuardTest` · R039 weight never rises more than ten percent at once |
| R040 | Si el volumen de 7 días supera 1,5 veces la media de 28, se quita una serie por ejercicio | Evita picos bruscos de carga | `JointGuard` | `JointGuardTest` · R040 a sudden rise in volume removes one set per exercise |

### Logística de gimnasio y tiempo

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R041 | La sesión se ajusta a los minutos disponibles quitando antes los accesorios | Lo último que se pierde es lo que más rinde | `GymLogistics` | `GymLogisticsTest` · R041 a short session drops accessories before compounds |
| R042 | Los básicos conservan siempre al menos dos series | Dosis mínima que mantiene la fuerza | `GymLogistics` | `GymLogisticsTest` · R042 compounds always keep two sets |
| R043 | Con poco tiempo, los accesorios antagonistas se hacen en superserie, y la sesión alterna entre los dos | Ahorra descanso sin perder rendimiento apreciable | `GymLogistics` | `GymLogisticsTest` · R043 opposed accessories become a superset |
| R044 | Nunca hay superseries entre dos puestos distintos con cola | En hora punta se pierde el puesto | `GymLogistics` | `GymLogisticsTest` · R044 with queues there is no superset across two stations |
| R045 | A igual exigencia, van juntos los ejercicios de la misma zona | Menos paseos | `BalanceEngine` | `GymLogisticsTest` · R045 exercises of the same zone go together when they demand the same |
| R046 | En hora punta se empieza por el puesto con menos cola | Los puestos disputados se cogen cuando se liberan | `BalanceEngine` | `GymLogisticsTest` · R046 at rush hour the day starts where there is no queue |
| R047 | El modo Hora Punta cambia los puestos saturados por equivalentes con menos cola | Mismo patrón, menos espera | `GymLogistics` | `GymLogisticsTest` · R047 rush hour mode swaps saturated stations for calmer equivalents |
| R048 | Lo que el gimnasio no tiene se sustituye antes de mostrar la rutina | La rutina siempre se puede hacer | `GymLogistics` | `GymLogisticsTest` · R048 what the gym lacks is replaced before showing the routine |
| R049 | El montaje de cada puesto cuenta en el tiempo | Cargar una barra no es gratis | `GymLogistics` | `GymLogisticsTest` · R049 loading a bar takes longer than picking up dumbbells |
| R050 | La duración desglosa calentamiento, trabajo efectivo y descanso | Permite decidir antes de salir de casa | `GymLogistics` | `GymLogisticsTest` · R050 the duration adds warm-up, work and rest |

### Progresión y matemática de discos

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R051 | Cada peso se redondea al material real, y los botones de la sesión saltan de un peso disponible al siguiente | Solo se propone lo que se puede cargar | `LoadMath` | `LoadMathTest` · R051 every weight can be loaded with the real equipment |
| R052 | Se indica qué discos van por lado | Sin cuentas entre series | `LoadMath` | `LoadMathTest` · R052 the plates of each side add up to the bar |
| R053 | Con barra nunca se propone menos que la barra vacía | 20 kg es el suelo de la barra olímpica | `LoadMath` | `LoadMathTest` · R053 a barbell exercise never asks for less than the bar |
| R054 | Todo redondeo es hacia abajo | Ante la duda, una repetición más y no un fallo | `LoadMath` | `LoadMathTest` · R054 rounding never adds weight unless it is the lightest option |
| R055 | Si el siguiente salto supera el 10 %, primero se añaden repeticiones | Doble progresión ampliada para mancuernas y poleas | `LoadMath` | `LoadMathTest` · R055 a jump over ten percent waits for three more repetitions |
| R056 | El tren inferior sube dos escalones si no pasan del 10 %, y el superior uno | Más masa muscular, más margen | `ProgressionEngine` | `LoadMathTest` · R056 lower body compounds climb two steps and the rest one |
| R057 | El peso de trabajo sale del 1RM estimado, las repeticiones y el RIR | Fórmula de Epley invertida | `LoadMath` | `LoadMathTest` · R057 the working weight comes from the maximum, the repetitions and the reserve |
| R058 | Con objetivo de fuerza, la primera serie es la pesada y el resto baja un 10 % | Intensidad y volumen sin acumular fallos | `LoadMath` | `LoadMathTest` · R058 with a strength goal only the first set is the heavy one |
| R059 | La primera carga sale de tus marcas, con un 10 % de margen | Útil desde el primer día, sin tanteo largo | `LoadMath` | `LoadMathTest` · R059 the first weight comes from the marks with a margin |
| R060 | Si pasa de la mancuerna más pesada, se queda en ella y suben las repeticiones | El límite del gimnasio no frena la progresión | `LoadMath` | `LoadMathTest` · R060 past the heaviest dumbbell the repetitions grow |

### Calentamiento y activación

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R061 | Tres minutos de cardio suave como base | Sube la temperatura muscular | `WarmUpDesigner` | `WarmUpDesignerTest` · R061 every session starts with three easy minutes |
| R062 | Movilidad dinámica solo de los músculos del día | Específica y breve | `WarmUpDesigner` | `WarmUpDesignerTest` · R062 mobility is only for the muscles of the day |
| R063 | Más series de aproximación cuanto más pesado es el trabajo | De una a cuatro, según el peso | `WarmUpDesigner` | `WarmUpDesignerTest` · R063 the heavier the work, the more approach sets |
| R064 | Las repeticiones de aproximación bajan al subir el peso | Prepara sin fatigar | `WarmUpDesigner` | `WarmUpDesignerTest` · R064 approach sets lose repetitions as they gain weight and stay under the work |
| R065 | Solo el primer ejercicio de cada patrón lleva la aproximación completa | El segundo ya está caliente | `WarmUpDesigner` | `WarmUpDesignerTest` · R065 the second exercise of a pattern needs no approach |
| R066 | Activación escapular antes de colgarse y de glúteo antes de sentadilla o bisagra | Despierta lo que estabiliza | `WarmUpDesigner` | `WarmUpDesignerTest` · R066 the shoulder blades wake up before hanging and the glutes before squatting |
| R067 | Antes de las 9 h, dos minutos más | Rigidez matinal, sobre todo lumbar | `WarmUpDesigner` | `WarmUpDesignerTest` · R067 early in the morning it takes two minutes more |
| R068 | Desde los 40 años, dos minutos más | El tejido tarda más en estar listo | `WarmUpDesigner` | `WarmUpDesignerTest` · R068 from forty it takes two minutes more |
| R069 | El descanso entre aproximaciones cuenta en la duración | La estimación es honesta | `WarmUpDesigner` | `WarmUpDesignerTest` · R069 the rest between approach sets counts |
| R070 | Los estiramientos estáticos van al final, nunca antes | Antes de cargar restan fuerza | `WarmUpDesigner` | `WarmUpDesignerTest` · R070 static stretches are at the end and for what was trained |

### Adherencia y psicología

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R071 | Propone una sesión mínima, de tres básicos como mucho, si llevas 5 días parado o es un mal día; también se pide a mano | Lo que cuenta es volver | `AdherenceCoach` | `AdherenceCoachTest` · R071 five days away or a bad day offer a minimum session |
| R072 | Los ejercicios que ya haces se mantienen durante el bloque | Progresar exige repetir | `AdherenceCoach` | `AdherenceCoachTest` · R072 what the user already does stays during the block |
| R073 | Al terminar un bloque rotan los accesorios, no los básicos | Novedad sin perder la referencia | `AdherenceCoach` | `AdherenceCoachTest` · R073 a new block changes the accessories and keeps the compounds |
| R074 | Cuatro sesiones sin mejorar un ejercicio proponen una variante | Rompe el estancamiento | `AdherenceCoach` | `AdherenceCoachTest` · R074 four sessions without progress propose a variation |
| R075 | Se muestra el músculo más cerca del siguiente tier | Meta concreta y cercana | `AdherenceCoach` | `AdherenceCoachTest` · R075 the closest promotion is the muscle with most progress |
| R076 | Cada ejercicio propone superar en una repetición la última marca | Objetivo pequeño y medible | `AdherenceCoach` | `AdherenceCoachTest` · R076 the goal is one repetition more than last time |
| R077 | En un mal día se empieza por el ejercicio que más has hecho | Arrancar con algo dominado | `BalanceEngine` | `AdherenceCoachTest` · R077 a bad day starts with the most practised exercise |
| R078 | Los músculos que se quedaron sin entrenar pasan delante | Una falta no descuadra la semana | `AdherenceCoach` | `AdherenceCoachTest` · R078 among rested muscles the ones left behind go first |
| R079 | La sesión termina con un accesorio | Cierre asequible | `BalanceEngine` | `AdherenceCoachTest` · R079 the session ends with an accessory |
| R080 | Tope de 8 ejercicios y 90 minutos | Más allá baja la calidad y la asistencia | `GymLogistics` | `AdherenceCoachTest` · R080 no session passes eight exercises or ninety minutes |

### Calistenia y transiciones

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R081 | La variante de flexión se elige por tu máximo de repeticiones | De inclinadas a lastradas | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R081 the push-up variant follows the maximum repetitions |
| R082 | Sin dominadas completas, se proponen asistidas o jalón | Progresión de fuerza real | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R082 without a strict pull-up the assisted one takes its place |
| R083 | Los fondos siguen la misma escalera: asistidos, estrictos y lastrados | Protege el hombro | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R083 dips follow the same ladder |
| R084 | La pierna avanza de zancada a búlgara y a pistol | Más carga por pierna sin material | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R084 the leg ladder goes from the split squat to the pistol |
| R085 | Con tres repeticiones por encima del rango se añade lastre, como mucho un 10 % | La progresión pasa de repeticiones a peso | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R085 three repetitions over the range turn into added weight |
| R086 | Con menos de 8 repeticiones de máximo, las series son al 70 % | Volumen de calidad lejos del fallo | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R086 a low maximum works at seventy percent |
| R087 | El peso corporal cuenta como carga según la variante | Flexión 64 %, con rodillas 49 % | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R087 body weight counts as load according to the variant |
| R088 | La asistencia baja 5 kg cada vez que se completa el rango | Camino claro hasta la primera estricta | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R088 filling the range takes five kilos of assistance away |
| R089 | Desde 90 s de plancha se propone una variante más dura | Más tiempo ya no es más fuerza | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R089 past ninety seconds the plank gets harder instead of longer |
| R090 | Dominadas y fondos van antes que las máquinas si haces 5 o menos | Lo que más cuesta, primero | `CalisthenicsLadder` | `CalisthenicsLadderTest` · R090 hard pull-ups go before heavier barbell work |

### Adaptación al perfil biométrico

| ID | Mejora | Por qué | Motor/Clase | Test unitario |
|---|---|---|---|---|
| R091 | El descanso exacto depende de la exigencia neural, el rango y el objetivo | De 60 a 240 s | `BiometricAdapter` | `BiometricAdapterTest` · R091 rest grows with the neural demand and the intensity |
| R092 | En mujeres el descanso baja un 15 % | Menor fatigabilidad relativa a igual intensidad | `BiometricAdapter` | `BiometricAdapterTest` · R092 women rest fifteen percent less |
| R093 | Desde los 45 años, un 20 % más de descanso y una serie menos en básicos de 4 o más | Recuperación más lenta | `BiometricAdapter` | `BiometricAdapterTest` · R093 from forty-five there is more rest and one set less in long compounds |
| R094 | Por encima de 1,88 m cada repetición cuenta un 10 % más de tiempo | Más recorrido | `BiometricAdapter` | `BiometricAdapterTest` · R094 a longer body takes ten percent more time per repetition |
| R095 | En recomposición, una serie menos en accesorios y la misma intensidad | En déficit se conserva el peso, no el volumen | `BiometricAdapter` | `BiometricAdapterTest` · R095 in recomposition accessories lose a set and nothing loses weight |
| R096 | Con 30 % de grasa o más, la calistenia empieza un peldaño antes | La carga relativa es mayor | `BiometricAdapter` | `BiometricAdapterTest` · R096 with thirty percent of body fat calisthenics starts one step earlier |
| R097 | La fuerza relativa usa la masa magra cuando se conoce | Compara músculo con músculo | `BodyComposition` | `BiometricAdapterTest` · R097 relative strength uses lean mass when it is known |
| R098 | Cada ejercicio lleva su cadencia según objetivo y perfil de resistencia | Excéntrica controlada, pausa donde aporta | `BiometricAdapter` | `BiometricAdapterTest` · R098 every exercise has a tempo that suits it |
| R099 | Valsalva solo en básicos por encima del 80 % del 1RM; el resto, exhalando | Rigidez cuando hace falta | `BiometricAdapter` | `BiometricAdapterTest` · R099 only heavy compounds hold the breath |
| R100 | Con menos de 18 años, nunca menos de 6 repeticiones ni de 2 RIR | Primero técnica | `BiometricAdapter` | `BiometricAdapterTest` · R100 under eighteen never less than six repetitions or two in reserve |
