# HabitVault v0.38 — Release Notes (Quality, Reliability & UI Testing)

**Version:** `0.38` (`versionCode = 38000`)  
**Room Schema:** `v9` (unchanged)  
**Baseline:** `v0.37.1`

## What's New in v0.38
- **Automated Compose UI Test Suite (`HabitVaultComposeUiTest`):** Added 9 deterministic Jetpack Compose UI tests covering Home Dashboard (dark mode), Habits/Routines tabs, Money Vault transaction validation & pending confirmation, Analytics tabs, Settings -> Test Centre navigation, Test Centre statuses, Device Validation manual toggles, and Recurring policy notice.
- **Financial & Recurring Integrity Tests (`FinancialIntegrityEdgeCaseTest`):** Added edge-case coverage for `MoneyFormatter` overflow/decimal/negative/boundary parsing, 5x repeated `onResume` idempotency, month-end date clamping (`Oct 31 -> Nov 30 -> Dec 31`), future-only rule edits, and paused rule isolation.
- **Recurring Auto-Post UI Clarity (`DEF-6`):** Added explicit policy explanation on `MoneyVaultScreen` (`Recurring` tab) clarifying idempotent auto-posting and future-only rule edits.
- **Quality & Release Audit Documentation:** Added `V038_TEST_CASE_MATRIX.md`, `V038_UI_TESTING.md`, `V038_RECURRING_TRANSACTION_AUDIT.md`, `V038_DATABASE_AUDIT.md`, `V038_DEVICE_COMPATIBILITY.md`, `V038_PERFORMANCE_REPORT.md`, and updated `DEFECT_REGISTER.md`.
