# HabitVault — Stabilisation Audit (`v0.37` → `v0.37.1`)

- **Baseline:** `v0.37` (`523880c`, Room **v9**, `versionCode = 37000`)
- **Patch Release:** `v0.37.1` (`versionCode = 37001`, Room **v9** unchanged)
- **Feature Freeze:** Stabilisation + on-device Test Centre only; zero new product features, zero Room schema changes.

## Four Stabilisation Fixes Reviewed & Expanded
1. **`BackupJsonCodec.kt` — Budget validation (`DEF-1`):** Rejects `id <= 0`, duplicate budget IDs, malformed `yearMonth` (`YearMonth.parse`), and `limitMinor <= 0`; clamps `alertThresholdPercent` to `10..100`.
2. **`BackupJsonCodec.kt` — Savings goal validation (`DEF-2`):** Rejects blank `name` and `targetMinor <= 0`.
3. **`BackupJsonCodec.kt` — Contribution & rule validation (`DEF-3`):** Rejects duplicate contribution IDs, `savingsContributions.amountMinor <= 0`, and `habitSavingsRules.amountMinor <= 0`.
4. **`FinanceCalculators.kt` — Safe pace projection (`DEF-4`):** Removed last 2 production `!!` force-unwraps; returns `null` for 0 contributions, 1 contribution, same-day multiple deposits (`minD == maxD`), or completed goals (`confirmed >= target`).

## Remaining Codebase Hygiene
- `0` `GlobalScope` references, `0` `Log.` calls in main source, `0` `println()`, `0` production `allowMainThreadQueries()`, `0` production `!!` force-unwraps.
- `0` lint errors (`119` pre-existing warnings).
