# HabitVault v0.38 — Recurring Transaction Safety Audit (`DEF-6`)

## 1. Decision
**Retain automatic due-rule posting on `MainActivity.onResume` as intentional, safe product behavior** (closing `DEF-6` as intentional design).

## 2. Safety & Idempotency Mechanisms Verified
1. **Atomic Database Transaction:** `FinanceRepositoryImpl.processDueRecurringRules` runs inside `database.withTransaction { ... }`.
2. **Database-Level Deduplication:** `finance_transactions` enforces a unique index on `(recurring_rule_id, recurring_occurrence_day)`, paired with `insertTransactionIgnoreDuplicate(...)`.
3. **Paused & Demo Isolation:** SQL query filters `status = 'ACTIVE' AND is_demo = 0`, preventing paused or demo rules from posting.
4. **Future-Only Edits:** Editing a recurring rule updates `nextDueDate` / amount / frequency for future occurrences without retroactively altering already-posted historical transactions.
5. **Month-End Clamping:** Monthly rules anchored on day 31 (e.g., Oct 31) clamp safely to Nov 30 and resume Dec 31 using `startDate.dayOfMonth`.
6. **UI Transparency:** Generated transactions carry an `"Auto"` badge, and `v0.38` adds an explicit policy notice in `MoneyVaultScreen.kt` (`MoneyVaultTab.RECURRING`):
   > *"Active rules auto-post idempotently when due (zero duplicates; edits affect future occurrences only)."*

## 3. Regression Tests (`FinancialIntegrityEdgeCaseTest.kt`)
- 5 consecutive `onResume` sweeps on the same due date produce exactly 1 transaction.
- Month-end anchor clamping (`2026-10-31` -> `2026-11-30` -> `2026-12-31`).
- Rule edit affects future occurrence only.
- Paused rule generates zero transactions even 120 days past due date.
