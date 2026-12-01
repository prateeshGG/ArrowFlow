# ArrowFlow Architecture

**Status:** Active (Milestone M1 / `WS-0`)  
**Target Platform:** Android (`minSdk = 24`, `compileSdk = 37`, `targetSdk = 36`) + Pure-JVM (`server`, `tools/levelbake`)

---

## 1. Module Dependency Graph

ArrowFlow uses a strict multi-module Gradle build (`build-logic` + 18 subprojects) designed so core puzzle physics, procedural generation, and domain utilities run identically on Android devices, the Ktor backend server, and the offline level-baking CLI.

```text
                        +-------------------+
                        |       :app        |
                        +---------+---------+
                                  |
          +-----------------------+-----------------------+
          |                                               |
          v                                               v
+-------------------+                           +-------------------+
|    :feature:*     |  (7 independent features) |     :server       |
| home, game, daily |                           | (Ktor / CloudRun) |
| leaderboard, shop |                           +---------+---------+
| settings,         |                                     |
| onboarding        |                                     |
+---------+---------+                                     |
          |  (ONLY :core:* allowed;                       |
          |   ZERO feature -> feature deps)               |
          v                                               v
+-----------------------------------+           +-------------------+
| Android :core:*                   |           | :tools:levelbake  |
| :core:designsystem, :core:data,   |           | (Pure-JVM CLI)    |
| :core:ads, :core:billing,         |           +---------+---------+
| :core:analytics                   |                     |
+-----------------+-----------------+                     |
                  |                                       |
                  +-------------------+-------------------+
                                      |
                                      v
                +-------------------------------------------+
                | Pure-Kotlin / JVM Core (ZERO android.*)   |
                |   :core:levelgen  --->  :core:engine      |
                |   :core:common                            |
                +-------------------------------------------+
```

### Subproject Inventory

| Module | Plugin / Target | Direct Project Dependencies | Responsibility |
|---|---|---|---|
| `build-logic:convention` | `kotlin-dsl` | — | Convention plugins (`arrowflow.*`) |
| `:app` | Android Application + Compose + Hilt | All `:core:*` and `:feature:*` | `ArrowFlowApplication`, `MainActivity`, `NavHost`, Hilt bindings, EN/HI merged resources, Baseline Profile consumer |
| `:core:engine` | Pure Kotlin/JVM | None | `Dir`, `Cell`, `Arrow`, `Level`, `GameState`, `ReplayValidator`, JSON serialization |
| `:core:levelgen` | Pure Kotlin/JVM | `:core:engine` | `SplitMix64`/`PCG32`, `ReverseConstructor`, `DifficultyScorer`, `SawtoothCurve`, `BakedLevelCatalog` |
| `:core:common` | Pure Kotlin/JVM (`+ testFixtures`) | None | `TimeProvider`, `DispatcherProvider`, `AppResult`/`AppError`, `ProfanityFilter`, `DeepLinkParser` |
| `:core:designsystem` | Android Library + Compose | `:core:engine` | Authoritative `Design System (Short)` tokens (Classic Paper `#FBF7F2` default + `Midnight` `#14182B`, `Sunset`, `Forest`, `Ocean`, `Mono` via `ArrowFlowTheme`), Fredoka + Inter typography (`tnum`, `>= 14.sp`), `16dp`/`24dp`/`28dp` radii, components (`CandyButton`, `RoundIconButton`, `LevelPill`, `HeartsRow`, `CoinPill`, `StarRating`, `GlassCard`, 4-tab `GameTabBar`, `ArrowFlowDialog`/`Sheet`, `StatChip`, `ArrowBoard`), colorblind high-luminance palette + 6 `ArrowLinePattern` + 6 `ArrowTailMark` cues |
| `:core:data` | Android Library + Hilt | `:core:engine`, `:core:levelgen`, `:core:common` | Room DB, DataStore, Ktor HTTP client, WorkManager offline queue & sync |
| `:core:ads` | Android Library + Hilt | `:core:common`, `:core:analytics` | `AdsManager`, AdMob, Google UMP, interstitial frequency policy, fake adapter |
| `:core:billing` | Android Library + Hilt | `:core:common`, `:core:analytics` | `BillingManager`, Play Billing, entitlements, coin economy, fake adapter |
| `:core:analytics` | Android Library + Hilt | `:core:common` | `AnalyticsTracker` (19 events), `RemoteConfigProvider`, A/B hooks, kill switches |
| `:feature:home` | Android Library + Compose + Hilt | `:core:common`, `:core:designsystem`, `:core:data`, `:core:ads`, `:core:analytics` | Home screen & sawtooth level map |
| `:feature:game` | Android Library + Compose + Hilt | `:core:engine`, `:core:levelgen`, `:core:common`, `:core:designsystem`, `:core:data`, `:core:ads`, `:core:analytics` | `BoardRenderer` (`ComposeCanvasBoardRenderer` default + `SurfaceView` fallback), gestures, HUD, dialogs |
| `:feature:daily` | Android Library + Compose + Hilt | `:core:engine`, `:core:levelgen`, `:core:common`, `:core:designsystem`, `:core:data`, `:core:ads`, `:core:analytics` | Daily challenge, server countdown, streaks, calendar |
| `:feature:leaderboard` | Android Library + Compose + Hilt | `:core:common`, `:core:designsystem`, `:core:data`, `:core:analytics` | Global/Country/Friends/All-Time tabs, around-me view, invites, report flow |
| `:feature:shop` | Android Library + Compose + Hilt | `:core:common`, `:core:designsystem`, `:core:billing`, `:core:data`, `:core:analytics` | Storefront, Starter Pack, Remove Ads, consumables, Restore Purchases |
| `:feature:settings` | Android Library + Compose + Hilt | `:core:common`, `:core:designsystem`, `:core:data`, `:core:analytics` | Preferences, EN/HI switcher, accessibility toggles, OSS licenses, account deletion |
| `:feature:onboarding` | Android Library + Compose + Hilt | `:core:engine`, `:core:levelgen`, `:core:common`, `:core:designsystem`, `:core:data`, `:core:ads`, `:core:analytics` | Splash (<10s to playable), 13+ age gate, UMP consent trigger, tutorial levels 1–3 |
| `:server` | Pure Kotlin/JVM (`application`) | `:core:engine`, `:core:levelgen`, `:core:common` | Ktor `/v1` REST API, Postgres, Redis, server replay validation |
| `:tools:levelbake` | Pure Kotlin/JVM (`application`) | `:core:engine`, `:core:levelgen`, `:core:common` | CLI baking levels 1–100, greedy solver, 100k fuzzing, difficulty calibration report |

