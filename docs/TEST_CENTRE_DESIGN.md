# HabitVault — In-App Test Centre Design (`v0.37.1`)

## Purpose
Allow full on-device diagnostic execution and physical-device validation tracking directly on a Samsung Galaxy S24 — with **zero ADB**, **zero USB debugging**, and **zero risk to genuine user data**.

## Architecture
- `domain/testcentre/TestCentreModels.kt`: `TestCentreStatus` (`PASS`, `FAIL`, `WARNING`, `BLOCKED`, `NOT_RUN`, `MANUAL_REQUIRED`), `TestCentreCategory` (`A`–`H`), `DiagnosticTestCase`, `TestCentreResult`, `TestCentreSummary`, `DeviceValidationCheck`, and the 23 default manual checks.
- `data/testcentre/TestCentreEngine.kt`: Runs 24 automated diagnostics across Categories `A`–`H` with per-test timeout (`withTimeout`), `try/catch` crash isolation, cancellation support (`CancellationException` propagated cleanly), and disposable in-memory Room DBs for every write/CRUD test. Reuses `DetectionTestLabEngine` (36 scenarios) and `GitHubReleaseClient` directly without duplication.
- `data/testcentre/DeviceValidationStore.kt`: Lightweight `SharedPreferences` store for the 23 manual device checks (zero Room migration needed; stays **Room v9**). Never auto-marks manual checks `PASS`.
- `data/testcentre/DiagnosticReportExporter.kt`: Explicit user-triggered SAF export (`text/plain`). Strictly excludes SMS bodies, notification text, account numbers, transaction descriptions/amounts, and credentials, and defensively redacts token patterns.
- `presentation/testcentre/TestCentreViewModel.kt` + `TestCentreScreen.kt`: Navy Bento UI reachable via **Settings → Diagnostics → Test Centre**.

## Safety Guarantees
- Every CRUD/write diagnostic uses `Room.inMemoryDatabaseBuilder` and closes it inside `finally`.
- Real `habitvault.db` is accessed **read-only** only for health/schema/count checks.
- Live GitHub update diagnostic (`H2`) never automatically downloads or installs an APK.
