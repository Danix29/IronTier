# Perfil de gimnasio y afluencia

## Basic-Fit Calle Hilados (Torrejón de Ardoz)

Perfil precargado y editable. Consultado el 28 de diciembre de 2026.

| Dato | Valor | Origen |
|---|---|---|
| Dirección | Calle Hilados 23, 28850 Torrejón de Ardoz | [Ficha oficial][club] |
| Horario | Lunes a viernes 6:00–24:00, fines de semana 6:00–21:00 | [Ficha oficial][club] |
| Superficie y zonas | 1175 m²: cardio, peso libre ligero, fuerza, funcional, peso libre, estiramientos y abdominales | [Ficha oficial][club] |
| Marca | Matrix en todos los clubes; la web española también cita Technogym | [Equipamiento][equipo] |
| Fuerza guiada | Press de pecho, prensa, press de hombros, abdominales, extensión de cuádriceps, jalón | [Máquinas guiadas][maquinas] |
| Peso libre | Medio rack con plataforma, press de banca olímpico, prensa a 45°, poleas de 4 torres, mancuernas | [Level up your strength][peso] |
| Afluencia por hora | Gráfica «Mejor hora para entrenar» de los siete días | [Ficha oficial][club] |

**Lo que Basic-Fit no publica y aquí es una estimación editable:** cuántas unidades hay de cada puesto, la mancuerna más pesada (40 kg), sus saltos (2 kg por mano) y el salto de las placas (5 kg). El listado de máquinas es el general de la cadena, no un inventario de este club. Corrígelo en Ajustes, Gimnasio.

## Curva de afluencia

La gráfica oficial marca cada día **respecto a su propia hora punta**, así que no dice qué día va más gente. El peso relativo de cada día es una estimación propia: lunes y martes 100 %, miércoles 95 %, jueves 90 %, viernes 80 %, sábado 65 %, domingo 55 %.

Los valores van dentro de la app. No se consulta la web de Basic-Fit en ningún momento.

Al entrar puedes marcar **Vacío, Normal o Lleno**. La curva combina ese dato con la oficial: la oficial pesa como tres avisos, cada aviso pierde la mitad de su peso en 90 días y también corrige, a medias, la hora anterior y la siguiente.

Con el modo online activo, los avisos de todos se suman en el servidor **sin guardar de quién son**, una vez al día, y una hora solo se publica desde 3 avisos. Solo vale para los gimnasios que trae la app. La descarga viaja con la sincronización del círculo: nunca hay una petición aparte ni en segundo plano.

## ¿Es buen momento para entrenar hoy?

`TrainingTimeAdvisor` puntúa **tu rutina de hoy**, no el gimnasio en general:

1. Cada puesto tiene un **índice de disputa** de 0 a 1 (banca 0,95; colchonetas 0,15), que baja con más unidades.
2. La espera de un ejercicio es `afluencia^1,5 × disputa`: las colas crecen más deprisa que la gente.
3. La rutina se puntúa con la media de sus ejercicios, ponderada por series.

| Puntuación | Veredicto |
|---|---|
| Menos de 0,50, y ningún puesto con 0,70 o más | Óptimo |
| Hasta 0,70 | Moderado |
| 0,70 o más | Saturado |

[club]: https://www.basic-fit.com/es-es/clubs/basic-fit-torrejon-de-ardoz-calle-hilados-ef319ea2b1844192a6efd1679f077677.html
[equipo]: https://www.basic-fit.com/en-es/newestequipment
[maquinas]: https://www.basic-fit.com/es-es/zonas-de-entrenamiento/maquinas-guiadas
[peso]: https://www.basic-fit.com/es-es/zonas-de-entrenamiento/level-up-your-strength
