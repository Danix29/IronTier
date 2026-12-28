# IronTier

App Android nativa de entrenamiento de fuerza, con versión web para iPhone: mapa anatómico con rangos por músculo, rutinas adaptativas, afluencia del gimnasio y nutrición. Funciona 100 % sin conexión; competir con amigos es opcional y está apagado por defecto.

**Estado:** v0.2.0 terminada y con la primera pasada de la auditoría corregida, pendiente de firma. La v0.1.0 es la última versión firmada.

- [docs/dominio.md](docs/dominio.md): modelo de cálculo y fuentes
- [docs/datos.md](docs/datos.md): almacenamiento, migraciones y copia de seguridad
- [docs/interfaz.md](docs/interfaz.md): diseño, navegación, check-in y temporizador
- [docs/social.md](docs/social.md): modo online en la app: identidad, sincronización, salas y privacidad
- [docs/backend.md](docs/backend.md): API, límites y despliegue del Worker
- [docs/web.md](docs/web.md): app web para iPhone
- [docs/rutinas-100-mejoras.md](docs/rutinas-100-mejoras.md): las 100 reglas del entrenador
- [docs/gimnasio.md](docs/gimnasio.md): gimnasio precargado y afluencia
- [docs/audit-checklist-v0.2.md](docs/audit-checklist-v0.2.md): cifras y puntos para auditar la v0.2.0
- [docs/release.md](docs/release.md): firma y publicación del APK

## Invariantes

Cualquier cambio, humano o de un agente, debe respetarlos.