### Automated Boundary Enforcement (`verifyModuleBoundaries`)

Root `build.gradle.kts` exposes the configuration-cache-safe `verifyModuleBoundaries` task (run in CI on every commit):
1. `:core:engine`, `:core:levelgen`, and `:core:common` must have zero `android.*`, `androidx.*`, or `com.android.*` dependencies and zero `import android.` / `import androidx.` lines across all `.kt`/`.java` files.
2. `:core:engine` must never depend on `:core:levelgen`.
3. Every `:feature:*` module may depend **only** on `:core:*` modules (zero `feature -> feature` dependencies).
4. `:server` and `:tools:levelbake` must depend **only** on pure-JVM modules (`:core:engine`, `:core:levelgen`, `:core:common`).

---

## 2. Pure-Kotlin Sharing (`core/engine`, `core/levelgen`, `core/common`)

- **Android Client (`:feature:game`, `:feature:daily`, `:feature:onboarding`, `:core:data`):** Runs `GameState` at 60 fps locally with zero network dependency, generates infinite levels beyond level 100 deterministically from seed, and shares `ProfanityFilter` & `DeepLinkParser`.
- **Ktor Server (`:server`):** Imports `core/engine` (`ReplayValidator`, `GameState`) and `core/levelgen` (`LevelGenerator`) directly. When a client submits a daily challenge tap log (`POST /v1/daily/submit`), the server reconstructs the exact daily level from `(dateUtc, seed)` and replays every `(tMs, arrowId)` tap deterministically to compute authoritative score, mistakes, moves, and `replayHash`, rejecting tampered or implausible (`<120 ms` interval) runs.
- **CLI (`:tools:levelbake`):** Imports `core/engine` and `core/levelgen` directly to bake levels 1–100 as a classpath JSON resource (`BakedLevelCatalog`) and verify solvability across 100k+ seeds.

---

## 3. Client MVI Unidirectional Data Flow

