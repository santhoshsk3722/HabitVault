# HabitVault

Native Android application built with Kotlin, Jetpack Compose, Material 3, MVVM, Clean Architecture, Coroutines/Flow, and Room.

## Architecture (Milestone 1)

- `domain/` — Core models (`Habit`), repository contract (`HabitRepository`), and use cases (`ObserveHabitsUseCase`).
- `data/` — Room database (`HabitVaultDatabase`, `HabitEntity`, `HabitDao`), mappers, and `HabitRepositoryImpl`.
- `core/di/` — Lightweight manual dependency container (`AppContainer`).
- `presentation/` — Material 3 light/dark theme, bottom-bar navigation (`Dashboard`, `Habits`, `Settings`), and `DashboardViewModel` exposing `StateFlow<DashboardUiState>` from Room.

## Requirements

- **JDK 21** (e.g. `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot`)
- **Android SDK** at `C:\Android` with:
  - Platform API 36 (`platforms;android-36`)
  - Build Tools 36.0.0 (`build-tools;36.0.0`)
  - Platform Tools (`platform-tools`, providing `adb.exe`)

> Note: `local.properties` is gitignored and currently points to `C:\Android`. Adjust `sdk.dir` there if your SDK is located elsewhere.

## Build Debug APK (Windows PowerShell)

If your global `JAVA_HOME` points to a different JDK version (such as JDK 25), point it to JDK 21 in the current shell before running Gradle:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$env:ANDROID_HOME = "C:\Android"
.\gradlew.bat assembleDebug
```

The generated debug APK will be written to:

```text
app\build\outputs\apk\debug\app-debug.apk
```

## Run Unit Tests

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
.\gradlew.bat testDebugUnitTest
```

## Install & Launch on Samsung Galaxy S24

1. On the phone, enable **Developer options** and **USB debugging**.
2. Connect the phone via USB and accept the USB debugging prompt.
3. Verify the device is visible:

```powershell
C:\Android\platform-tools\adb.exe devices
```

4. Install the debug APK:

```powershell
C:\Android\platform-tools\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk
```

5. Launch HabitVault:

```powershell
C:\Android\platform-tools\adb.exe shell am start -n com.habitvault.app/.MainActivity
```

## Tooling Versions

- Gradle Wrapper: `8.13`
- Android Gradle Plugin: `8.13.0`
- Kotlin / Compose Compiler Plugin: `2.2.20`
- KSP: `2.2.20-2.0.4`
- `compileSdk` / `targetSdk`: `36` (`minSdk`: `26`)
- Compose BOM: `2025.10.00`
- Navigation Compose: `2.9.3`
- Room: `2.8.1`
- Lifecycle: `2.9.2`
- Core KTX: `1.17.0`
- Activity Compose: `1.11.0`
- Kotlinx Coroutines Android: `1.10.2`

## Publishing a Signed Release (GitHub Actions)

The workflow [android-release.yml](.github/workflows/android-release.yml) automatically validates the version tag, runs unit tests, builds a **signed release APK**, verifies its signature with `apksigner`, and publishes it as a GitHub Release asset whenever a tag matching `v*` is pushed.

### Required GitHub Actions Secrets

Configure these under **Settings → Secrets and variables → Actions → Repository secrets** for `santhoshsk3722/HabitVault`:

| Secret Name | Value |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded contents of `D:\Secrets\HabitVault\habitvault-release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | `habitvault` |
| `ANDROID_KEY_PASSWORD` | Key password |

Never commit the `.jks` keystore, Base64 exports, or passwords to the repository. Keep an offline encrypted backup of the keystore and passwords — losing them prevents in-place updates on existing devices.

### One-Time Base64 Copy (PowerShell)

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("D:\Secrets\HabitVault\habitvault-release.jks")) | Set-Clipboard
```

Paste into `ANDROID_KEYSTORE_BASE64` on GitHub, then clear your clipboard:

```powershell
Set-Clipboard -Value ""
```

### Local Signed Release Build (Optional)

