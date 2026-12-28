<p align="center"><a href="README.md">🇪🇸 Español</a> · 🇬🇧 <b>English</b></p>

<div align="center">

<img src="docs/screenshots/hero-banner.png" alt="IronTier — Every muscle has its rank" width="100%" />

<br />

# IronTier

**Native Android strength-training app, with an installable web companion (PWA) for iPhone.**<br />
Faceted-gem anatomical muscle rank map, 100-rule deterministic coach, gym crowd forecasting, nutrition diary with scalable recipes, and optional social challenges with zero ads and zero trackers.

<p>
  <a href="https://github.com/Danix29/IronTier/actions/workflows/android-ci.yml"><img src="https://github.com/Danix29/IronTier/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" /></a>
  <a href="https://github.com/Danix29/IronTier/actions/workflows/backend-ci.yml"><img src="https://github.com/Danix29/IronTier/actions/workflows/backend-ci.yml/badge.svg" alt="Backend CI" /></a>
  <img src="https://img.shields.io/badge/version-0.3.0-45C7B4?style=flat&labelColor=161616" alt="Version 0.3.0" />
  <img src="https://img.shields.io/badge/Android-8%2B%20(API%2026)-55C271?style=flat&labelColor=161616" alt="Android 8+" />
  <img src="https://img.shields.io/badge/iPhone-PWA%20Offline-5CA8F0?style=flat&labelColor=161616" alt="iPhone PWA" />
  <img src="https://img.shields.io/badge/telemetry-0%20trackers-F1EDE4?style=flat&labelColor=161616" alt="0 trackers" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-45C7B4?style=flat&labelColor=161616" alt="License MIT" /></a>
</p>

<p>
  <a href="#a-look-inside-irontier">Screenshots</a> ·
  <a href="#what-makes-irontier-different">Features</a> ·
  <a href="#download-or-try">Install</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#development-and-builds">Development</a>
</p>

</div>

---

## A look inside IronTier

| Muscle rank map | Recovery view | Workout plan | Active session |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/body-tiers.png" alt="Muscle rank map" width="190" /> | <img src="docs/screenshots/body-recovery.png" alt="Muscle recovery" width="190" /> | <img src="docs/screenshots/train-plan.png" alt="Workout plan" width="190" /> | <img src="docs/screenshots/session-active.png" alt="Active workout session" width="190" /> |

| Nutrition diary | Scalable recipes | Social circle | Versus duels |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/nutrition-diary.png" alt="Nutrition diary" width="190" /> | <img src="docs/screenshots/nutrition-recipes.png" alt="Scalable recipes" width="190" /> | <img src="docs/screenshots/circle-feed.png" alt="Social circle feed" width="190" /> | <img src="docs/screenshots/versus-duel.png" alt="Versus duel" width="190" /> |

---

## What makes IronTier different

- **Faceted-gem anatomical map & recovery:** tracks strength tiers and fatigue per muscle group so you know what to train next.
- **100-rule deterministic coach:** local, explainable programming and progression adjustments with no paid LLM dependency and no black-box cloud calls.
- **Gym crowd forecast:** anticipates peak hours from your gym history.
- **Nutrition diary & scalable recipes:** quick logging and portion scaling aligned with your training goals.
- **Optional social circle & Versus duels:** compete cleanly with friends via the Cloudflare Workers backend while keeping personal logs local-first.
- **Android native + iPhone PWA:** Kotlin/Compose app backed by Room, plus an offline-ready web bundle in `web/`.

---

## Download or try

- **Latest release:** check [GitHub Releases](https://github.com/Danix29/IronTier/releases/latest) for tagged builds (`v0.3.0`).
- **Build from source:** see [Development and builds](#development-and-builds) below.

---

## Privacy, battery & data invariants

- **Offline-first:** core training, progression, recovery, and nutrition features run locally on-device with Room.
- **Zero ads, zero trackers:** no third-party analytics SDKs.
- **Strict module separation:** pure Kotlin business rules live in `:domain`, making them deterministic and unit-testable.

---

## Architecture

```mermaid
flowchart TB
    subgraph Client["Clients"]
        A["Android App (:app)<br/>Kotlin · Jetpack Compose · AGSL"]
        W["iPhone / Web PWA (web/)<br/>Offline-first bundle"]
    end
    subgraph Core["Shared Logic"]
        D[":domain<br/>Pure Kotlin rules & 100-rule coach"]
        DB["Room Database<br/>Local-first storage"]
    end
    subgraph Sync["Optional Backend"]
        CF["Cloudflare Workers (backend/)<br/>Social circle & Versus duels"]
    end
    A --> D
    A --> DB
    A -. optional sync .-> CF
    W -. optional sync .-> CF
```

---

## Development and builds

```bash
# Android unit tests and debug build
./gradlew testDebugUnitTest assembleDebug

# Check code & dependencies
./gradlew check
```

See the full technical documentation (in Spanish) in [`docs/`](docs/):
- [`docs/dominio.md`](docs/dominio.md) · [`docs/datos.md`](docs/datos.md) · [`docs/interfaz.md`](docs/interfaz.md) · [`docs/backend.md`](docs/backend.md) · [`docs/web.md`](docs/web.md) · [`docs/gimnasio.md`](docs/gimnasio.md) · [`docs/release.md`](docs/release.md)

---

## License

- **Source code:** licensed under the [MIT License](LICENSE).
- **Third-party fonts:** *Big Shoulders* and *Instrument Sans* are distributed under the **SIL Open Font License** (see [`licenses/`](licenses/)).
