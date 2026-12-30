# HabitVault — Performance Baseline

## `v0.37` Reference Baseline
- **Automated Tests:** 32 suites / 150 tests / 150 passed / 0 failed / 0 skipped (`21.88s` sum class time)
- **Warm Local Gradle Run:** `55s` (`testDebugUnitTest lintDebug assembleDebug`)
- **GitHub Actions CI (`v0.37`):** `354s`

## `v0.37` Stabilisation Profile (`--profile`, `profile-2026-12-30-15-00-22.html`)
- **Total Wall Time:** `1m 56.01s`
- **Startup:** `5.63s` | **Configuring Projects:** `4.07s` | **Settings/buildSrc:** `1.38s`
- **Top Task Bottlenecks:**
  - `:app:lintAnalyzeDebug`: `82.46s` (45% of task time)
  - `:app:lintAnalyzeDebugUnitTest`: `34.62s` (19%)
  - `:app:testDebugUnitTest`: `30.72s` (17%, incl. `8.81s` Robolectric first-boot cost)
  - `:app:compileDebugKotlin`: `11.59s`
  - `:app:kspDebugKotlin`: `5.46s`
  - `:app:compileDebugUnitTestKotlin`: `4.35s`
  - `:app:dexBuilderDebug`: `3.56s`
  - `:app:packageDebug`: `1.68s`

## Key Finding
Lint analysis (`117.1s`) accounts for **64%** of cumulative task time, whereas unit test assertions run in `~22–26s`. Test coverage is preserved without deletion.