Set the four environment variables in your current PowerShell session (avoid writing passwords to files) and run:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$env:ANDROID_HOME = "C:\Android"
$env:ANDROID_KEYSTORE_PATH = "D:\Secrets\HabitVault\habitvault-release.jks"
$env:ANDROID_KEY_ALIAS = "habitvault"
# Set $env:ANDROID_KEYSTORE_PASSWORD and $env:ANDROID_KEY_PASSWORD securely in your shell
.\gradlew.bat assembleRelease --no-daemon
```

> Release builds fail immediately if any of the four signing variables or the keystore file is missing. Normal local `assembleDebug` and `testDebugUnitTest` builds do not require signing credentials.

### Publishing a Version Tag

1. Ensure your changes are committed and pushed to `main`.
2. Create and push a SemVer tag matching `v<major>.<minor>[.<patch>]` (for example, `v0.22`):

```powershell
git tag v0.22
git push origin v0.22
```

3. GitHub Actions will:
   - Validate the tag format and confirm the derived `versionCode` (`major * 1_000_000 + minor * 1_000 + patch`) is strictly greater than all previously published releases.
   - Decode `ANDROID_KEYSTORE_BASE64` into a temporary file under `$RUNNER_TEMP` and remove it in an `if: always()` cleanup step.
   - Run `./gradlew testDebugUnitTest assembleRelease --no-daemon`.
   - Verify the APK signature with `apksigner verify --print-certs`.
   - Rename `app-release.apk` to `HabitVault-<tag>.apk` (e.g., `HabitVault-v0.22.apk`) and publish it to GitHub Releases.

> **Transitioning from a local debug APK:** Android rejects installing a release-signed APK over a debug-signed install. Before switching on a device with existing habits, export a backup via **Settings → Local backup & restore → Export**, uninstall the debug app, install the signed release APK, and restore the JSON backup.

## Advanced Habit Tracking & Animated UI (v0.29)

### Tracking Types

- **Standard (`STANDARD`)** — Classic binary complete/incomplete habit tracking.
- **Numeric (`NUMERIC`)** — Daily numeric target with a selectable or custom unit (e.g., `2,000 ml`, `30 pages`, `8,000 steps`, `₹500`), incremental progress entries, quick-add chips, and automatic overachievement tracking.
- **Duration (`DURATION`)** — Daily time target in minutes with manual entry, quick-add chips, and a built-in Start / Pause / Resume / Stop & Save timer.

### Exact Precision Strategy

Measurable entries are stored in `habit_progress_entries` as exact scaled `Long` integers (no floating-point drift):

- `NUMERIC`: decimal value parsed with `BigDecimal` and scaled by `1_000L` (milli-units, up to 3 decimal places such as `₹500.50` or `2.25 L`).
- `DURATION`: exact whole seconds.

Binary completion logs remain in `habit_completion_logs` and automatically stay synchronized when a measurable habit's daily total crosses or drops below its target.

### Timer Lifecycle Limitation

The built-in duration timer persists its snapshot (`habitId`, `date`, `accumulatedSeconds`, `runningSinceEpochMillis`) in `SharedPreferences` via `HabitTimerStore`, so elapsed time survives backgrounding and process recreation. Because HabitVault intentionally does not run a permanent foreground service, timer notifications are not displayed while backgrounded and exact timing stops if the device clock changes or the app data is cleared.

### Database & Backup Compatibility

- **Room schema v4 → v5 (`MIGRATION_4_5`):** Adds `tracking_type`, `target_value_scaled`, `target_unit`, and `target_description` columns to `habits`, plus the `habit_progress_entries` table with FK `ON DELETE CASCADE` to `habits(id)`. Existing habits, categories, routines, reminders, and completion logs are preserved. Exported schema: `app/schemas/com.habitvault.app.data.local.HabitVaultDatabase/5.json`.
- **Backup & Restore:** JSON backups export `dbSchemaVersion = 5` including tracking metadata and `progressEntries`. Legacy v3 and v4 backups continue to restore cleanly with `STANDARD` tracking defaults. All restores validate IDs, values, and foreign keys before mutating the database transactionally.

### Animations

UI transitions across Dashboard, Habits, Planner, Analytics, and the Habit Editor use native Jetpack Compose APIs (`AnimatedVisibility`, `animateContentSize`, `animateFloatAsState`, `animateColorAsState`, `AnimatedContent`) via reusable components in `AnimatedDesignComponents.kt` and `HabitCardComponents.kt` without adding third-party animation or chart libraries.

## Modern Visual Experience (v0.30)

- **Layered Material 3 Surfaces & Typography:** Added full light/dark `surfaceContainerLowest..Highest` tonal depth and tabular-figure numeric typography (`fontFeatureSettings = "tnum"`).
- **Central Motion Specification (`MotionSpec.kt`):** Consistent durations, springs, staggered `AnimatedSection` entrances, and `rememberReducedMotion()` honoring Android's `ANIMATOR_DURATION_SCALE` accessibility preference.
- **Reusable UI System (`ModernUiComponents.kt`):** `AnimatedProgressRing`, `DailyProgressHero` (with 100% completion celebration), `HabitStreakBadge`, `ModernEmptyState`, and grouped Settings components.
- **Screen Upgrades:**
  - **Dashboard:** Contextual greeting header, animated progress ring hero (`Done / Left / Active`), streak badges, completed border tinting, and empty-state variants.
  - **Habits:** Elevated animated date switcher and expandable/collapsible habit cards.
  - **Planner:** Progress ring summary, current-routine highlight, and empty routines starting collapsed by default to eliminate oversized blank cards.
  - **Analytics:** Animated progress ring overview, animated chart bars & category bars, animated heatmap selection details, and **hollow dashed bars** clearly marking upcoming future days excluded from totals.
  - **Settings:** Grouped sections (`Categories`, `Data & Backup`, `App Updates`, `Notifications & Reminders`, `Appearance`, `About` showing real installed version/build).
- **Safety:** Zero database schema changes (remains Room **v5**), zero backup format changes, and no changes to signing or application ID.

## Demo Mode & Hybrid AI Productivity Assistant (v0.31)

### Temporary Demo Mode (`Settings → Demo Mode`)

- **Isolation:** Room **v5 → v6 (`MIGRATION_5_6`)** adds `is_demo` (`INTEGER NOT NULL DEFAULT 0`) to `habits`, `habit_routines`, and `habit_categories`. Demo completion logs and progress entries inherit ownership via FK `ON DELETE CASCADE` on `habits(id)`. Exported schema: `app/schemas/com.habitvault.app.data.local.HabitVaultDatabase/6.json`.
- **Dataset:** Mutex-guarded, idempotent, deterministic 30-day history ending today (zero future dates, zero reminders/notifications) with 15 habits (7 Standard, 5 Numeric, 3 Duration) and 5 routines (`Weekend Routine` intentionally empty for UI testing).
- **Backup Exclusion:** `LocalBackupManager` strictly exports `is_demo = 0` records only; demo data is never included in user backups.
- **Removal & Reset:** One-tap Reset or confirmed Remove deletes only `is_demo = 1` rows and refreshes Dashboard, Analytics, Planner, and widgets.

### Hybrid AI Architecture (`Insights & AI Assistant`)

- **Layer 1 — Local Productivity Intelligence (Offline):** Deterministic Kotlin engine (`LocalInsightEngine`) computing weekly consistency, active streaks, missed habits, measurable target attainment averages, routine completion gaps, and actionable suggestions directly from Room records. Toggleable offline.
- **Layer 2 — Optional Cloud AI (Disabled by Default):** Provider-independent OpenAI-compatible HTTPS client (`OpenAiCompatibleCloudProvider`) supporting Habit Builder, Routine Builder, Productivity Coach, and Weekly Summary.
- **Security & Privacy:**
  - API credentials are encrypted using **Android Keystore (`AES/GCM/NoPadding`)**, masked in UI, never logged, and never included in backups.
  - Strictly `https://` only with automatic redirects disabled (`instanceFollowRedirects = false`) to prevent leaking credentials to unrelated redirect hosts.
  - Defaults to aggregated statistics only unless the user explicitly enables detailed habit sharing.
  - All model output is treated as untrusted, validated/sanitized by `AiResponseValidator`, and never auto-saved without explicit user approval.
  - Client-side API keys cannot be fully protected on compromised/instrumented devices; cloud requests go directly to the configured provider.

