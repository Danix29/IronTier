# Movimiento

Qué se mueve en la app, por qué y qué no puede hacer. Novedad de la v0.3.0.

## Decisión

El fondo negro liso hacía la app plana. Se compararon tres fondos en una demo:

| Enfoque | A favor | En contra |
|---|---|---|
| **Veta**: roca de triángulos con el color del rango | Habla el idioma de las gemas y casi todo sigue en negro puro | Hay que limitar su brillo para no estorbar al texto |
| **Tiza** flotando | Muy de gimnasio | De fondo sería un bucle que gasta batería |
| **Aurora** de color | La más vistosa | Decorativa, borra el negro AMOLED y podría ser de cualquier app |

Elegido: **veta de fondo y tiza solo cuando pasa algo**, es decir, al registrar una serie, en un récord, al acabar el descanso y al subir de rango.

## Reglas

- **En reposo no se dibuja ningún fotograma.** La luz va a donde se la llama y se para. Nada está en bucle.
- **Nada retrasa el registro.** La serie se guarda al tocar; el sello del récord deja pasar los toques.
- **Quitar animaciones se respeta.** Con las animaciones del sistema desactivadas no hay luz móvil, tiza ni vuelos, y la subida de rango y el récord se cuentan con una imagen fija.
- **El texto manda.** El brillo de la roca tiene un tope según su color: el texto más pequeño mantiene un contraste de 4,5 sobre cualquier rango (`RockMeshTest`).

## Momentos

| Momento | Qué pasa |
|---|---|
| Subir de rango | La gema se agrieta, se rompe y se talla la nueva. El primer toque salta al final y el segundo cierra |
| Récord | La marca cae como un sello, con golpe, vibración y anillo de tiza. Se va sola en 1,75 s |
| Serie | El botón se hunde, suelta tiza y la fila sube desde él |
| Descanso | Un anillo se vacía; los tres últimos segundos laten |
| Gemas | El músculo tocado se levanta y el resto se apaga. El brillo sigue la luz |
| Controles | Los botones se hunden, la marca de los selectores se desliza, las cifras ruedan y mantener + o − acelera |

Cada rango se celebra **una vez por músculo**: bajar y volver a subir no cuenta. Durante una sesión se espera al final, porque una serie todavía se puede deshacer. La primera vez, y al importar una copia, no hay con qué comparar y no se celebra nada (`CelebrateRanks`).

## Piezas

- `RockMesh`, `ChalkCloud`, `RankUpScene` y `GemLift` son Kotlin puro: calculan, no dibujan. Android y la web compilan los mismos archivos.
- `Stage` pone la roca detrás de todas las pantallas y la tiza delante. `LightSource` es la única luz; la mueven el dedo, el desplazamiento y, en Cuerpo y en los duelos, la inclinación del móvil. El sensor solo está encendido con esas pantallas a la vista.
- En la web es más ligero: sin inclinación, porque Safari pide permiso para usarla, y sin vibración, que iOS no ofrece a las webs.
