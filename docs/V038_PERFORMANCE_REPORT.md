# HabitVault v0.38 — Testing & Build Performance Report

## 1. Comparison vs Previous Milestone (`v0.37.1` -> `v0.38`)
| Metric | `v0.37.1` | `v0.38` | Delta |
| :--- | :---: | :---: | :---: |
| Test Suites | 34 | **36** | +2 (`HabitVaultComposeUiTest`, `FinancialIntegrityEdgeCaseTest`) |
| Total Tests Executed | 158 | **169** | +11 |
| Passed / Failed / Skipped | 158 / 0 / 0 | **169 / 0 / 0** | +11 passed, 0 failed, 0 skipped |
| Unit / Integration / Migration | 158 | **160** | +2 (`FinancialIntegrityEdgeCaseTest`) |
| Compose UI (Robolectric SDK 35) | 0 | **9** | +9 (`HabitVaultComposeUiTest`) |
| Sum of Test Class Times | 26.47s | **17.30s** | -9.17s (warm JVM/Gradle cache) |
| Lint Errors / Warnings | 0 / 122 | **0 / 122** | Unchanged (0 errors) |
| Local `--profile` Wall Time | 2m 15.98s | **1m 1.63s** | -1m 14.35s (incremental cache hit) |
| Debug APK Size | — | **16,584,133 bytes** | `app/build/outputs/apk/debug/app-debug.apk` |

## 2. Gradle `--profile` Phase Breakdown (`profile-2026-12-30-17-21-58.html`)
- **Total Build Time:** `1m1.63s`
- **Startup:** `3.536s`
- **Settings & buildSrc:** `1.090s`
- **Loading Projects:** `0.315s`
- **Configuring Projects:** `3.517s`
- **Dependency Resolution:** `1.080s`
- **Task Execution (cumulative):** `50.997s`
  - `:app:lintAnalyzeDebugUnitTest`: `27.613s` *(largest bottleneck)*
  - `:app:testDebugUnitTest`: `20.125s`
  - `:app:lintReportDebug`: `0.698s`
  - `:app:checkDebugAarMetadata`: `0.479s`
  - `:app:lintAnalyzeDebug`: `0.322s` (cached)
  - `:app:kspDebugUnitTestKotlin`: `0.194s`
  - `:app:compileDebugKotlin`: `0.184s` (cached)

## 3. Slowest 10 Test Classes (`v0.38`)
1. `AdvancedHabitTrackingTest` — `5.372s` (6 tests)
2. `HabitVaultComposeUiTest` — `3.416s` (9 tests)
3. `HabitVaultMigrationTest` — `0.872s` (8 tests)
4. `AppUpdateManagerTest` — `0.750s` (6 tests)
5. `ActionableReminderTest` — `0.583s` (8 tests)
6. `WidgetCompletionAndRefreshTest` — `0.575s` (10 tests)
7. `HabitVaultWidgetLayoutTest` — `0.544s` (3 tests)
8. `DemoModeAndAiTest` — `0.525s` (5 tests)
9. `DetectionTestLabTest` — `0.505s` (1 test)
10. `HabitDatabaseAndRepositoryTest` — `0.451s` (5 tests)

## 4. Slowest 10 Individual Test Cases (`v0.38`)
1. `AdvancedHabitTrackingTest.timerStorePersistsStartPauseResumeAndStopAcrossInstances` — `4.526s`
2. `HabitVaultComposeUiTest.habitsScreenRendersEmptyStateAndSwitchesToRoutinesTab` — `1.676s` *(first Compose/Robolectric UI rule init)*
3. `HabitVaultComposeUiTest.moneyVaultTransactionDialogValidatesInvalidAmountAndSavesValidExpense` — `0.668s`
4. `DetectionTestLabTest.allTestLabScenariosPassAndNeverTouchRealDatabaseOrDiagnostics` — `0.505s`
5. `AppUpdateManagerTest.preventsDuplicateSimultaneousChecksAndRespectsDismissalUntilManualOrNewTag` — `0.469s`
6. `HabitVaultWidgetLayoutTest.nightModeResolvesDarkWidgetColorsAndPreviewLayoutInflatesCleanly` — `0.448s`
7. `AdvancedHabitTrackingTest.rejectsEntriesForInvalidValuesNonexistentArchivedAndFutureStartHabits` — `0.390s`
8. `TestCentreTest.allAutomatedDiagnosticsRunIsolatedWithoutMutatingRealDatabase` — `0.345s`
9. `DemoModeAndAiTest.demoDataLoadsIdempotentlyWithoutFutureDatesOrRemindersAndPreservesGenuineRecords` — `0.215s`
10. `HabitVaultComposeUiTest.settingsShowsTestCentreAndTestCentreScreenSwitchesTabsAndUpdatesManualStatus` — `0.214s`

## 5. Bottleneck Summary
Android Lint (`:app:lintAnalyzeDebugUnitTest` + `:app:lintAnalyzeDebug`) remains the dominant build-time consumer (~54% of task time even when `lintAnalyzeDebug` is cached), while all 169 unit + Robolectric Compose UI tests execute in `20.125s` total (`17.30s` class sum).