| Invariante | Cómo se garantiza |
|---|---|
| Sin red hasta activar el modo online, salvo buscar versiones nuevas | `SocialSyncTest` comprueba que sin cuenta no sale ninguna petición. La búsqueda no envía ningún dato del usuario y se apaga en Ajustes |
| Sin telemetría ni permisos de más | `verifyNetworkHygiene<Variant>` rompe `assemble` si aparece Firebase, analítica, publicidad o cualquier permiso, servicio, receptor o proveedor que no esté en su lista |
| Ningún secreto en git | La identidad vive en el Keystore del móvil; el token de Cloudflare, en los secretos de GitHub; la clave de firma, fuera del repositorio |
| Sin copia en la nube | `android:allowBackup="false"` y `data_extraction_rules.xml` |
| Sin pérdida de datos | Migraciones de Room explícitas, nunca destructivas ([cómo](docs/datos.md#cambiar-el-esquema)) |
| Dominio sin Android | `:domain` es un módulo Kotlin/JVM; `DomainPurityTest` lo comprueba |
| La web calcula lo mismo que Android | `EngineReportTest` compara el motor en la JVM y en JavaScript |
| Nada se redibuja en reposo | Gemas en una capa reutilizada, sin animaciones en bucle; en la web lo mide una prueba |
| Las 100 reglas existen y se prueban | `TraceabilityTest` lee sus tablas |
| Fondo `#000000` y contraste de los rangos | `AmoledColorSchemeTest`, `TierColorTest` |
| GPS de disparo único | Solo `getCurrentLocation()`. Prohibido `requestLocationUpdates()` |
| Sin trabajo en segundo plano | Prohibidos `WorkManager` periódico, sondeos y foreground services. El único WebSocket vive mientras hay una sala abierta |

## Requisitos

- JDK 17 (`JAVA_HOME`)
- Android SDK con la plataforma 37.1 (`ANDROID_HOME`, o `sdk.dir` en `local.properties`)
- Node 22 o posterior, solo para `/backend` y `/web`

No hacen falta cuenta de Cloudflare, claves de API, secretos ni `google-services.json` para compilar, probar o ejecutar nada en local. Gradle se descarga con el wrapper.

## Comandos

En Windows, usa `.\gradlew.bat` en lugar de `./gradlew`.

| Objetivo | Comando |
|---|---|
| Todos los tests unitarios (JVM, sin emulador) | `./gradlew testDebugUnitTest` |
| Solo la lógica de dominio (lo más rápido) | `./gradlew :domain:test` |
| Una clase de test | `./gradlew :domain:test --tests "*DomainPurityTest"` |
| Solo la capa de datos (Robolectric) | `./gradlew :app:testDebugUnitTest --tests "*.data.*"` |
| Flujos completos de la interfaz | `./gradlew :app:testDebugUnitTest --tests "*AppFlowTest"` |
| Cobertura del dominio | `./gradlew :domain:test :domain:jacocoTestReport` |
| APK debug | `./gradlew assembleDebug` |
| APK release (R8, sin firmar) | `./gradlew assembleRelease` |
| APK release firmado (Windows, pide la contraseña de la clave) | `.\scripts\release.ps1` |
| Permisos, componentes y dependencias prohibidas | `./gradlew verifyNetworkHygiene` |
| Lo mismo que la CI de Android | `./gradlew testDebugUnitTest verifyNetworkHygiene lintDebug assembleDebug` |
| Instalar en un dispositivo conectado | `./gradlew installDebug` |

App web: [comandos](docs/web.md#comandos).

Backend, desde `/backend` (la primera vez, `npm ci`):

| Objetivo | Comando |
|---|---|
| Tipos y tests en el runtime real de Workers | `npm test` |
| Servidor local en `http://127.0.0.1:8787` | `npm run dev` |
| Recorrido completo contra el servidor local | `npm run smoke` |

Para probar la app contra ese servidor, añade `irontier.apiUrl=http://127.0.0.1:8787` a `local.properties`, ejecuta `adb reverse tcp:8787 tcp:8787` e instala la build de debug. Sin esa línea usa producción. Los tests de Android nunca salen a internet: levantan su propio servidor.

Salidas:

- APK debug: `app/build/outputs/apk/debug/app-debug.apk`
- APK release: `app/build/outputs/apk/release/app-release-unsigned.apk`; firmado, `dist/irontier-<versión>.apk`
- Cobertura: `domain/build/reports/jacoco/test/html/index.html`
- Informes: `domain/build/reports/tests/test/index.html` y `app/build/reports/tests/testDebugUnitTest/index.html`

## Arquitectura

Clean Architecture + MVVM. Las dependencias apuntan siempre hacia el dominio.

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

- **`:domain`**: Kotlin puro. Modelos, motores de cálculo, casos de uso e interfaces de repositorio.
- **`:app` / `data`**: implementa las interfaces del dominio.
- **`:app` / `presentation`**: pantallas y ViewModels. Nunca importa `data`.
- **`:app` / `di`**: único punto que conoce a la vez las interfaces y sus implementaciones.
- **`:web`**: compila a JavaScript el dominio y los ViewModels; solo la capa visual es propia.

### Árbol de directorios

La raíz de paquetes es `io.github.danix29.irontier`.

```text
IronTier/
├── .github/workflows/                 Android en cada push; backend cuando cambia
├── backend/                           Worker de Cloudflare (TypeScript)
│   ├── migrations/                    Esquema de D1
│   ├── public/                        Página de descarga; app/ la genera :web
│   ├── scripts/smoke.mjs              Prueba de extremo a extremo
│   ├── src/                           API, fotos y salas
│   └── test/                          Vitest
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
        │   │   ├── backup/            JSON (copia completa) y CSV (series)
        │   │   ├── social/            Identidad, API firmada, sincronización y WebSocket
        │   │   └── device/            GPS de disparo único, WebP, alarma de descanso
        │   └── presentation/
        │       ├── IronTierApp.kt     Composable raíz, pestañas y navegación
        │       ├── nav/               Destinos tipados
        │       ├── components/        Controles, iconos, formatos y etiquetas
        │       ├── theme/             Colores, esquema AMOLED y tipografía
        │       ├── body/              Mapa anatómico en Canvas
        │       ├── train/             Plan del día y lista de rutinas
        │       ├── checkin/           CameraX, verificación e historial
        │       ├── session/           Entrenamiento activo y descanso
        │       ├── routines/          Editor de rutinas
        │       ├── exercises/         Catálogo y ejercicios propios
        │       ├── profile/           Perfil y primer arranque
        │       ├── gym/               Gimnasio y entrenador
        │       ├── marks/             Marcas base
        │       ├── nutrition/         Diario, alimentos, recetas y agua
        │       ├── social/            Círculo, duelo, QR, salas y privacidad
        │       └── settings/          Ajustes, copia de seguridad y CSV
        └── test/kotlin/…/             Tests JVM (JUnit 5) e integración (Robolectric)
```

## Convenciones

- Código e identificadores en inglés; textos de interfaz en español, en `res/values/strings.xml`.
- Commits: Conventional Commits en español (`feat:`, `fix:`, `refactor:`, `docs:`, `test:`, `chore:`).
- Versiones solo en `gradle/libs.versions.toml`.
- La lógica nueva entra en `:domain` con sus tests.

## Licencias de terceros

Las tipografías Big Shoulders e Instrument Sans se distribuyen con la SIL Open Font License; el texto está en `licenses/`.

## CI

- `android-ci.yml`, en cada push: `testDebugUnitTest`, `verifyNetworkHygiene`, `lintDebug` y `assembleDebug`. Sube el APK como artefacto `irontier-debug-apk`.
- `backend-ci.yml`, cuando cambia `/backend`, `/web` o el código que comparten: tests del backend, motor web contra la JVM, WebKit y, en `main`, migraciones, despliegue y smoke test contra producción. Sin el secreto `CLOUDFLARE_API_TOKEN` avisa y no despliega.
