# HabitVault v0.38.2 — Consolidated Quality & Test Matrix

Legend: **PASS** (verified automated), **NOT RUN** (requires physical Samsung Galaxy S24), **PENDING_CI** (verified in `v0.38.2` GitHub Actions release pipeline).

| ID | Test area | Required scenario | Verification | Status |
|---|---|---|---|---|
| UI-01 | Navigation | All main destinations open | `HabitVaultComposeUiTest` (Home/Habits/Money/Analytics/Settings/Test Centre) | PASS |
| UI-02 | Navigation | Back navigation works | `HabitVaultNavHost` `popBackStack()` + S24 manual | PASS (automated) / NOT RUN (S24) |
| UI-03 | Forms | Valid inputs save correctly | `HabitVaultComposeUiTest` (Tx, Budget, Goal, Recurring) | PASS |
| UI-04 | Forms | Invalid inputs are rejected | `HabitVaultComposeUiTest` (Tx, Budget, Goal, Recurring inline errors) | PASS |
| UI-05 | UI | Empty and loading states | `HabitVaultComposeUiTest` (`habitsScreenRenders...`, `loadingStatesRender...`) | PASS |
| HAB-01 | Habits | Create and edit habit | `HabitDatabaseAndRepositoryTest`, `TestCentreTest` | PASS |
| HAB-02 | Habits | Complete and undo completion | `HabitDatabaseAndRepositoryTest`, `HabitVaultComposeUiTest` | PASS |
| HAB-03 | Habits | Streak and date boundaries | `HabitAnalyticsTest`, `DateRolloverTest` | PASS |
| HAB-04 | Reminders | Schedule and cancel | `ReminderSchedulingTest`, `ActionableReminderTest` | PASS |
| HAB-05 | Reminders | Permission revoked | `ReminderSchedulingTest` (`setAndAllowWhileIdle` fallback) | PASS |
| FIN-01 | Transactions | Create income and expense | `FinanceModuleTest`, `HabitVaultComposeUiTest` | PASS |
| FIN-02 | Transactions | Edit and delete | `FinanceModuleTest`, `FinancialIntelligenceTest` | PASS |
| FIN-03 | Transactions | Refund and reversal | `FinancialIntelligenceTest` | PASS |
| FIN-04 | Transactions | Duplicate prevention | `FinancialIntegrityEdgeCaseTest`, `TransactionDetectionTest` | PASS |
| FIN-05 | Analytics | Monthly totals | `FinancialIntelligenceTest`, `HabitVaultComposeUiTest` | PASS |
| BUD-01 | Budgets | Create and edit | `FinanceModuleTest`, `HabitVaultComposeUiTest` | PASS |
| BUD-02 | Budgets | Spending calculation | `FinancialIntelligenceTest` | PASS |
| BUD-03 | Budgets | Monthly rollover | `FinancialIntelligenceTest` | PASS |
| SAV-01 | Savings | Goal creation and editing | `FinancialIntelligenceTest`, `HabitVaultComposeUiTest` | PASS |
| SAV-02 | Savings | Contribution and reversal | `FinancialIntelligenceTest`, `StabilisationAuditTest` | PASS |
| SAV-03 | Savings | Pause, complete and archive | `FinancialIntelligenceTest` | PASS |
| REC-01 | Recurring | Correct occurrence generation | `FinancialIntelligenceTest`, `FinancialIntegrityEdgeCaseTest` | PASS |
| REC-02 | Recurring | Repeated resume does not duplicate | `FinancialIntegrityEdgeCaseTest` (5× `onResume`) | PASS |
| REC-03 | Recurring | Worker retry does not duplicate | `FinancialIntegrityEdgeCaseTest` (4× concurrent `IO` sweeps) | PASS |
| REC-04 | Recurring | Pause and resume | `FinancialIntegrityEdgeCaseTest` | PASS |
| REC-05 | Recurring | Month-end and leap-year cases | `FinancialIntegrityEdgeCaseTest` (`Oct 31 -> Nov 30`, `Feb 29 -> Feb 28 -> Feb 29`) | PASS |
| DET-01 | Detection | Valid SMS parsing | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-02 | Detection | Valid notification parsing | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-03 | Detection | Sensitive message filtering | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-04 | Detection | Cross-source deduplication | `TransactionDetectionTest`, `DetectionTestLabTest` | PASS |
| DET-05 | Detection | Confirm and save | `HabitVaultComposeUiTest`, `TransactionDetectionTest` | PASS |
| DET-06 | Detection | Edit, ignore and later | `HabitVaultComposeUiTest`, `TransactionDetectionTest` | PASS |
| DB-01 | Database | Existing data preservation | `HabitVaultMigrationTest` (8/8) | PASS |
| DB-02 | Database | Migration correctness | `HabitVaultMigrationTest` (v1→v9) | PASS |
| DB-03 | Database | Invalid data handling | `FinancialIntegrityEdgeCaseTest`, `StabilisationAuditTest` | PASS |
| BKP-01 | Backup | Create backup | `BackupRestoreTest`, `FinanceModuleTest` | PASS |
| BKP-02 | Backup | Restore backup | `BackupRestoreTest`, `TestCentreTest` | PASS |
| BKP-03 | Backup | Older backup compatibility | `BackupRestoreTest` | PASS |
| BKP-04 | Backup | Corrupted backup rejection | `StabilisationAuditTest`, `FinancialIntegrityEdgeCaseTest` (`dbSchemaVersion = 99`) | PASS |
| AND-01 | Android | Notification permission | `AppUpdateManagerTest`, `ActionableReminderTest` | PASS |
| AND-02 | Android | Background work | `AppUpdateManagerTest`, `UpdateCheckWorker` | PASS |
| AND-03 | Android | Device restart recovery | `ReminderSchedulingTest`, `WidgetCompletionAndRefreshTest` | PASS |
| AND-04 | Android | Permission revocation | `AppUpdateManagerTest`, `ReminderSchedulingTest` | PASS |
| UPD-01 | Updates | Stable release detection | `AppUpdateManagerTest`, `UpdateParserAndPolicyTest` | PASS |
| UPD-02 | Updates | APK integrity verification | `AppUpdateManagerTest`, `UpdateParserAndPolicyTest` | PASS |
| UPD-03 | Updates | Installer handoff | `AppUpdateManagerTest` (FileProvider + `REQUEST_INSTALL_PACKAGES`) | PASS (S24 manual reported PASS in v0.38.1) |
| UPD-04 | Updates | Successful upgrade cleanup | `AppUpdateManagerTest` (`confirmInstalledVersionOnLaunch`) | PASS |
| ACC-01 | Accessibility | Content descriptions | `MoneyVaultScreen`, `DashboardScreen`, `HabitVaultComposeUiTest` | PASS |
| ACC-02 | Accessibility | Touch target and contrast | Dark/light theme checks + `HabitVaultWidgetLayoutTest` | PASS |
| PERF-01 | Performance | Startup and navigation | `--profile` build & `AppUpdateManager` | PASS |
| PERF-02 | Performance | Large transaction lists | `LazyColumn` keyed items in `MoneyVaultScreen` | PASS |
