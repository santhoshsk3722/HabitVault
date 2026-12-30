# HabitVault v0.38 — Database & Data Integrity Audit

## 1. Schema & Migrations
- **Room Schema Version:** `v9` (`app/schemas/com.habitvault.app.data.local.HabitVaultDatabase/9.json`).
- **Schema Changes in `v0.38`:** None (Room v9 preserved verbatim).
- **Migration Verification:** `HabitVaultMigrationTest` — **8/8 PASS** (covers v1->v9 migration chain, foreign keys, indexes, and data preservation).

## 2. Production Concurrency & Hygiene
- `HabitVaultDatabase` uses Room coroutine/Flow dispatchers with **zero** `allowMainThreadQueries()` in production code.
- `allowMainThreadQueries()` appears only in `DetectionTestLabEngine.kt` and `TestCentreEngine.kt` on isolated `Room.inMemoryDatabaseBuilder` instances used exclusively for on-device diagnostics.
- `GlobalScope`, `android.util.Log`, `println()`, and production `!!` force-unwraps: **0 occurrences** in `app/src/main`.

## 3. Financial & Backup Integrity (`FinancialIntegrityEdgeCaseTest.kt` + `StabilisationAuditTest.kt`)
- `MoneyFormatter.parseToMinorUnits` rejects overflow (`999999999999999999.99`), negative values, `0`, `0.00`, `3+` decimal places (`12.345`), and non-numeric strings while accepting `0.01`, `1,250.50`, and `100.00`.
- `BackupJsonCodec` validates positive `budgets.limitMinor`, valid `yearMonth`, non-blank `savingsGoals.name`, positive `targetMinor`/`amountMinor`, and unique IDs before atomic restore.
