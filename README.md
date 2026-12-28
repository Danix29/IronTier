# IronTier

App Android nativa de entrenamiento de fuerza: mapa anatómico con rangos por músculo, check-in verificado en el gimnasio y rutinas adaptativas. Funciona 100 % en local.

**Estado:** fase 4 de 5. La app es funcional; falta la verificación final y el APK firmado.

- [docs/dominio.md](docs/dominio.md): modelo de cálculo y fuentes
- [docs/datos.md](docs/datos.md): almacenamiento, migraciones y copia de seguridad
- [docs/interfaz.md](docs/interfaz.md): diseño, navegación, check-in y temporizador

## Invariantes

Cualquier cambio, humano o de un agente, debe respetarlos.

| Invariante | Cómo se garantiza |
|---|---|
| Sin red | `verifyOffline<Variant>` rompe `assemble` si el manifest fusionado declara permisos de red |
| Sin copia en la nube | `android:allowBackup="false"` |
| Sin pérdida de datos | Migraciones de Room explícitas, nunca destructivas ([cómo](docs/datos.md#cambiar-el-esquema)) |
| Dominio sin Android | `:domain` es un módulo Kotlin/JVM; `DomainPurityTest` lo comprueba |
| Fondo `#000000` y contraste de los rangos | `AmoledColorSchemeTest`, `TierColorTest` |
| GPS de disparo único | Solo `getCurrentLocation()`. Prohibido `requestLocationUpdates()` |
| Sin trabajo en segundo plano | Prohibidos `WorkManager` periódico y foreground services |

## Requisitos

- JDK 17 (`JAVA_HOME`)
- Android SDK con la plataforma 37.1 (`ANDROID_HOME`, o `sdk.dir` en `local.properties`)

No hacen falta claves de API, secretos ni `google-services.json`. Gradle se descarga con el wrapper.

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
| Comprobar que no hay permisos de red | `./gradlew :app:verifyOfflineDebug` |
| Instalar en un dispositivo conectado | `./gradlew installDebug` |

Salidas:

- APK debug: `app/build/outputs/apk/debug/app-debug.apk`
- APK release: `app/build/outputs/apk/release/app-release-unsigned.apk`
- Cobertura: `domain/build/reports/jacoco/test/html/index.html`
- Informes: `domain/build/reports/tests/test/index.html` y `app/build/reports/tests/testDebugUnitTest/index.html`

## Arquitectura

Clean Architecture + MVVM. Las dependencias apuntan siempre hacia el dominio.

```mermaid
flowchart LR
    P[":app presentation<br/>Compose + ViewModels"] --> D[":domain<br/>modelos, motores, interfaces"]
    A[":app data<br/>Room, DataStore, CameraX, GPS"] --> D
    I[":app di<br/>módulos Hilt"] --> A
    I --> D
```

- **`:domain`**: Kotlin puro. Modelos, motores de cálculo, casos de uso e interfaces de repositorio.
- **`:app` / `data`**: implementa las interfaces del dominio.
- **`:app` / `presentation`**: pantallas y ViewModels. Nunca importa `data`.
- **`:app` / `di`**: único punto que conoce a la vez las interfaces y sus implementaciones.

### Árbol de directorios

La raíz de paquetes es `io.github.danix29.irontier`.

```text
IronTier/
├── .github/workflows/android-ci.yml   Tests + APK en cada push
├── gradle/libs.versions.toml          Única fuente de versiones
├── domain/                            Módulo Kotlin/JVM
│   └── src/
│       ├── main/kotlin/…/domain/
│       │   ├── model/                 Músculos, perfil, ejercicios, series, estándares
│       │   ├── catalog/               Ejercicios y movilidad precargados
│       │   ├── tier/                  1RM, índice de fuerza, cálculo de rango
│       │   ├── recovery/              Fatiga por músculo, ventana de 48-72 h
│       │   ├── routine/               Volumen, generador, progresión, calentamiento
│       │   ├── nutrition/             TMB, TDEE, macros
│       │   ├── checkin/               Verificación de ubicación; interfaces de GPS y compresión
│       │   ├── session/               Inicio, sesión activa e interfaz del temporizador
│       │   ├── settings/              Ajustes de entrenamiento
│       │   ├── backup/                Resultados de exportar e importar
│       │   ├── repository/            Interfaces que implementa data
│       │   └── usecase/               Mapa anatómico y plan semanal
│       ├── test/kotlin/…/domain/      Tests JUnit 5
│       └── testFixtures/kotlin/…/     Repositorios en memoria, compartidos con :app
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
        │       ├── nutrition/         Calorías y macros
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

`.github/workflows/android-ci.yml` ejecuta `testDebugUnitTest` y `assembleDebug` en cada push y sube el APK como artefacto `irontier-debug-apk`.
