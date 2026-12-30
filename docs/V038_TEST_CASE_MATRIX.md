# HabitVault v0.38 — Comprehensive Test Case Matrix

Legend:
- **PASS**: Verified in automated suite (`169/169` passing in `v0.38` `testDebugUnitTest`).
- **NOT_RUN**: Requires physical Android device (Samsung Galaxy S24) or attached emulator; not executed in this environment.
- **PENDING_CI**: Release pipeline check executed during `v0.38` GitHub Actions release verification.

## 1. Application & Navigation (`APP-001` .. `APP-009`)
| ID | Scenario | Type | Verification | Status |
| :--- | :--- | :--- | :--- | :---: |
| APP-001 | App cold launch & DB init | Automated | `TestCentreTest` (`A1`) / `HabitDatabaseAndRepositoryTest` | PASS |
| APP-002 | Bottom navigation across 5 tabs | Automated (UI) | `HabitVaultComposeUiTest` (Dashboard/Habits/Money/Analytics/Settings) | PASS |
| APP-003 | Home Dashboard Navy Bento dark theme | Automated (UI) | `HabitVaultComposeUiTest.homeDashboardRendersNavyBentoHeroesHabitsAndTriggersActions` | PASS |
| APP-004 | Home Dashboard quick actions (`+ Expense`, `+ Income`, `TOTAL SAVINGS`) | Automated (UI) | `HabitVaultComposeUiTest.homeDashboardRendersNavyBentoHeroesHabitsAndTriggersActions` | PASS |
| APP-005 | Settings -> Test Centre entry | Automated (UI) | `HabitVaultComposeUiTest.settingsShowsTestCentreAndTestCentreScreenSwitchesTabsAndUpdatesManualStatus` | PASS |
| APP-006 | Test Centre automated status rendering | Automated (UI) | `HabitVaultComposeUiTest.testCentreScreenRendersStatusesAndManualDeviceChecklistUpdates` | PASS |
| APP-007 | Test Centre Device Validation manual toggle | Automated (UI) | `HabitVaultComposeUiTest.testCentreDeviceValidationTabAllowsManualStatusUpdate` | PASS |
| APP-008 | Demo Mode idempotent load & cleanup | Automated | `DemoModeAndAiTest` | PASS |
| APP-009 | Cold launch & navigation on physical S24 | Manual (S24) | Device Validation `dv_01` | NOT_RUN |

## 2. Habit Tracking & Routines (`HAB-001` .. `HAB-012`)
| ID | Scenario | Type | Verification | Status |
| :--- | :--- | :--- | :--- | :---: |
| HAB-001 | Habit creation, edit & retrieval | Automated | `HabitDatabaseAndRepositoryTest`, `TestCentreTest` | PASS |
| HAB-002 | Binary habit completion & undo | Automated | `HabitDatabaseAndRepositoryTest`, `HabitVaultComposeUiTest` | PASS |
| HAB-003 | Duplicate completion prevention | Automated | `HabitDatabaseAndRepositoryTest` | PASS |
| HAB-004 | Current & longest streak calculation | Automated | `HabitAnalyticsTest` | PASS |
| HAB-005 | Daily, selected-weekday & custom weekly schedules | Automated | `HabitAnalyticsTest` | PASS |
| HAB-006 | Numeric & duration incremental progress | Automated | `AdvancedHabitTrackingTest` | PASS |
| HAB-007 | Reject invalid/archived/future-start entries | Automated | `AdvancedHabitTrackingTest` | PASS |
| HAB-008 | Habit timer start/pause/resume/stop persistence | Automated | `AdvancedHabitTrackingTest` | PASS |
| HAB-009 | Habits empty state & Routines tab switch | Automated (UI) | `HabitVaultComposeUiTest.habitsScreenRendersEmptyStateAndSwitchesToRoutinesTab` | PASS |
| HAB-010 | Routine creation, ordering & completion | Automated | `RoutinePlannerTest` | PASS |
| HAB-011 | Archive/unarchive & analytics exclusion | Automated | `HabitAnalyticsVisualsTest` | PASS |
| HAB-012 | Habit & routine physical S24 walkthrough | Manual (S24) | Device Validation `dv_03`–`dv_05` | NOT_RUN |

