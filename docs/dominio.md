# Modelo de dominio

Qué calcula `:domain`, con qué fórmula y de dónde sale cada número. **Fuente** indica un dato publicado; **propio**, una decisión de diseño sin norma detrás.

## Tiers

1. **1RM estimado** (Epley): `carga × (1 + reps / 30)`, con `reps = hechas + RIR`, máximo 12. Un single al fallo es el propio 1RM.
2. **Índice de fuerza**: 1RM entre el peso corporal escalado, dividido por el estándar de Maestro. `1.0` equivale a Maestro.
3. **Puntuación**: `índice × (0,80 + 0,12 × volumen + 0,08 × constancia)`.
4. **Rango global**: media de los 15 músculos; los no clasificados cuentan como cero.

| Rango | Bronce | Plata | Oro | Platino | Diamante | Rubí | Maestro | Leyenda |
|---|---|---|---|---|---|---|---|---|
| Puntuación mínima | 0 | 0,38 | 0,50 | 0,63 | 0,75 | 0,87 | 1,00 | 1,12 |

| Elemento | Valor | Origen |
|---|---|---|
| Maestro, hombre | Banca 1,95 · sentadilla 2,83 · peso muerto 3,25 × peso corporal | Fuente: percentil 90 en competición, 18-35 años [1] |
| Maestro, mujer | Banca 1,35 · sentadilla 2,26 · peso muerto 2,66 × peso corporal | Fuente [1] |
| Resto de ejercicios con carga | Proporción del levantamiento de referencia | Propio |
| Gemelos | Oro en 24 (hombre) y 21 (mujer) repeticiones a una pierna | Fuente: medianas [2]; Maestro en el doble es propio |
| Core, suspensiones y peso corporal | Segundos o repeticiones | Propio |
| Escala por peso corporal | Exponente 2/3, referencia 80 kg (hombre) y 65 kg (mujer) | Propio, basado en escalado alométrico |
| Umbrales y pesos de la puntuación | Tabla y fórmula de arriba | Propio |

Reglas:

- El nivel de experiencia no interviene en el rango.
- Volumen y constancia solo descuentan, hasta un 20 %. Nunca suben un rango por encima de la fuerza.
- Solo clasifican los ejercicios donde el músculo es principal y que tienen estándar. Máquinas y poleas suman volumen, pero no clasifican: su carga no es comparable entre gimnasios.
- Una marca caduca a las 12 semanas, también las marcas base que apuntas a mano. Estas dan rango desde el primer día, pero no cuentan como volumen, fatiga ni constancia.
- Con el porcentaje de grasa, la fuerza relativa se mide sobre la masa magra.
- El peso corporal se guarda en cada serie, así que cambiar de peso no altera marcas pasadas.

## Volumen

- Serie efectiva: RIR de 4 o menos.
- Músculo principal, 1 serie; secundario, 0,5.
- Objetivo semanal: 10, 14 o 18 series según nivel; 4 menos si el objetivo es fuerza; 2 más si el músculo va rezagado. Siempre entre 10 y 20.

ACSM (2026) recomienda unas 10 series semanales por grupo y al menos dos sesiones por semana [3]. El resto del reparto es propio.

## Recuperación

Cada sesión suma una dosis de 0 a 1 (6 series al fallo = 1), que se disipa de forma lineal en `48 h + 24 h × dosis`.

- Cansado desde 0,5; recuperando por encima de 0; recuperado en 0.
- La ventana depende de la dosis y de la cercanía al fallo, que retrasa la recuperación [4][5].
- No depende del tamaño del músculo: no se encontró evidencia directa.
- La forma lineal y las constantes son propias.

## Rutinas

El generador es determinista. Cada día añade el ejercicio que más volumen pendiente cubre, con rendimiento decreciente, y penaliza repetir.

- Reparto: 2-3 días, cuerpo completo; 4, torso y pierna; 5, torso, pierna, empuje, tirón y pierna; 6, empuje, tirón y pierna dos veces.
- Ningún músculo pasa de 20 series semanales.
- Cada ejercicio tiene un nivel mínimo recomendado, de criterio propio. El generador no propone los que superan el del usuario, por ejemplo dominadas o fondos a un principiante. En el editor siguen disponibles.
- Sobre ese plan actúan las [100 reglas del entrenador](rutinas-100-mejoras.md).
- Con 2 o 3 días no caben 10 series para todos los músculos. `belowMinimum` indica cuáles se quedan cortos.
- Progresión doble: primero repeticiones, luego carga. Descarga del 10 % tras dos sesiones fallidas o más de 21 días de parón.

## Nutrición

- TMB: Mifflin-St Jeor o, si se conoce la grasa corporal, Katch-McArdle. TDEE: TMB por factor de actividad.
- Energía: +10 % hipertrofia, +5 % fuerza, −10 % recomposición.
- Proteína: 1,6-2,2 g/kg; 1,8-2,4 en recomposición. Grasa: mínimo 0,8 g/kg y 20 % de la energía.
- Por encima de un IMC de 30, solo cuenta una cuarta parte del exceso de peso para los macros.
- Sin déficit para menores de 18 ni con IMC inferior a 18,5. El déficit nunca baja de 1.200 kcal (mujer) o 1.500 (hombre).

Es orientación general para personas sanas, no consejo médico.

## Check-in

Se rechaza una ubicación simulada, con más de 2 minutos, con precisión peor de 200 m o a más de 150 m del gimnasio guardado, una vez descontada la precisión.

## Fuentes

1. [van den Hoek et al., 2024](https://pubmed.ncbi.nlm.nih.gov/39060209/): 809.986 registros de powerlifting.
2. [Hébert-Losier et al., 2017](https://pubmed.ncbi.nlm.nih.gov/28886865/): elevación de talón en adultos sanos.
3. [ACSM, 2026](https://acsm.org/resistance-training-guidelines-update-2026/): resumen oficial; no se consultó el artículo completo.
4. [Recuperación con y sin fallo, 2017](https://pubmed.ncbi.nlm.nih.gov/28965198/).
5. [Fatiga y cercanía al fallo, 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC9908800).
