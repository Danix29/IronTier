<div align="center">

[![Español](https://img.shields.io/badge/Idioma-Espa%C3%B1ol-161616?style=flat-square)](README.md) [![English](https://img.shields.io/badge/Language-English-45C7B4?style=flat-square&labelColor=161616)](README.en.md)

</div>

<div align="center">

<img src="docs/screenshots/hero-banner.png" alt="IronTier — Every muscle has its rank" width="100%" />

<br />

# IronTier

**Native Android strength-training app, with an installable web companion (PWA) for iPhone.**<br />
Faceted-gem anatomical muscle rank map, 100-rule deterministic coach, gym crowd forecasting, nutrition diary with scaled recipes, and optional passwordless social mode.

<p>
  <a href="https://github.com/Danix29/IronTier/actions/workflows/android-ci.yml"><img src="https://github.com/Danix29/IronTier/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" /></a>
  <a href="https://github.com/Danix29/IronTier/actions/workflows/backend-ci.yml"><img src="https://github.com/Danix29/IronTier/actions/workflows/backend-ci.yml/badge.svg" alt="Backend &amp; Web CI" /></a>
  <img src="https://img.shields.io/badge/version-0.3.0-45C7B4?style=flat&labelColor=161616" alt="Version 0.3.0" />
  <img src="https://img.shields.io/badge/Android-8%2B%20(API%2026)-55C271?style=flat&labelColor=161616" alt="Android 8+" />
  <img src="https://img.shields.io/badge/iPhone-PWA%20Offline-5CA8F0?style=flat&labelColor=161616" alt="iPhone PWA" />
  <img src="https://img.shields.io/badge/telemetry-0%20trackers-F1EDE4?style=flat&labelColor=161616" alt="0 trackers" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-45C7B4?style=flat&labelColor=161616" alt="License MIT" /></a>
</p>

<p>
  <a href="#-a-look-inside-irontier">Screenshots</a> ·
  <a href="#-what-makes-irontier-different">Features</a> ·
  <a href="#-faceted-gem-muscle-map-and-recovery">Tiers</a> ·
  <a href="#-download-or-try">Install</a> ·
  <a href="#-privacy-battery--data-invariants">Guarantees</a> ·
  <a href="#-architecture">Architecture</a> ·
  <a href="#-development-and-builds">Build</a>
</p>

</div>

> [!NOTE]
> **Current status:** **v0.3.0**, signed and [published](https://github.com/Danix29/IronTier/releases/latest). Introduces live background veining and subtle motion, and includes everything from unpublished v0.2.0.<br />
> IronTier works **100% offline**, with no account, no ads, and no subscriptions. Social challenges are optional and **turned off by default**.

---

## 📸 A look inside IronTier

Real captures rendered directly from the app's Jetpack Compose screens (*chalk on pure AMOLED black `#000000`*).

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/body-tiers.png" alt="Anatomical map with faceted gems and ranks" width="205" /><br />
      <strong>Gems &amp; Ranks</strong><br />
      <sub>15 muscle groups carved from <em>Bronze</em> to <em>Legend</em> with an AGSL shader and zero idle redraws.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/body-recovery.png" alt="Thermal muscle recovery map" width="205" /><br />
      <strong>48–72 h Recovery</strong><br />
      <sub>Linear fatigue decay based on dose and proximity to failure so you know what is ready today.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/train-plan.png" alt="Daily workout plan and crowd forecast" width="205" /><br />
      <strong>Plan + Crowd Forecast</strong><br />
      <sub>Hourly occupancy forecast for your gym and one-tap adaptation for peak hours.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/session-active.png" alt="Active workout session with plate math and ghost duel" width="205" /><br />
      <strong>Session + Ghost Duel</strong><br />
      <sub>Exact plate breakdown per side, live machine substitutes, and offline friend ghost duels.</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/nutrition-diary.png" alt="Calories, macros and water diary" width="205" /><br />
      <strong>Diary &amp; Macros</strong><br />
      <sub>Remaining calories, protein, carbs, fats, and quick water intake tracking in liters.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/nutrition-recipes.png" alt="Recipes scaled to remaining macros" width="205" /><br />
      <strong>Scaled Recipes</strong><br />
      <sub>Everyday supermarket meals recalculated to the exact gram for what you still need today.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/circle-feed.png" alt="Friend circle with weekly challenge and feed" width="205" /><br />
      <strong>Circle &amp; Challenge</strong><br />
      <sub>Weekly challenge targeting the group's weak point, verified sessions, and on-demand photos.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/versus-duel.png" alt="Muscle-by-muscle Versus duel against a friend" width="205" /><br />
      <strong>Versus Duel</strong><br />
      <sub>Muscle-by-muscle battle map showing the exact points required to claim the next tier.</sub>
    </td>
  </tr>
</table>

---

## ✨ What makes IronTier different

### 💎 Faceted-gem muscle map and recovery

Each of the **15 muscle groups** is rendered as a faceted gem matching its strength material. Facets are computed once per viewport size and cached in an offscreen layer: **0% idle redraws** with a single brief glint when tapped.

| Tier | Bronze | Silver | Gold | Platinum | Diamond | Ruby | Master | Legend |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| Color | ![#C47C48](https://img.shields.io/badge/%20-C47C48?style=flat-square) | ![#B4C0CD](https://img.shields.io/badge/%20-B4C0CD?style=flat-square) | ![#EDBB3A](https://img.shields.io/badge/%20-EDBB3A?style=flat-square) | ![#45C7B4](https://img.shields.io/badge/%20-45C7B4?style=flat-square) | ![#5CA8F0](https://img.shields.io/badge/%20-5CA8F0?style=flat-square) | ![#EA5273](https://img.shields.io/badge/%20-EA5273?style=flat-square) | ![#AC84F0](https://img.shields.io/badge/%20-AC84F0?style=flat-square) | ![#CBF25A](https://img.shields.io/badge/%20-CBF25A?style=flat-square) |
| Minimum score | `0.00` | `0.38` | `0.50` | `0.63` | `0.75` | `0.87` | `1.00` | `1.12` |

- **Evidence-based standards:** *Master* benchmarks are anchored to the 90th powerlifting percentile (van den Hoek et al., 2024; 809,986 records) and single-leg calf-raise medians (Hébert-Losier et al., 2017) with allometric scaling (exponent 2/3). Adding **body fat %** computes relative strength over lean mass.
- **Optional baseline marks:** log your best lifts on day one to visualize your ranks without skewing fatigue or weekly volume.
- **Continuous recovery heat map:** every session adds a fatigue dose between `0` and `1` that decays linearly across `48 h + 24 h × dose`.

### 🧠 Key subsystems at a glance

| Pillar | Highlights |
|---|---|
| **100-rule deterministic coach** | Adaptive 2–6 day splits (full body, upper/lower, PPL), double progression, automatic 10% deloads, warm-up ramps, exact plate breakdowns, tempo guidance, and **every single rule verified by `TraceabilityTest`**. |
| **Gym crowd forecasting** | Embedded editable profile (*Basic-Fit Calle Hilados*, Spain) with station capacity and hourly curve—no scraping. Scores today's routine (`Optimal`, `Moderate`, `Crowded`) and suggests substitutes not sharing a busy station. |
| **Verified check-in & Doze-safe rest** | CameraX captures straight to memory (zero gallery permission), compresses to WebP, and triggers a **single-shot GPS reading** (`getCurrentLocation()`), rejecting mock, stale (> 2 min), coarse (> 200 m), or distant (> 150 m) fixes. `AlarmRestTimer` schedules one `AlarmManager.setAlarmClock()` alarm—no foreground service or wake locks. |
| **Nutrition & scaled recipes** | Mifflin-St Jeor / Katch-McArdle BMR, safe floors for minors or low BMI, local food catalog, favorites, `+250 / +500 / +750 ml` hydration buttons, CSV export, and *What should I eat?* dynamic gram scaling. |
| **Optional social (off by default)** | Built on **Cloudflare Workers Free Tier** (D1 + KV + Durable Objects). Passwordless hybrid **Ed25519 + ML-DSA-44** (FIPS 204) keypair wrapped with Android Keystore AES-GCM, Versus duels, relative-strength crowns, weekly weak-point challenges, offline ghosts, ephemeral WebSocket rooms, and 48 h ≤ 60 KB EXIF-free WebP photos. |
| **Native Android + iPhone PWA** | `:web` compiles the **exact same `:domain` and `ViewModel` code** to JavaScript via Kotlin Multiplatform + Preact. `EngineReportTest` asserts **byte-for-byte parity** between JVM and JS (~320 KB compressed, offline-first). |

| Default privacy setting | Default | Effect |
|---|:---:|---|
| Hide exact body weight | **On** | Never uploaded; scores are rounded so weight cannot be inferred |
| Hide GPS coordinates | **On** | Only the verified check-in flag is shared |
| Share check-in photos | **Off** | EXIF-free WebP copy (≤ 60 KB) auto-deleted after 48 h |
| Invisible mode | **Off** | Stops uploads and hides your profile on the server |

---

## 📥 Download or try

| Platform | Access | Notes |
|---|---|---|
| **Android (8+ / API 26+)** | [Official download page](https://irontier-api.dani-del-nogal.workers.dev/) | Signed sideload APK (`dist/irontier.apk` on [GitHub Releases](https://github.com/Danix29/IronTier/releases/latest)). From v0.3.0 onward, the app [self-updates](docs/release.md#cómo-se-actualiza-la-app). |
| **iPhone (Safari PWA)** | [Open IronTier Web](https://irontier-api.dani-del-nogal.workers.dev/app/) | In Safari: *Share → Add to Home Screen*. Works offline after the first visit. |
| **Share from device** | *Settings → Share app* | Generates an offline QR pointing to the download page. |

> [!TIP]
> The iPhone web app omits camera/GPS check-in, social sync, and custom exercise editing; rest alerts play only while the app is foregrounded (iOS limitation). See [`docs/web.md`](docs/web.md).

---

## 🛡️ Privacy, battery & data invariants

Every change—human or automated—must keep these core invariants green in CI:

| Invariant | How it is enforced |
|---|---|
| **Zero network calls unless social is enabled** (except update checks) | `SocialSyncTest` asserts zero outbound requests without an account; update checks send no user data and can be turned off |
| **Zero trackers or extra permissions** | `verifyNetworkHygiene` fails the build if analytics, ads, Firebase, or unlisted permissions/components appear |
| **No cloud backup or data loss** | `android:allowBackup="false"`, explicit non-destructive Room migrations |
| **Pure domain & JVM/JS parity** | `DomainPurityTest` isolates `:domain`; `EngineReportTest` verifies byte-for-byte identical output in JVM and JS |
| **Zero idle redraws & AMOLED `#000000`** | Offscreen gem caching, `AmoledColorSchemeTest`, `TierColorTest` |
| **Single-shot GPS & no background polling** | `getCurrentLocation()` only; no `requestLocationUpdates()`, no periodic `WorkManager`, no foreground services |

---

## 🏗️ Architecture

Clean Architecture + MVVM. All dependencies point inward toward `:domain`.

```mermaid
flowchart LR
    P[":app presentation<br/>Compose + ViewModels"] --> D[":domain<br/>models, engines, interfaces"]
    A[":app data<br/>Room, DataStore, CameraX, GPS, OkHttp"] --> D
    A -. "social mode only" .-> W["/backend<br/>Worker, D1, KV, Durable Objects"]
    I[":app di<br/>Hilt modules"] --> A
    I --> D
    J[":web<br/>Preact + shared ViewModels"] --> D
    J -. "compiles shared code" .-> P
```

- **`:domain`** — pure Kotlin/JVM models, strength standards, 100-rule coach, nutrition, crowd model, social rules, and repository interfaces.
- **`:app` / `data`** — Room (versioned schemas & migrations), DataStore, CameraX, single-shot GPS, exact alarm timer, JSON/CSV backups, Ed25519 + ML-DSA-44 client over OkHttp.
- **`:app` / `presentation`** — Jetpack Compose screens and ViewModels (never imports `data`).
- **`:web`** — Kotlin Multiplatform (JS) + Preact + IndexedDB + Service Worker.
- **`/backend`** — Cloudflare Worker (TypeScript) using D1, KV (48 h WebP photos), and Durable Objects (live rooms).

---

## 🛠️ Development and builds

No Cloudflare account, API keys, secrets, or `google-services.json` are needed to build and test locally.

```bash
# Run Android unit tests, hygiene check, lint & debug APK (same as CI)
./gradlew testDebugUnitTest verifyNetworkHygiene lintDebug assembleDebug

# Fast pure-domain tests only
./gradlew :domain:test

# Build iPhone PWA bundle & check JVM/JS parity
./gradlew :web:bundle :web:jvmTest

# Backend tests (inside backend/, after npm ci)
npm test
```

<details>
<summary><strong>📚 Full technical documentation (in Spanish)</strong></summary>
<br />

| Document | Topic |
|---|---|
| [`docs/dominio.md`](docs/dominio.md) | Math model for strength tiers, recovery, volume, nutrition, and citations |
| [`docs/rutinas-100-mejoras.md`](docs/rutinas-100-mejoras.md) | Specification & traceability table for all 100 coach rules |
| [`docs/gimnasio.md`](docs/gimnasio.md) | Preloaded gym profile (`Basic-Fit Calle Hilados`) and crowd model |
| [`docs/interfaz.md`](docs/interfaz.md) | Visual system, gem anatomical map, check-in flow, and rest timer |
| [`docs/movimiento.md`](docs/movimiento.md) | Live background veining, chalk effects, motion budgets, and limits |
| [`docs/datos.md`](docs/datos.md) | Room schema, non-destructive migrations, JSON backups, and CSV export |
| [`docs/social.md`](docs/social.md) | Hybrid Ed25519 + ML-DSA-44 identity, sync, privacy toggles, duels, ghosts, and live rooms |
| [`docs/backend.md`](docs/backend.md) | Cloudflare Worker API, quotas, and deployment |
| [`docs/web.md`](docs/web.md) | Kotlin Multiplatform / Preact architecture for the iPhone web app |
| [`docs/audit-checklist-v0.3.md`](docs/audit-checklist-v0.3.md) | Key figures and audit checklist for v0.3.0 |
| [`docs/release.md`](docs/release.md) | RSA 4096 (v2/v3) signing, installation, and GitHub Releases publishing |

</details>

---

## 📄 License

- **Source code:** licensed under the **[MIT License](LICENSE)**.
- **Third-party fonts:** *Big Shoulders* and *Instrument Sans* are distributed under the **SIL Open Font License** (see [`licenses/`](licenses/)).