## 3. Financial Management & Planning (`FIN-001` .. `FIN-030`)
| ID | Scenario | Type | Verification | Status |
| :--- | :--- | :--- | :--- | :---: |
| FIN-001 | Monthly income & expense totals | Automated | `FinanceModuleTest`, `FinancialIntelligenceTest` | PASS |
| FIN-002 | Transfers excluded from income/expense inflation | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-003 | Refunds adjust category & net spend | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-004 | Inline amount validation rejects invalid/blank input | Automated (UI) | `HabitVaultComposeUiTest.moneyVaultTransactionDialogValidatesInvalidAmountAndSavesValidExpense` | PASS |
| FIN-005 | Valid expense `450.50` converts to `45050` minor units | Automated (UI) | `HabitVaultComposeUiTest.moneyVaultTransactionDialogValidatesInvalidAmountAndSavesValidExpense` | PASS |
| FIN-006 | `MoneyFormatter` rejects overflow (`999999999999999999.99`) | Automated | `FinancialIntegrityEdgeCaseTest` | PASS |
| FIN-007 | `MoneyFormatter` rejects negative, `0`, `0.00`, `12.345` | Automated | `FinancialIntegrityEdgeCaseTest` | PASS |
| FIN-008 | `MoneyFormatter` accepts `0.01`, `1,250.50`, `100.00` | Automated | `FinancialIntegrityEdgeCaseTest` | PASS |
| FIN-009 | Category-wise spending aggregation | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-010 | Merchant-wise spending aggregation | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-011 | Daily/weekly/monthly spending trends | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-012 | Month-over-month comparison | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-013 | Monthly & category budget progress | Automated | `FinanceModuleTest`, `FinancialIntelligenceTest` | PASS |
| FIN-014 | Budget rollover calculation | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-015 | Budget overspend & alert threshold | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-016 | Recurring rule creation & due detection | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-017 | 5x repeated `onResume` sweep creates 1 tx (zero duplicates) | Automated | `FinancialIntegrityEdgeCaseTest` | PASS |
| FIN-018 | Month-end clamping (`Oct 31 -> Nov 30 -> Dec 31`) | Automated | `FinancialIntegrityEdgeCaseTest` | PASS |
| FIN-019 | Editing recurring rule affects future only | Automated | `FinancialIntegrityEdgeCaseTest` | PASS |
| FIN-020 | Paused recurring rule generates 0 txs | Automated | `FinancialIntegrityEdgeCaseTest` | PASS |
| FIN-021 | Recurring tab communicates auto-post policy | Automated (UI) | `HabitVaultComposeUiTest.moneyVaultRecurringScreenCommunicatesAutoPostPolicy` | PASS |
| FIN-022 | Savings goal creation & target progress | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-023 | Savings contribution & reversal | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-024 | Same-day multi-deposit pace projection (`DEF-4`) | Automated | `StabilisationAuditTest` | PASS |
| FIN-025 | Habit-linked savings reward trigger | Automated | `FinanceModuleTest` | PASS |
| FIN-026 | Analytics Money & Combined tabs | Automated (UI) | `HabitVaultComposeUiTest.analyticsTabsSettingsTestCentreEntryAndTestCentreStatusesRender` | PASS |
| FIN-027 | Transaction search & type filtering | Automated | `FinanceModuleTest` | PASS |
| FIN-028 | Empty financial dashboard (zero fake numbers) | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-029 | Financial insights & anomaly detection | Automated | `FinancialIntelligenceTest` | PASS |
| FIN-030 | Manual S24 finance walkthrough | Manual (S24) | Device Validation `dv_08`–`dv_12` | NOT_RUN |

## 4. Smart Transaction Detection (`DET-001` .. `DET-015`)
| ID | Scenario | Type | Verification | Status |
| :--- | :--- | :--- | :--- | :---: |
| DET-001 | Synthetic SMS debit/credit/refund/transfer parsing | Automated | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-002 | Payment app notification parsing (PhonePe/GPay/Paytm/BHIM/Amazon) | Automated | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-003 | OTP, PIN & password rejection | Automated | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-004 | Promotional, failed, declined & collect-request rejection | Automated | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-005 | Redacted / missing-amount notification rejection | Automated | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-006 | Duplicate SMS/notification & cross-channel dedup | Automated | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-007 | Pending-only staging (never silent auto-save) | Automated | `TransactionDetectionTest` | PASS |
| DET-008 | Pending Confirm & Save UI flow | Automated (UI) | `HabitVaultComposeUiTest.moneyVaultPendingConfirmationAndSavingsGoalControlsWork` | PASS |
| DET-009 | Pending Ignore UI flow | Automated (UI) | `HabitVaultComposeUiTest.moneyVaultPendingConfirmationAndSavingsGoalControlsWork` | PASS |
| DET-010 | Test Lab 36 scenarios isolated from real DB | Automated | `DetectionTestLabTest` | PASS |
| DET-011 | `AMOUNT_REGEX` multi-digit comma & decimal parsing | Automated | `DetectionTestLabTest` | PASS |
| DET-012 | Cloud AI never receives raw SMS/notification text | Automated | Code audit (`Offline` detection pipeline) | PASS |
| DET-013 | S24 real SMS detection (`RECEIVE_SMS` opt-in) | Manual (S24) | Device Validation `dv_13` | NOT_RUN |
| DET-014 | S24 Notification Access (`NotificationListenerService`) | Manual (S24) | Device Validation `dv_14` | NOT_RUN |
| DET-015 | S24 dual SMS + Notification duplicate handling | Manual (S24) | Device Validation `dv_16` | NOT_RUN |

