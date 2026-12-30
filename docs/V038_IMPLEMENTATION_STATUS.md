# HabitVault v0.38 / v0.38.1 — Resumable Implementation Status

- **Current Branch:** `main`
- **Latest Published Baseline Tag:** `v0.38` (`versionCode = 38000`, commit `e648cf8`)
- **Target Patch Release:** `v0.38.1` (`versionCode = 38001`, preserves `v0.38` without overwriting)
- **Room Schema Version:** `v9` (unchanged)
- **Permanent Release Signing:** `aeda07345d7de96fbbb99e08cae848c3393d4197fd573b3532b6fcac605481b0`

## Completed Work
1. **v0.38 Core Quality & UI Testing (`e648cf8`, shipped):**
   - Added `HabitVaultComposeUiTest` (9/9 Robolectric Compose UI tests on existing Compose BOM `2025.10.00`).
   - Added `FinancialIntegrityEdgeCaseTest` (money formatting overflow/decimals + recurring `onResume` idempotency, month-end clamping, paused/future-only edits).
   - Added recurring auto-post policy notice in `MoneyVaultScreen.kt` (`DEF-6` closed).
   - Created `V038_TEST_CASE_MATRIX.md`, `V038_UI_TESTING.md`, `V038_RECURRING_TRANSACTION_AUDIT.md`, `V038_DATABASE_AUDIT.md`, `V038_DEVICE_COMPATIBILITY.md`, `V038_PERFORMANCE_REPORT.md`, `V038_RELEASE_NOTES.md`, and updated `DEFECT_REGISTER.md`.
2. **Mandatory Update Notification & Workstream I Optimization (`v0.38.1`):**
   - Updated `strings.xml` and `UpdateNotificationHelper.kt` to exact channel `"HabitVault App Updates"` (`IMPORTANCE_DEFAULT`), title `"New version available for update!"`, and body `"HabitVault v{LATEST_VERSION} is now available.\nUpdate to get the latest improvements and fixes."`.
   - Added `SemanticVersion.toVersionCode()` and `UpdateConstants.REMINDER_COOLDOWN_MILLIS` (`72h`) in `AppUpdateModels.kt`.
   - Added `dismissedAtEpochMillis` and `clearUpdatePromptState()` in `UpdatePreferencesStore.kt`.
   - Updated `AppUpdateManager.kt`: enabled notifications in `checkIfDue`, added `versionCode` guard (`releaseVersionCode <= installedCode`), 72h `Later` cooldown, and post-upgrade notification/state cleanup in `confirmInstalledVersionOnLaunch()` even when installed externally.
   - Added 2 new tests in `AppUpdateManagerTest.kt` and documented in `docs/V038_AUTO_UPDATE_NOTIFICATION.md`.

## Files Modified in Current Patch
- `app/src/main/res/values/strings.xml`
- `app/src/main/java/com/habitvault/app/data/update/UpdateNotificationHelper.kt`
- `app/src/main/java/com/habitvault/app/data/update/UpdatePreferencesStore.kt`
- `app/src/main/java/com/habitvault/app/data/update/AppUpdateManager.kt`
- `app/src/main/java/com/habitvault/app/domain/update/AppUpdateModels.kt`
- `app/src/test/java/com/habitvault/app/data/update/AppUpdateManagerTest.kt`
- `docs/V038_AUTO_UPDATE_NOTIFICATION.md`
- `docs/V038_IMPLEMENTATION_STATUS.md`

## Tests Executed & Current Results
- **Targeted Update Run:** `AppUpdateManagerTest` + `UpdateParserAndPolicyTest` — **PASS** (`59s`, 16/31 tasks executed, 15 up-to-date).
- **Full Milestone Gate:** `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --no-daemon --profile` — **PASS** (`2m 6.89s`, `36` suites / `171` tests / `171` passed / `0` failed / `0` skipped, `19.86s` class sum, `0` lint errors / `124` warnings).
- **Physical Samsung Galaxy S24 Checks:** `NOT_RUN` (no attached device/emulator).

## Known Defects
- `DEF-5` (Mitigated): On-device `androidTest` Espresso not run; 9 Robolectric Compose UI tests pass.
- `DEF-7` (Open - User QA): Physical Samsung Galaxy S24 post-release smoke & update notification checks (`UPD-S24-01..05`) remain `NOT_RUN` until executed on device.

## Next Exact Task
Commit `v0.38.1` changes, tag `v0.38.1`, push to `origin`, and verify the GitHub Actions release workflow + `HabitVault-v0.38.1.apk` asset.