## Smart Weekly Review & Hybrid AI Coach (v0.32)

- **Smart Weekly Review (`WeeklyReviewScreen`, accessible from Dashboard & AI Assistant):**
  - Deterministically computes selected ISO week (Mon–Sun) vs preceding week using existing `HabitAnalyticsCalculator` and `HabitStreakCalculator`.
  - Reports **exact percentage-point deltas** (e.g., `+13 pp`, never misleading relative percent change) across completion rate, numeric/duration goal attainment, and routine performance.
  - Excludes future dates, respects habit start dates, scheduled weekdays, `CUSTOM_WEEKLY` targets, and excludes archived habits.
  - **Demo Isolation:** Excludes `is_demo = 1` records by default so genuine weekly statistics remain uncontaminated, with an explicit opt-in preview toggle when demo data is loaded.
  - Identifies insufficient-data weeks, avoids noisy recommendations from single isolated misses, and persists recommendation dismissals via lightweight `SharedPreferences` (`WeeklyReviewDismissalStore`) without needing a Room schema migration (**remains Room v6**).
- **Local Recommendations:** Includes supporting statistics, suggested actions, clearly labeled **estimates**, and evidence confidence levels. Numeric/duration target reductions require explicit user confirmation via dialog before saving.
- **Optional Cloud AI Additions:** Adds `explainWeeklyReview()` and `generateImprovementPlan()` reusing all v0.31 security controls (disabled by default, HTTPS-only, redirect blocking, Keystore AES-256/GCM credentials, aggregated stats by default unless detailed consent is toggled on, untrusted JSON sanitization, explicit user approval before persistence).
- **Live Cloud Verification Note:** Live cloud AI requests require a user-configured endpoint and API key; automated tests validate mocked responses and error handling.