## 5. Database, Migrations & Backup (`DB-001` .. `DB-012`)
| ID | Scenario | Type | Verification | Status |
| :--- | :--- | :--- | :--- | :---: |
| DB-001 | Room schema v9 integrity & exported `9.json` | Automated | `HabitVaultMigrationTest` | PASS |
| DB-002 | Migration v1 -> v9 preserves all user data | Automated | `HabitVaultMigrationTest` | PASS |
| DB-003 | Foreign keys & unique indexes enforced | Automated | `HabitVaultMigrationTest`, `FinancialIntegrityEdgeCaseTest` | PASS |
| DB-004 | Backup JSON export includes habits/routines/finance/goals | Automated | `BackupRestoreTest`, `FinanceModuleTest` | PASS |
| DB-005 | Backup rejects invalid budget limit / yearMonth (`DEF-1`) | Automated | `StabilisationAuditTest` | PASS |
| DB-006 | Backup rejects blank goal / non-positive target (`DEF-2`) | Automated | `StabilisationAuditTest` | PASS |
| DB-007 | Backup rejects duplicate/invalid contributions & rules (`DEF-3`) | Automated | `StabilisationAuditTest` | PASS |
| DB-008 | Atomic restore rolls back on validation error | Automated | `BackupRestoreTest`, `TestCentreTest` (`E2`) | PASS |
| DB-009 | Restoring backup cancels old alarms & reschedules reminders | Automated | `BackupRestoreTest` | PASS |
| DB-010 | Zero production `allowMainThreadQueries()` | Automated | Source hygiene scan | PASS |
| DB-011 | Test Centre & Test Lab DBs strictly in-memory isolated | Automated | `TestCentreTest`, `DetectionTestLabTest` | PASS |
| DB-012 | S24 SAF backup export & restore after reinstall/upgrade | Manual (S24) | Device Validation `dv_17`, `dv_22` | NOT_RUN |

## 6. Android Lifecycle, Reminders & Widgets (`AND-001` .. `AND-012`)
| ID | Scenario | Type | Verification | Status |
| :--- | :--- | :--- | :--- | :---: |
| AND-001 | Reminder scheduling & cancellation | Automated | `ActionableReminderTest`, `ReminderSchedulingTest` | PASS |
| AND-002 | Exact-alarm permission check & `setAndAllowWhileIdle` fallback | Automated | `ReminderSchedulingTest` | PASS |
| AND-003 | Notification `Mark Complete` & `Snooze 10m` actions | Automated | `ActionableReminderTest` | PASS |
| AND-004 | In-app completion cancels visible reminder notification | Automated | `ActionableReminderTest` | PASS |
| AND-005 | Stale-date & archived/deleted habit rejection on notification | Automated | `ActionableReminderTest` | PASS |
| AND-006 | Midnight date rollover without polling | Automated | `DateRolloverTest` | PASS |
| AND-007 | Widget data mapping & completion toggle | Automated | `WidgetCompletionAndRefreshTest` | PASS |
| AND-008 | Widget compact/expanded & night-mode layout | Automated | `HabitVaultWidgetLayoutTest` | PASS |
| AND-009 | Widget refresh coalescing | Automated | `WidgetCompletionAndRefreshTest` | PASS |
| AND-010 | S24 heads-up reminder delivery & snooze | Manual (S24) | Device Validation `dv_06` | NOT_RUN |
| AND-011 | S24 home-screen widget pin/resize/tap | Manual (S24) | Device Validation `dv_07` | NOT_RUN |
| AND-012 | GitHub online update discovery & version comparison | Automated | `AppUpdateManagerTest` | PASS |

## 7. Release & CI Verification (`REL-001` .. `REL-010`)
| ID | Scenario | Type | Verification | Status |
| :--- | :--- | :--- | :--- | :---: |
| REL-001 | Full `testDebugUnitTest` (`169/169`) | Automated | Local Gradle run | PASS |
| REL-002 | `lintDebug` (`0` errors, `122` warnings) | Automated | Local Gradle run | PASS |
| REL-003 | `assembleDebug` builds `app-debug.apk` (`16,584,133` bytes) | Automated | Local Gradle run | PASS |
| REL-004 | Zero `GlobalScope`, `Log.`, `println()`, production `!!` | Automated | PowerShell source scan | PASS |
| REL-005 | Tag `v0.38` does not pre-exist | Automated | `git tag -l v0.38` | PASS |
| REL-006 | `main` commit & annotated tag `v0.38` pushed | CI / Git | Release workflow | PENDING_CI |
| REL-007 | GitHub Actions `Android APK Release` succeeds | CI | GitHub Actions | PENDING_CI |
| REL-008 | Monotonic `versionCode` `38000` > `37001` validated | CI | GitHub Actions | PENDING_CI |
| REL-009 | `apksigner verify` matches permanent cert SHA-256 | CI | GitHub Actions | PENDING_CI |
| REL-010 | `releases/latest` is `v0.38` with HTTP 200 APK asset | CI / API | GitHub Releases API | PENDING_CI |
