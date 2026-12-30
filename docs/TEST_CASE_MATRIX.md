# HabitVault — Complete Test-Case Matrix (`v0.37.1`)

| Test ID | Module | Scenario | Preconditions | Test Steps | Expected Result | Type | Actual Result | Status | Defect Ref |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- |
| TC-A1 | App Health | Database initialisation | App installed | Read habit & finance category counts | DB open & readable | Automated | Run in Test Centre + unit suite | PASS | — |
| TC-A2 | App Health | Room schema version | Room v9 active | Inspect DB version | `version == 9` | Automated | `v9` verified | PASS | — |
| TC-A3 | App Health | App configuration | APK built | Check package & versionCode | `com.habitvault.app`, `>0` | Automated | Verified | PASS | — |
| TC-A4 | App Health | Cache/storage availability | App running | Check `cacheDir.canWrite()` & free MB | Writable, ≥25 MB | Automated | Verified | PASS | — |
| TC-B1 | Habits | Habit CRUD & edit | Isolated DB | Create, read, update habit | Updated fields persisted | Automated | Verified | PASS | — |
| TC-B2 | Habits | Completion & undo | Isolated DB | Complete, attempt duplicate, undo | 1 row, dup=-1, undo ok | Automated | Verified | PASS | — |
| TC-B3 | Habits | Streaks & missed days | Pure logic | Evaluate 4/5 day history | `cur=2, best=2, 4/5` | Automated | Verified | PASS | — |
| TC-B4 | Habits | Routines & habit-savings | Isolated DB | Create routine, complete habit, eval rule x2 | 1 pending reward, dup=0 | Automated | Verified | PASS | — |
| TC-C1 | Finance | Income/expense/refund/transfer | Isolated DB | Insert 4 types & summarize | Transfer excluded, refund netted | Automated | Verified | PASS | — |
| TC-C2 | Finance | Budgets & rollover copy | Isolated DB | Copy prev month x2 + 1-paise boundary | Copy 1 then 0; +1 paise exceeds | Automated | Verified | PASS | — |
| TC-C3 | Finance | Recurring clamping & idempotency | Isolated DB | Jan 31→Feb 28 & process due x2 | Clamped; p1=2, p2=0 | Automated | Verified | PASS | — |
| TC-C4 | Finance | Savings goals, pace & reversal | Isolated DB | Same-day deposits + reverse | Pace `null`; balance updated | Automated | Verified | PASS | DEF-4 |
| TC-C5 | Finance | Spending intelligence & insights | Isolated DB | 4 expenses incl. outlier | Merchant list + large-tx insight | Automated | Verified | PASS | — |
| TC-D1 | Database | Duplicate pending prevention | Isolated DB | Ingest identical ref twice | Created then DuplicateSkipped | Automated | Verified | PASS | — |
| TC-D2 | Database | Invalid amount guard | Isolated DB | Create tx with `amountMinor = 0` | Throws `IllegalArgumentException` | Automated | Verified | PASS | — |
| TC-E1 | Backup | JSON round-trip & legacy | Pure logic | Encode/decode v9 payload | `Success` | Automated | Verified | PASS | — |
| TC-E2 | Backup | Malformed field rejection | Pure logic | Negative budget, bad month, zero/blank goal, dup IDs, negative contrib/rule | `Failure` | Automated | Verified | PASS | DEF-1..3 |
| TC-F1 | Detection | 36-scenario Detection Test Lab | Isolated DB | Execute `DetectionTestLabEngine.runAll()` | 36/36 pass, real DB untouched | Automated | Verified | PASS | — |
| TC-G1 | Reminders | Notification permission | Device OS | Check `POST_NOTIFICATIONS` | `PASS` or `WARNING` | Automated | Runtime diagnostic | PASS/WARN | — |
| TC-G2 | Reminders | Exact alarm scheduling | Device OS | Check `canScheduleExactAlarms()` | `PASS` or `WARNING` | Automated | Runtime diagnostic | PASS/WARN | — |
| TC-G3 | Detection | SMS/Notif permissions | Device OS | Check runtime states | Accurate status | Automated | Runtime diagnostic | PASS | — |
| TC-G4 | Widgets | Widget provider diagnostics | Device OS | Inspect pinned widget count | Registered | Automated | Runtime diagnostic | PASS/WARN | — |
| TC-H1 | Update | URL allowlist & SemVer parser | Pure logic | Test HTTPS allowlist + HTTP reject + compare | All checks pass | Automated | Verified | PASS | — |
| TC-H2 | Update | Live GitHub Release API | Network | Fetch `releases/latest` (never auto-install) | Up-to-date/Update/RateLimited/Warning | Automated | Mocked in unit test | PASS | — |
| DV-01..23 | Physical S24 | 23 physical-device checks | Samsung S24 | Manual execution inside Test Centre | User confirms each | Manual | Pending on device | NOT_RUN | — |
| UI-01 | Instrumentation | Compose Espresso UI tests | Emulator/S24 | *Not configured yet* | — | Instrumentation | Not executed | NOT_RUN | DEF-5 |