## Premium Modern UI & Motion Controls (v0.33)

- **Appearance & Motion Settings (`Settings → Appearance & Motion`):**
  - **Theme mode:** `System`, `Light`, or `Dark` (applied immediately across the entire app and persisted via `SharedPreferences` without requiring a Room migration).
  - **Animation master toggle:** Enable or disable animations app-wide.
  - **Animation intensity:** `Subtle`, `Balanced` (default), or `Expressive`.
  - **Transition speed:** `Fast`, `Normal` (default), or `Relaxed`.
  - **Haptic feedback:** Subtle tactile feedback on habit completion toggles (toggleable).
  - **Completion celebrations:** Toggle milestone celebration banner when all daily scheduled habits are completed.
  - **Live motion preview** and **Reset to default** button.
- **Central Motion Engine (`MotionSpec.kt` / `MotionConfig`):** Propagated via `LocalMotionConfig` and `LocalAppearancePreferences` through `HabitVaultTheme` to Navigation, Dashboard, Habits, Planner, Analytics, Weekly Review, AI Assistant, and Settings. Android's system reduced-motion setting (`ANIMATOR_DURATION_SCALE == 0`) always overrides app motion preferences.
- **Design Tokens (`DesignTokens.kt`):** Shared `HvSpacing`, `HvRadius`, and `HvElevation` tokens.
- **Safety:** Zero database schema migration (remains Room **v6**), zero backup format changes, zero signing/applicationId changes.

## Navy Bento Redesign & Offline Finance Module (v0.34)

- **Navy Bento Visual System:**
  - Deep navy dark surfaces (`#0D0F14` background, `#131722` cards, subtle glass borders), crisp light mode (`#F4F6FB`), Indigo/Purple/Teal/Emerald/Coral/Amber semantic accents, and bundled offline **Plus Jakarta Sans** TTF weights (`res/font/`).
  - Default theme mode is Dark (user-configurable under `Settings → Appearance & Motion`).
  - Pure Jetpack Compose `Canvas` charts (`FinanceDonutChart`, `IncomeExpenseBarChart`) with zero third-party chart libraries.
