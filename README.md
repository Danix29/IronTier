<div align="center">

[![Español](https://img.shields.io/badge/Idioma-Espa%C3%B1ol-45C7B4?style=flat-square&labelColor=161616)](README.md) [![English](https://img.shields.io/badge/Language-English-161616?style=flat-square)](README.en.md)

</div>

<div align="center">

<img src="docs/screenshots/hero-banner.png" alt="IronTier — Cada músculo tiene su rango" width="100%" />

<br />

# IronTier

**App Android nativa de entrenamiento de fuerza, con versión web instalable para iPhone.**<br />
Mapa anatómico de gemas por rango, entrenador determinista de 100 reglas, previsión de afluencia de tu gimnasio, nutrición con recetas escaladas y modo social opcional sin contraseñas.

<p>
  <a href="https://github.com/Danix29/IronTier/actions/workflows/android-ci.yml"><img src="https://github.com/Danix29/IronTier/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" /></a>
  <a href="https://github.com/Danix29/IronTier/actions/workflows/backend-ci.yml"><img src="https://github.com/Danix29/IronTier/actions/workflows/backend-ci.yml/badge.svg" alt="Backend &amp; Web CI" /></a>
  <img src="https://img.shields.io/badge/versión-0.4.0-45C7B4?style=flat&labelColor=161616" alt="Versión 0.4.0" />
  <img src="https://img.shields.io/badge/Android-8%2B%20(API%2026)-55C271?style=flat&labelColor=161616" alt="Android 8+" />
  <img src="https://img.shields.io/badge/iPhone-PWA%20Offline-5CA8F0?style=flat&labelColor=161616" alt="iPhone PWA" />
  <img src="https://img.shields.io/badge/telemetría-0%20trackers-F1EDE4?style=flat&labelColor=161616" alt="0 trackers" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-45C7B4?style=flat&labelColor=161616" alt="License MIT" /></a>
</p>

<p>
  <a href="#-un-vistazo-a-irontier">Capturas</a> ·
  <a href="#-qué-hace-diferente-a-irontier">Funciones</a> ·
  <a href="#-probar-o-descargar">Descargar</a> ·
  <a href="#-invariantes-de-privacidad-batería-y-datos">Garantías</a> ·
  <a href="#-arquitectura">Arquitectura</a> ·
  <a href="#-desarrollo-y-compilación">Compilar</a> ·
  <a href="#-documentación">Docs</a>
</p>

</div>

> **Estado actual:** **v0.4.0**, firmada y [publicada](https://github.com/Danix29/IronTier/releases/latest). Trae identidad híbrida Ed25519 + ML-DSA-44 y actualizaciones firmadas con ML-DSA-65.<br />
> Funciona **100 % sin conexión**, sin cuenta, sin anuncios y sin suscripciones. Competir con amigos es opcional y viene **apagado por defecto**.

---

## 📸 Un vistazo a IronTier

Capturas reales renderizadas directamente desde las pantallas Jetpack Compose de la app (diseño *tiza sobre negro AMOLED `#000000`*).

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/body-tiers.png" alt="Mapa anatómico con gemas y rangos" width="205" /><br />
      <strong>Gemas y Rangos</strong><br />
      <sub>15 músculos tallados de <em>Bronce</em> a <em>Leyenda</em> con shader AGSL sin redibujado en reposo.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/body-recovery.png" alt="Mapa térmico de recuperación muscular" width="205" /><br />
      <strong>Recuperación 48–72 h</strong><br />
      <sub>Fatiga lineal según dosis y cercanía al fallo para saber qué está listo hoy.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/train-plan.png" alt="Plan del día y previsión de afluencia" width="205" /><br />
      <strong>Plan + Afluencia</strong><br />
      <sub>Previsión horaria para tu rutina en <em>Basic-Fit Calle Hilados</em> y adaptación a hora punta.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/session-active.png" alt="Sesión activa con fantasma y discos por lado" width="205" /><br />
      <strong>Sesión + Fantasma</strong><br />
      <sub>Disposición real de discos por lado, sustitutos en directo y duelo offline contra un amigo.</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/nutrition-diary.png" alt="Diario de calorías, macros e hidratación" width="205" /><br />
      <strong>Diario y Macros</strong><br />
      <sub>Calorías restantes, proteína, hidratos, grasa y registro rápido de agua en litros.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/nutrition-recipes.png" alt="Recetas escaladas a los macros restantes" width="205" /><br />
      <strong>Recetas Escaladas</strong><br />
      <sub>Platos de supermercado español recalculados al gramo según lo que te falta hoy.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/circle-feed.png" alt="Círculo de amigos con reto semanal y feed" width="205" /><br />
      <strong>Círculo y Reto</strong><br />
      <sub>Reto semanal del punto débil del grupo, sesiones verificadas y fotos solo bajo demanda.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/versus-duel.png" alt="Duelo Versus músculo a músculo contra un amigo" width="205" /><br />
      <strong>Duelo Versus</strong><br />
      <sub>Mapa de batalla músculo a músculo y los puntos exactos para conquistar el siguiente.</sub>
    </td>
  </tr>
</table>

---

## ✨ Qué hace diferente a IronTier

### 💎 Mapa anatómico de gemas talladas y recuperación

Cada uno de los **15 grupos musculares** es una gema facetada del material de su rango. Las facetas se calculan una vez por tamaño y viven en una capa offscreen reutilizada: **0 % de redibujado en reposo** y un único destello breve cuando tocas un músculo.

| Rango | Bronce | Plata | Oro | Platino | Diamante | Rubí | Maestro | Leyenda |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| Color | ![#C47C48](https://img.shields.io/badge/%20-C47C48?style=flat-square) | ![#B4C0CD](https://img.shields.io/badge/%20-B4C0CD?style=flat-square) | ![#EDBB3A](https://img.shields.io/badge/%20-EDBB3A?style=flat-square) | ![#45C7B4](https://img.shields.io/badge/%20-45C7B4?style=flat-square) | ![#5CA8F0](https://img.shields.io/badge/%20-5CA8F0?style=flat-square) | ![#EA5273](https://img.shields.io/badge/%20-EA5273?style=flat-square) | ![#AC84F0](https://img.shields.io/badge/%20-AC84F0?style=flat-square) | ![#CBF25A](https://img.shields.io/badge/%20-CBF25A?style=flat-square) |
| Puntuación mínima | `0,00` | `0,38` | `0,50` | `0,63` | `0,75` | `0,87` | `1,00` | `1,12` |

- **Estándares basados en datos reales:** referencias de *Maestro* ancladas al percentil 90 en powerlifting (van den Hoek et al., 2024; 809.986 registros) y medianas de gemelos a una pierna (Hébert-Losier et al., 2017), con escalado alométrico (exponente 2/3). Si indicas tu **% de grasa corporal**, la fuerza relativa se calcula sobre tu masa magra.
- **Marcas base opcionales:** registra tus mejores marcas desde el primer día para ver tus rangos sin falsear fatiga ni volumen semanal.
- **Recuperación inteligente:** cada sesión aplica una dosis de fatiga de `0` a `1` que se disipa linealmente en `48 h + 24 h × dosis`, reflejando la cercanía al fallo en un mapa de calor continuo (`Recuperado → Fatigado`).

### 🧠 Entrenador determinista (100 reglas) y afluencia del gimnasio

- **Plan semanal adaptable (2–6 días):** reparto automático (cuerpo completo, torso/pierna, empuje/tirón/pierna), progresión doble, descargas del 10 % tras fallos repetidos o parones, rampas de calentamiento y movilidad.
- **100 reglas trazadas a tests:** cada mejora del entrenador está documentada en [`docs/rutinas-100-mejoras.md`](docs/rutinas-100-mejoras.md) y verificada automáticamente por `TraceabilityTest`.
- **Cargas reales y máquina ocupada:** calcula los discos exactos por lado (p. ej. `25 + 15 por lado`), tempo (`3-1-1-0`), guía técnica y ofrece sustitutos equivalentes que **no compartan el mismo puesto saturado**.
- **Previsión de afluencia sin scraping:** incluye el perfil editable de **Basic-Fit Calle Hilados (Torrejón de Ardoz)** con sus puestos, equipamiento y curva horaria embebida. Puntúa *tu rutina de hoy* (`Óptimo`, `Moderado` o `Saturado`) y permite **adaptarla a hora punta** con un toque.

### 📍 Check-in verificado y descanso sin wake locks

- **Check-in directo (GPS + CameraX):** la foto pasa de CameraX a memoria (sin permiso de galería) y se comprime a WebP mientras se pide **una sola lectura GPS** (`getCurrentLocation()`). Se rechazan ubicaciones simuladas, antiguas (> 2 min), imprecisas (> 200 m) o lejanas (> 150 m del gimnasio guardado).
- **Temporizador exacto en Doze:** `AlarmRestTimer` programa **una única alarma** por descanso mediante `AlarmManager.setAlarmClock()`, sin foreground service ni wake locks.

### 🥗 Nutrición, hidratación y recetas escaladas

- **Objetivos seguros:** TMB por **Mifflin-St Jeor** o **Katch-McArdle** (con % de grasa), ajuste por objetivo (`Hipertrofia`, `Fuerza`, `Recomposición`) y pisos de seguridad automáticos para menores de 18 años o IMC bajo.
- **Diario pensado para España:** catálogo local de alimentos habituales, alimentos propios, comidas favoritas en un toque, control de agua con botones rápidos (`+250 / +500 / +750 ml`) y exportación a CSV.
- **Recetas recalculadas al vuelo:** abre **¿Qué como?** y las cantidades de cada receta se ajustan automáticamente a las kcal y proteína que te quedan para esa comida.

### 🤝 Modo online opcional (apagado por defecto)

Construido sobre **Cloudflare Workers Free Tier** (D1 + KV + Durable Objects con WebSocket Hibernation). Sin cuenta no sale ningún dato tuyo; lo único que la app pide a la red es si hay una versión nueva, y se apaga en Ajustes.

- **Sin contraseñas ni correo:** tu identidad es un par híbrido **Ed25519 + ML-DSA-44** (FIPS 204) cifrado con una clave AES-GCM guardada en el Android Keystore. Cada petición va firmada; dispones de una clave de recuperación en base32 con pantalla protegida contra capturas.
- **Mecánicas entre amigos:** **Círculo** de actividad, **Duelo Versus** y comparador deslizante sobre la figura anatómica, **Coronas** por fuerza relativa (nunca por kilos brutos), **Reto semanal** del punto débil, **Fantasma offline** descargado una sola vez y **Salas en directo** con WebSocket efímero y QR.
- **Fotos efímeras bajo demanda:** nunca se descargan solas. Máximo 600 px, 60 KB en WebP sin metadatos EXIF y borrado automático a las 48 horas.
- **Afluencia comunitaria anónima:** si marcas *Vacío / Normal / Lleno* en el check-in con modo online activo, se agrega sin tu nombre y solo se publica a partir de 3 avisos.

| Ajuste de privacidad | Por defecto | Efecto |
|---|:---:|---|
| Ocultar peso corporal exacto | **Sí** | No se envía y las puntuaciones se redondean para no poder deducirlo |
| Ocultar coordenadas GPS | **Sí** | Solo se indica que el check-in está verificado |
| Compartir fotos de check-in | **No** | Copia WebP sin EXIF (≤ 60 KB) que expira a las 48 h |
| Modo invisible | **No** | Bloquea envíos y oculta tu perfil en el servidor |

### 📱 Android nativo + App web para iPhone (PWA)

`:web` es un módulo **Kotlin Multiplatform** que compila a JavaScript **el mismo `:domain` y los mismos `ViewModel`**, no un port separado. Solo la capa visual (Preact + CSS) y el almacenamiento (`IndexedDB`) son propios.

- **`EngineReportTest`** ejecuta el mismo escenario en la JVM y en JavaScript y exige un resultado idéntico **byte a byte**.
- Funciona sin conexión desde la primera visita (~320 KB comprimidos) y permite intercambiar copias de seguridad JSON con Android.

---

## 📥 Probar o descargar

| Plataforma | Acceso | Notas |
|---|---|---|
| **Android (8+ / API 26+)** | [Página de descarga oficial](https://irontier-api.dani-del-nogal.workers.dev/) | APK firmado sin tienda (`dist/irontier.apk` en la última release de GitHub). La build debug usa `.debug` para convivir con la firmada sin compartir datos. Desde la v0.3.0, la app instalada [se actualiza sola](docs/release.md#cómo-se-actualiza-la-app). |
| **iPhone (Safari PWA)** | [Abrir IronTier Web](https://irontier-api.dani-del-nogal.workers.dev/app/) | En Safari: *Compartir → Añadir a pantalla de inicio*. Funciona offline tras la primera visita. |
| **Compartir desde la app** | *Ajustes → Compartir app* | Genera un QR en local (sin red) hacia la página de descarga. |

> **Nota sobre la app web en iPhone:** no incluye check-in con foto/GPS, modo social ni editor de ejercicios propios, y el aviso de descanso solo suena con la app abierta (limitación de iOS). Detalles en [`docs/web.md`](docs/web.md).

---

## 🛡️ Invariantes de privacidad, batería y datos

Cualquier cambio —humano o de un agente— debe respetar estos 12 invariantes comprobados por tests y CI:

| Invariante | Cómo se garantiza |
|---|---|
| **Sin red hasta activar el modo online**, salvo buscar versiones nuevas | `SocialSyncTest` comprueba que sin cuenta no sale ninguna petición. La búsqueda no envía ningún dato del usuario y se apaga en Ajustes |
| **Sin telemetría ni permisos de más** | `verifyNetworkHygiene<Variant>` rompe `assemble` si aparece Firebase, analítica, publicidad o cualquier permiso, servicio, receptor o proveedor que no esté en su lista |
| **Ningún secreto en git** | Identidad en el Keystore del móvil; token de Cloudflare en secretos de GitHub; clave de firma fuera del repositorio |
| **Sin copia en la nube** | `android:allowBackup="false"` y `data_extraction_rules.xml` |
| **Sin pérdida de datos** | Migraciones de Room explícitas, nunca destructivas ([ver guía](docs/datos.md#cambiar-el-esquema)) |
| **Dominio sin Android** | `:domain` es un módulo Kotlin/JVM puro; `DomainPurityTest` lo comprueba |
| **La web calcula lo mismo que Android** | `EngineReportTest` compara el motor en la JVM y en JavaScript byte a byte |
| **Nada se redibuja en reposo** | Gemas en capa reutilizada, sin animaciones en bucle; la luz y la tiza paran solas. En la web lo mide una prueba |
| **Las 100 reglas existen y se prueban** | `TraceabilityTest` valida las tablas de `docs/rutinas-100-mejoras.md` |
| **Fondo `#000000` y contraste de rangos** | `AmoledColorSchemeTest`, `TierColorTest` |
| **GPS de disparo único** | Solo `getCurrentLocation()`. Prohibido `requestLocationUpdates()` |
| **Sin trabajo en segundo plano** | Prohibidos `WorkManager` periódico, sondeos y foreground services. El único WebSocket vive mientras hay una sala abierta y la app está a la vista |

---

## 🏗️ Arquitectura

Clean Architecture + MVVM. Todas las dependencias apuntan hacia `:domain`.

```mermaid
flowchart LR
    P[":app presentation<br/>Compose + ViewModels"] --> D[":domain<br/>modelos, motores, interfaces"]
    A[":app data<br/>Room, DataStore, CameraX, GPS, OkHttp"] --> D
    A -. "solo en modo online" .-> W["/backend<br/>Worker, D1, KV, Durable Objects"]
    I[":app di<br/>módulos Hilt"] --> A
    I --> D
    J[":web<br/>Preact + los mismos ViewModels"] --> D
    J -. "compila su código" .-> P
```

- **`:domain`** — Kotlin puro. Modelos, estándares, 100 reglas del entrenador, nutrición, afluencia, social, casos de uso e interfaces.
- **`:app` / `data`** — Room (con esquemas versionados y migraciones), DataStore, CameraX, GPS single-shot, alarma de descanso, copias JSON/CSV y cliente Ed25519 + ML-DSA-44 sobre OkHttp.
- **`:app` / `presentation`** — Pantallas Jetpack Compose y ViewModels. Nunca importa `data`.
- **`:app` / `di`** — Único punto que une interfaces con implementaciones vía Hilt.
- **`:web`** — Kotlin Multiplatform (JS) + Preact + CSS + IndexedDB + Service Worker.
- **`/backend`** — Worker de Cloudflare en TypeScript con D1 (SQL), KV (fotos WebP 48 h) y Durable Objects (salas en directo).

<details>
<summary><strong>Ver estructura completa del repositorio</strong></summary>

```text
IronTier/
├── .github/workflows/                 Android en cada push; backend y web cuando cambian
├── backend/                           Worker de Cloudflare (TypeScript)
│   ├── migrations/                    Esquema de D1
│   ├── public/                        Página de descarga; app/ la genera :web
│   ├── scripts/smoke.mjs              Prueba de extremo a extremo
│   ├── src/                           API, fotos y salas
│   └── test/                          Vitest
├── docs/                              Documentación técnica y capturas del README
│   └── screenshots/                   Capturas reales renderizadas y hero banner
├── gradle/libs.versions.toml          Única fuente de versiones
├── domain/                            Módulo Kotlin/JVM
│   └── src/
│       ├── main/kotlin/…/domain/
│       │   ├── model/                 Músculos, perfil, ejercicios, series, estándares
│       │   ├── catalog/               Ejercicios y movilidad precargados
│       │   ├── tier/                  1RM, índice de fuerza, cálculo de rango
│       │   ├── recovery/              Fatiga por músculo, ventana de 48-72 h
│       │   ├── routine/               Volumen, generador, progresión, calentamiento
│       │   ├── body/                  Composición corporal y marcas base
│       │   ├── coach/                 Las 100 reglas del entrenador
│       │   ├── gym/                   Puestos, afluencia y mejor hora
│       │   ├── nutrition/             Calorías, macros, alimentos, recetas y agua
│       │   ├── checkin/               Verificación de ubicación; interfaces de GPS y compresión
│       │   ├── session/               Inicio, sesión activa e interfaz del temporizador
│       │   ├── settings/              Ajustes de entrenamiento
│       │   ├── social/                Duelos, fantasmas, coronas, rachas, reto y salas
│       │   ├── backup/                Resultados de exportar e importar
│       │   ├── repository/            Interfaces que implementa data
│       │   └── usecase/               Mapa anatómico y plan semanal
│       ├── test/kotlin/…/domain/      Tests JUnit 5
│       └── testFixtures/kotlin/…/     Repositorios en memoria, compartidos con :app
├── web/                               App web para iPhone (Kotlin/JS)
│   ├── src/{core,shim,jsUi}/          Almacén, sustitutos de Android y pantallas
│   ├── static/                        HTML, CSS y service worker
│   └── test/                          Playwright con WebKit
└── app/                               Módulo Android
    ├── schemas/                       Esquemas de Room para migraciones
    ├── proguard-rules.pro
    └── src/
        ├── main/kotlin/…/
        │   ├── IronTierApplication.kt
        │   ├── MainActivity.kt
        │   ├── di/                    Módulos Hilt
        │   ├── data/
        │   │   ├── local/             Room: entities, DAOs, precarga
        │   │   ├── preferences/       DataStore: perfil, gimnasio y ajustes
        │   │   ├── repository/        Implementaciones
        │   │   ├── serialization/     JSON compartido por Room y backup
        │   │   ├── backup/            JSON (copia completa) y CSV (series y diario)
        │   │   ├── social/            Identidad, API firmada, sincronización y WebSocket
        │   │   └── device/            GPS de disparo único, WebP, alarma de descanso
        │   └── presentation/
        │       ├── IronTierApp.kt     Composable raíz, pestañas y navegación
        │       ├── nav/               Destinos tipados
        │       ├── components/        Controles, iconos, formatos y etiquetas
        │       ├── theme/             Colores, esquema AMOLED y tipografía
        │       ├── body/              Mapa anatómico en Canvas con gemas AGSL
        │       ├── train/             Plan del día y lista de rutinas
        │       ├── workout/           Detalle de rutina, afluencia y sustitutos
        │       ├── checkin/           CameraX, verificación e historial
        │       ├── session/           Entrenamiento activo y descanso
        │       ├── routines/          Editor de rutinas
        │       ├── exercises/         Catálogo y ejercicios propios
        │       ├── profile/           Perfil y primer arranque
        │       ├── gym/               Gimnasio y entrenador
        │       ├── marks/             Marcas base
        │       ├── nutrition/         Diario, alimentos, recetas y agua
        │       ├── social/            Círculo, duelo, QR, salas y privacidad
        │       └── settings/          Ajustes, copia de seguridad, CSV y compartir QR
        └── test/kotlin/…/             Tests JVM (JUnit 5) e integración (Robolectric)
```

</details>

---

## 🛠️ Desarrollo y compilación

### Requisitos

- **JDK 17** (`JAVA_HOME`)
- **Android SDK** con la plataforma `37.1` (`ANDROID_HOME`, o `sdk.dir` en `local.properties`)
- **Node 22 o posterior**, solo para `/backend` y `/web`

No hacen falta cuenta de Cloudflare, claves de API, secretos ni `google-services.json` para compilar, probar o ejecutar nada en local. Gradle se descarga con el wrapper.

### Android (`./gradlew` — en Windows, `.\gradlew.bat`)

| Objetivo | Comando |
|---|---|
| Todos los tests unitarios (JVM, sin emulador) | `./gradlew testDebugUnitTest` |
| Solo la lógica de dominio (lo más rápido) | `./gradlew :domain:test` |
| Una clase de test concreta | `./gradlew :domain:test --tests "*DomainPurityTest"` |
| Solo la capa de datos (Robolectric) | `./gradlew :app:testDebugUnitTest --tests "*.data.*"` |
| Flujos completos de la interfaz | `./gradlew :app:testDebugUnitTest --tests "*AppFlowTest"` |
| Cobertura del dominio | `./gradlew :domain:test :domain:jacocoTestReport` |
| APK debug | `./gradlew assembleDebug` |
| APK release (R8, sin firmar) | `./gradlew assembleRelease` |
| APK release firmado (Windows, pide contraseña) | `.\scripts\release.ps1` |
| Permisos, componentes y dependencias prohibidas | `./gradlew verifyNetworkHygiene` |
| Lo mismo que la CI de Android | `./gradlew testDebugUnitTest verifyNetworkHygiene lintDebug assembleDebug` |
| Instalar en un dispositivo conectado | `./gradlew installDebug` |

### App web para iPhone (`/web` y `:web`)

| Objetivo | Comando |
|---|---|
| Generar la app en `backend/public/app` | `./gradlew :web:bundle` |
| Comparar el motor con la JVM y probar el almacén | `./gradlew :web:jvmTest` |
| Probarla en WebKit (Playwright) | `./gradlew :web:engineReport` y `npm test` en `/web` |

La primera vez en `/web`: `npm ci && npx playwright install webkit`. Más detalles en [`docs/web.md`](docs/web.md#comandos).

### Backend (`/backend`, la primera vez `npm ci`)

| Objetivo | Comando |
|---|---|
| Tipos y tests en el runtime real de Workers | `npm test` |
| Servidor local en `http://127.0.0.1:8787` | `npm run dev` |
| Recorrido completo contra el servidor local | `npm run smoke` |

Para apuntar la app de debug al servidor local, añade `irontier.apiUrl=http://127.0.0.1:8787` a `local.properties` y ejecuta `adb reverse tcp:8787 tcp:8787`. Sin esa línea usa producción. Los tests de Android nunca salen a internet: levantan su propio servidor en local.

### Salidas generadas

- **APK debug:** `app/build/outputs/apk/debug/app-debug.apk`
- **APK release:** `app/build/outputs/apk/release/app-release-unsigned.apk` (firmado en `dist/irontier-<versión>.apk`)
- **Cobertura de dominio:** `domain/build/reports/jacoco/test/html/index.html`
- **Informes de tests:** `domain/build/reports/tests/test/index.html` y `app/build/reports/tests/testDebugUnitTest/index.html`

---

## 📚 Documentación

| Documento | Contenido |
|---|---|
| [`docs/dominio.md`](docs/dominio.md) | Modelo matemático de rangos, recuperación, volumen, nutrición y fuentes |
| [`docs/rutinas-100-mejoras.md`](docs/rutinas-100-mejoras.md) | Especificación y trazabilidad de las 100 reglas del entrenador |
| [`docs/gimnasio.md`](docs/gimnasio.md) | Gimnasio precargado (`Basic-Fit Calle Hilados`) y modelo de afluencia |
| [`docs/interfaz.md`](docs/interfaz.md) | Sistema visual, mapa anatómico de gemas, check-in y temporizador |
| [`docs/movimiento.md`](docs/movimiento.md) | Fondo de veta, tiza, momentos animados y sus límites |
| [`docs/datos.md`](docs/datos.md) | Room, migraciones no destructivas, copias JSON y exportación CSV |
| [`docs/social.md`](docs/social.md) | Identidad híbrida Ed25519 + ML-DSA-44, sincronización, privacidad, duelos, fantasmas y salas |
| [`docs/backend.md`](docs/backend.md) | API del Worker de Cloudflare, límites y despliegue |
| [`docs/web.md`](docs/web.md) | Arquitectura Kotlin Multiplatform / Preact de la app web para iPhone |
| [`docs/audit-checklist-v0.3.md`](docs/audit-checklist-v0.3.md) | Cifras clave y lista de verificación para auditar la v0.3.0 |
| [`docs/release.md`](docs/release.md) | Firma RSA 4096 (v2/v3), instalación y publicación de releases en GitHub |

---

## 🔁 Integración continua (CI)

- **`android-ci.yml`** (en cada push): ejecuta `testDebugUnitTest`, `verifyNetworkHygiene`, `lintDebug` y `assembleDebug`, y publica `irontier-debug-apk`.
- **`backend-ci.yml`** (cuando cambian `/backend`, `/web` o el código compartido): ejecuta los tests del backend, paridad JVM/JS (`:web:jvmTest`), pruebas en WebKit y, en `main`, migraciones, despliegue y *smoke test* contra producción (si está definido `CLOUDFLARE_API_TOKEN`).

## 📏 Convenciones y licencias

- Código e identificadores en inglés; textos de interfaz en español (`app/src/main/res/values/strings.xml`).
- Commits siguiendo *Conventional Commits* en español (`feat:`, `fix:`, `refactor:`, `docs:`, `test:`, `chore:`).
- Versiones centralizadas únicamente en [`gradle/libs.versions.toml`](gradle/libs.versions.toml).
- La lógica nueva entra en `:domain` con sus tests unitarios.
- **Código fuente:** distribuido bajo la licencia **[MIT](LICENSE)**.
- **Tipografías de terceros:** *Big Shoulders* e *Instrument Sans* se distribuyen bajo la **SIL Open Font License** (ver [`licenses/`](licenses/)).

<br />

<div align="center">
  <sub>Hecho con Kotlin, Jetpack Compose, AGSL, Room y Cloudflare Workers · Sin anuncios, sin telemetría, sin excusas.</sub>
</div>
