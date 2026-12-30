# HabitVault — Defect Register

| ID | Severity | Component | Description | Status | Fixed In |
| :--- | :---: | :--- | :--- | :---: | :---: |
| DEF-1 | High | `BackupJsonCodec` | Missing validation for `budgets.limitMinor <= 0`, invalid `yearMonth`, and duplicate budget IDs. | **Fixed** | `v0.37.1` |
| DEF-2 | High | `BackupJsonCodec` | Missing validation for blank `savingsGoals.name` and `targetMinor <= 0`. | **Fixed** | `v0.37.1` |
| DEF-3 | High | `BackupJsonCodec` | Missing validation for duplicate contribution IDs, `savingsContributions.amountMinor <= 0`, and `habitSavingsRules.amountMinor <= 0`. | **Fixed** | `v0.37.1` |
| DEF-4 | Medium | `FinanceCalculators` | Last 2 production `!!` force-unwraps; same-day multiple deposits fabricated 1-day pace projection. | **Fixed** | `v0.37.1` |
| DEF-5 | Low | Testing | `app/src/androidTest` on-device Espresso instrumentation not executed (no attached device/emulator); Compose UI coverage implemented deterministically via `HabitVaultComposeUiTest` (9 Robolectric Compose UI tests). | Mitigated (`v0.38`) | `v0.38` |
| DEF-6 | Low | Recurring | Due active recurring rules auto-post idempotently on `onResume` without staging confirmation prompt. Audited in `v0.38`: atomic `withTransaction`, unique index `(recurring_rule_id, recurring_occurrence_day)`, UI `"Auto"` badge + explicit policy notice added. | **Closed (Intentional)** | `v0.38` |
| DEF-7 | Info | Physical QA | `v0.37.1` baseline physically validated on Samsung Galaxy S24; new `v0.38` physical-device checks remain `NOT_RUN` until user executes on device after release. | Open (User QA) | — |