Each feature module follows strict Model-View-Intent (MVI):
- **State (`UiState`):** Immutable `@Immutable` data class exposed by `ViewModel` as `StateFlow<UiState>`, collected with `collectAsStateWithLifecycle()`.
- **Intent (`UiIntent`):** Sealed interface representing user actions (`TapArrow(id)`, `TapUndo`, `TapHint`, `SelectTab(...)`) dispatched via a single `onIntent(intent)` entry point.
- **Side Effects (`UiEffect`):** One-shot events (`PlaySound`, `TriggerHaptic`, `NavigateTo(...)`, `ShowSnackbar`) emitted via `Channel`/`SharedFlow`.
- **Renderer Abstraction (`ArrowBoard` in `:core:designsystem`):** Gameplay UI renders via `ArrowBoard` in `:core:designsystem` (implementing `Design System (Short) Critter Gates and ArrowFlow.md` Canvas geometry: `0.44f`/`0.50f` stroke, darker outline, soft shadow, colorblind `ArrowLinePattern` + `ArrowTailMark` directly from `:core:engine` cell paths without inventing geometry), while `:feature:game` wraps `BoardRenderer` (`ComposeCanvasBoardRenderer` default, with `SurfaceView`/`TextureView` fallback swappable without altering `GameState` or `GameViewModel`).
- **Authoritative Design System (`Design System (Short)` + 26 PNGs in `ArrowFlow/`):** All screens share `:core:designsystem` theme-agnostic tokens (`bg #FBF7F2`, `surface #FFFFFF`, `surfaceRaised #F5EFE7`, `boardPanel #FFFDFB`, `boardBorder #D9CBC2`, `textPrimary #2F2A2A`, `textMuted #5B4A4A`, `ctaPrimary #2E7E76`, `ctaReward #F8AE50`, `ctaInfo #3C6E9F`, `danger #C93B38`, `star #FFC233` Classic Paper default + `Midnight` `#14182B`, `Sunset`, `Forest`, `Ocean`, `Mono`), 4-tab `GameTabBar`, and shared component library.

---

## 4. Backend Architecture (Ktor + PostgreSQL + Redis)

- **Compute:** Stateless Kotlin Ktor (`Netty`) service packaged via Docker for Google Cloud Run (`min-instances = 0` in dev, `>= 1` in prod).
- **Primary Database (PostgreSQL / Cloud SQL):** Authoritative storage across 6 core tables (`users`, `progress`, `daily_challenges`, `daily_submissions`, `friend_edges`, `purchases`) managed via Flyway migrations.
- **Leaderboard & Cache (Redis / Memorystore):**
  - Sorted sets `lb:daily:{yyyy-mm-dd}` (35-day TTL) and `lb:alltime` for `O(log N)` global/around-me ranking.
  - 60-second short-lived read caches for top-50 views.
  - Full Redis rebuild capability directly from PostgreSQL `daily_submissions` / `progress` tables on cache loss.
- **Security & Anti-Cheat:** Firebase Auth ID token verification (`Authorization: Bearer`), Google Play Integrity API token check (`X-Play-Integrity-Token`) on score submit & billing verify, deterministic `ReplayValidator` scoring, tap-timing plausibility checks, and per-UID/IP rate limiting.

---

## 5. Fake-Adapter & Testability Strategy

All non-deterministic or external SDK boundaries sit behind Kotlin interfaces with deterministic fake/debug implementations used in unit tests, Robolectric UI tests, and local builds lacking production credentials:

| Interface | Module | Production Implementation | Test / Local Fake Adapter |
|---|---|---|---|
| `TimeProvider` | `:core:common` | `SystemTimeProvider` (plus Android `elapsedRealtime`) | `FakeTimeProvider` (`testFixtures`) |
| `DispatcherProvider` | `:core:common` | `DefaultDispatcherProvider` | `TestDispatcherProvider` (`testFixtures`) |
| `DeterministicRng` | `:core:levelgen` | `SplitMix64` / `PCG32` | Seeded `SplitMix64` / `PCG32` |
| `AdsManager` | `:core:ads` | AdMob + Google UMP SDK | `FakeAdsManager` |
| `BillingManager` | `:core:billing` | Google Play Billing Library | `FakeBillingManager` |
| `AnalyticsTracker` | `:core:analytics` | Firebase Analytics | `FakeAnalyticsTracker` |
| `RemoteConfigProvider` | `:core:analytics` | Firebase Remote Config | `FakeRemoteConfigProvider` |
| `AuthVerifier` / `PlayIntegrityVerifier` | `:server` | Firebase Admin SDK / Play Integrity API | Deterministic test verifiers |
