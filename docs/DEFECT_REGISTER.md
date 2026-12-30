# HabitVault — Defect Register

| ID | Severity | Component | Description | Status | Fixed In |
| :--- | :---: | :--- | :--- | :---: | :---: |
| DEF-1 | High | `BackupJsonCodec` | Missing validation for `budgets.limitMinor <= 0`, invalid `yearMonth`, and duplicate budget IDs. | **Fixed** | `v0.37.1` |
| DEF-2 | High | `BackupJsonCodec` | Missing validation for blank `savingsGoals.name` and `targetMinor <= 0`. | **Fixed** | `v0.37.1` |
| DEF-3 | High | `BackupJsonCodec` | Missing validation for duplicate contribution IDs, `savingsContributions.amountMinor <= 0`, and `habitSavingsRules.amountMinor <= 0`. | **Fixed** | `v0.37.1` |
| DEF-4 | Medium | `FinanceCalculators` | Last 2 production `!!` force-unwraps; same-day multiple deposits fabricated 1-day pace projection. | **Fixed** | `v0.37.1` |
| DEF-5 | Low | Testing | `app/src/androidTest` Compose/Espresso instrumentation suite not yet added (covered via Robolectric + unit tests + Test Centre). | Open (Planned) | — |
| DEF-6 | Low | Recurring | Due active recurring rules auto-post idempotently on `onResume` without staging confirmation prompt. | Open (Design note) | — |
| DEF-7 | Info | Physical QA | 23 Samsung Galaxy S24 physical-device validation checks remain `NOT_RUN` pending user execution on device. | Open (User QA) | — |