- **Updated 5-Tab Bottom Navigation:** `Home` | `Habits` (with `Today | Routines` top segmented toggle preserving the full Routine Planner) | `Money` | `Analytics` (`Habits | Money | Combined`) | `Settings`.
- **Offline-First Money Vault (Room v6 → v7, `MIGRATION_6_7`):**
  - Exact `Long` minor-unit (paise) storage with `"INR"` default and `currency_code` column ready for future currencies.
  - Seeded Expense & Income categories (`finance_categories`), Transactions (`INCOME`, `EXPENSE`, `REFUND`, `TRANSFER`), Monthly Overall & Category Budgets with alert thresholds, Recurring Rules (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY` with Feb/month-end clamping and duplicate-safe generation), Savings Goals & Contributions/Withdrawals, and Habit-Linked Savings Rules (confirmation-first by default with optional auto-credit per rule).
  - Double-counting rules: `TRANSFER` excluded from income/expense/budgets; `REFUND` nets against category spending.
- **Backup v7 & Demo Mode Extension:**
  - Exports/restores finance tables transactionally alongside habits, routines, and logs; strictly excludes `is_demo = 1` finance rows. Legacy v3–v6 backups without finance data still restore cleanly and re-seed default finance categories.
  - Demo Mode loads 30 days of isolated INR finance history, budgets, recurring rules, savings goals, and habit-linked rewards (cleanly removable without touching personal records).
- **Roadmap (v0.35):** Reliable SMS & bank-app `NotificationListenerService` transaction detection (OTP filtering, cross-source deduplication, candidate approval queue, Samsung battery guide) is intentionally planned for v0.35.

## Smart Transaction Detection (v0.35)

- **Strict Confirmation-First Staging (Room v7 → v8, `MIGRATION_7_8`):**
  - Adds isolated `pending_transactions` staging table with unique `dedup_key` (one-way SHA-256 hash). Raw SMS bodies and raw notification contents are **never** stored, logged, backed up, or sent to cloud AI.
  - Nothing is saved automatically into `transactions`, budgets, or analytics until the user explicitly confirms in the **Money → Pending** inbox.
- **Modular Local Detection Pipeline (`domain/detection/` & `data/detection/`):**
  - `TransactionMessageParser`: filters OTPs, PINs, CVVs, passwords, 2FA/login codes, promotional offers, failed payments, collect requests, and Android 15/16 redacted placeholders (`"Sensitive notification content hidden"`). Parses multi-format INR/USD/EUR/GBP amounts into exact `Long` minor units.
  - `TransactionClassifier`: classifies `EXPENSE`, `INCOME`, `REFUND`, and `TRANSFER` conservatively and suggests categories.
  - `TransactionDeduplicator`: deterministic reference/UTR SHA-256 deduplication across SMS + notification sources, Mutex-guarded ingestion, and conservative `PossibleDuplicate` warnings when matching existing confirmed ledger entries without a shared reference.
- **Opt-In Android Sources & Policy Transparency:**
  - `SmsTransactionDetector` (`RECEIVE_SMS`, no `READ_SMS`): processes newly delivered SMS broadcasts only after explicit opt-in in **Settings → Smart Transaction Detection**. Note: `RECEIVE_SMS` is restricted on Google Play and is intended for HabitVault's direct GitHub Releases APK distribution.
  - `NotificationTransactionDetector` (`NotificationListenerService`): listens only to user-selected payment/bank apps (PhonePe, Google Pay, Paytm, BHIM, Amazon Pay, CRED, HDFC, ICICI, SBI YONO, Axis, Kotak) after explicit Notification Access approval. Includes Samsung One UI battery guidance (**Unrestricted** / exclude from Sleeping apps).
- **Backup & Demo Isolation:** Staging `pending_transactions` are strictly excluded from user JSON backups, and Demo Mode pending candidates carry `is_demo = 1`.

## In-App Smart Transaction Detection Test Lab (v0.36)

- Accessible at **Settings → Smart Transaction Detection → Open Test Lab (Isolated Sandbox)**.
- Runs **36 self-contained scenarios** across Synthetic SMS (14), Notifications (6: PhonePe, Google Pay, Paytm, BHIM, Amazon Pay, Generic Bank), Duplicates (8, including SMS+notification & 8-way concurrency), Pending Lifecycle (5), and Finance & Isolation (3).
- Executes inside a **disposable in-memory Room database** reusing the exact production `TransactionMessageParser`, `TransactionClassifier`, `TransactionDeduplicator`, `TransactionDetectionRepositoryImpl`, and `FinanceRepositoryImpl` — physically isolated from `habitvault.db`, backups, live budgets, analytics, and Demo Mode.
- **Live Device Diagnostics** separately tracks real Android SMS/notification permission state and *real* event timestamps (never updated by Test Lab simulations). Zero Room migration required (remains **Room v8**).

## Financial Intelligence & Planning (v0.37)

- **Spending Intelligence (`Money → Insights`):** Month-over-month income/expense deltas, average daily expense, top spending categories, merchant-wise totals (refund-adjusted), largest expenses, daily/weekly trends, upcoming 30-day recurring payments, and overdue alerts.
- **Smart Budgets:** Edit existing budgets, optional rollover hint (`budgets.rollover_enabled`), and one-tap **Copy budgets from previous month** (idempotent). Pending detected transactions never consume budgets.
- **Savings Goals Lifecycle:** Goal description, status (`ACTIVE`, `PAUSED`, `COMPLETED`, `ARCHIVED`), edit dialog, expandable contribution history with **Reverse** action, and historical-pace estimate (only shown with ≥ 2 contributions — never fabricated projections).
- **Recurring & Subscriptions Overview:** Monthly equivalent expense/income totals, active/paused/overdue counts, and inline rule editing.
- **Offline-First Financial Insights Engine (`FinancialInsightsEngine`):** Deterministic insights grounded solely in actual Room data (spending deltas, top category, deduplicated budget alerts, unusually large expenses, upcoming recurring payments, factual goal progress). Zero cloud upload.
- **Database Migration:** Pure additive Room **v8 → v9 (`MIGRATION_8_9`)** adding `budgets.rollover_enabled`, `savings_goals.description`, and `savings_goals.status` (exported schema `9.json`). Backward-compatible JSON backups preserve all new fields.
