# ArrowFlow E2E Test Suite (`e2e-tests/`)

Opaque-box, requirement-driven End-to-End verification harness covering all 23 features (`F01`–`F23`) across Tiers 1–4 (`295` specified cases, aligned with `Design System (Short)`).

## 1. 4-Layer Architecture

| Layer | Gradle Module / Path | Scope |
|---|---|---|
| Layer 1 | `:e2e-tests:jvm-core` | Pure-JVM (`arrowflow.kotlin.jvm`, zero `android.*`/`androidx.*`): `F01`–`F09`, `core/common`, `tools/levelbake` CLI subprocesses, UI v2 pure geometry/gap (`>= 0.20c` across 1,000 generated levels), and Tier 3 pure-JVM combinations. |
| Layer 2a | `:e2e-tests:server-api` (`contractTest`) | Docker-free Ktor embedded `testApplication` contract tests (`@Tag("ktor-embedded")`). |
| Layer 2b | `:e2e-tests:server-api` (`integrationTest`) | PostgreSQL + Redis Testcontainers and 500 sub/sec load harness (`@Tag("testcontainers", "load")`). |
| Layer 3 | `:e2e-tests:android-app` | Headless JVM Robolectric + Compose UI Test + Roborazzi 8 golden screenshots (`isReturnDefaultValues = false`, JUnit 4). |
| Layer 4 | `e2e-tests/journeys/` & `e2e-tests/scripts/` | `android` CLI Journey XMLs (`<journey><description><actions><action>`) and Windows PowerShell runners/artifact verifiers. |

## 2. Phased Landing (`B1`..`B4`)

- **Wave B1**: Gradle wiring, `VerifyModuleBoundariesTask` pure-JVM split, `fixtures/`, `journeys/*.xml`, `scripts/`, `F01`/M1 compliance, `core/common`, `ServerShellContractSmokeTest`, and `M1DesignSystemV2Test` (public `core/designsystem` APIs).
- **Wave B2**: `:e2e-tests:jvm-core` full `F02`–`F09` suite + `tools/levelbake` CLI subprocess tests + `Tier3JvmPairwiseTest` + `UiV2GeometryGapPropertyTest` (`1,000` levels).
- **Wave B3a / B3b**: `:e2e-tests:server-api` (post-M3) and `:e2e-tests:android-app` data/monetization (post-M4).
- **Wave B4**: `:e2e-tests:android-app` UI/a11y/l10n/8 Roborazzi goldens/32-screen audit + release APK & live journeys (post-M5/M6/M7).

## 3. Windows Environment Setup & Disk Guard

```powershell
$env:JAVA_HOME = "C:\Users\prate\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2"
$env:ANDROID_HOME = "C:\Users\prate\AppData\Local\Android\Sdk"
powershell -ExecutionPolicy Bypass -File e2e-tests\scripts\run_e2e.ps1 -Layer all
```

- **Disk Guard**: `run_e2e.ps1` and `verify_release_artifacts.ps1` verify `C:\` has `>= 4.0 GB` free before running Gradle/Docker/Emulator stages.
- **Gradle Caps**: `--max-workers=4 -Dorg.gradle.jvmargs="-Xmx2048m -XX:MaxMetaspaceSize=512m" --no-daemon`.
- **Honest Status Semantics**:
  - `PASS`: Executed and all assertions passed.
  - `FAIL`: Executed and at least one assertion/command failed.
  - `BLOCKED_ENV`: Precondition missing on host (e.g., Docker daemon stopped, `0` AVDs/devices, or `< 4.0 GB` free disk) — never reported as `PASS`.
  - `NOT_RUN`: Intentionally excluded by `-Layer` filter or build flag (`-Pe2eSkip=true`).

## 4. Fixture & Spec-Alignment Notes

- **`FIX-LVL-250-EXPERT` Minimum Fill Floor**: Because every valid `Arrow` has `cells.size >= 2`, `250` non-overlapping arrows on a `24x24` (`576`-cell) board occupy at least `500` cells (`500 / 576 = 86.8%` minimum fill). `FIX-LVL-250-EXPERT.json` therefore uses `250` valid solvable length-2 arrows at `86.8%` fill.
- **Expert `SawtoothCurve.targetFor(410)` Breather Alignment (§3.4)**: Per Master Build Spec §3.4, `BandSpec.kt` applies `BREATHER_DIP_DELTA` (`-6f`) at Expert every-10th level `410` (`isBreatherLevel(410) == true`, `isBossLevel(410) == false`, `targetFor(410) < targetFor(409)`) as well as `405` (`targetFor(405) < targetFor(404)`), verified by `T1-F08-04`.
