# HabitVault v0.38 — Compose UI Testing Strategy

## 1. Overview
`v0.38` introduces deterministic Jetpack Compose UI tests using the existing Compose BOM (`2025.10.00`) with zero dependency stack upgrades:
- `androidx.compose.ui:ui-test-junit4` (`testImplementation`)
- `androidx.compose.ui:ui-test-manifest` (`debugImplementation`)

Tests execute in `testDebugUnitTest` via `createComposeRule()` + Robolectric (`@Config(sdk = [35])`), requiring no emulator or physical device in CI.

## 2. Covered Flows (`HabitVaultComposeUiTest.kt` — 9/9 PASS)
1. **Home Dashboard (`homeDashboardRendersNavyBentoHeroesHabitsAndTriggersActions`)**: Dark theme Navy Bento hero cards (`DAILY HABITS`, `TOTAL SAVINGS`), habit completion toggle callback, `+ Expense`, `+ Income`, and Money Vault navigation callback.
2. **Habits & Routines (`habitsScreenRendersEmptyStateAndSwitchesToRoutinesTab`)**: Empty state rendering (`No habits yet`) and switching to the `Routines` tab.
3. **Money Vault Transaction Validation (`moneyVaultTransactionDialogValidatesInvalidAmountAndSavesValidExpense`)**: Opens `Add Entry` dialog, rejects empty/invalid input with inline error `"Enter a valid positive amount (up to 2 decimals)."`, and saves valid `450.50` -> `45_050L` minor units.
4. **Pending Confirmation & Ignore (`moneyVaultPendingConfirmationAndSavingsGoalControlsWork`)**: Opens `Confirm` dialog on a pending detected transaction, fires `Confirm & Save`, and fires `Ignore`.
5. **Analytics Tabs (`analyticsTabsSettingsTestCentreEntryAndTestCentreStatusesRender`)**: Switches `Money` (`Spending by Category`) and `Combined` (`Habit-Linked Savings`) tabs.
6. **Settings Entry (`settingsShowsTestCentreAndTestCentreScreenSwitchesTabsAndUpdatesManualStatus`)**: Scrolls to and taps `Test Centre` entry in Settings.
7. **Test Centre Automated Tab (`testCentreScreenRendersStatusesAndManualDeviceChecklistUpdates`)**: Renders `ON-DEVICE DIAGNOSTICS`, `PASS`/`FAIL` metrics, and individual result cards (`A1`, `E2`).
8. **Test Centre Device Validation Tab (`testCentreDeviceValidationTabAllowsManualStatusUpdate`)**: Selects `PASS` chip on `dv_01` and verifies `onUpdateDeviceCheck("dv_01", PASS)` callback.
9. **Recurring Auto-Post Policy (`moneyVaultRecurringScreenCommunicatesAutoPostPolicy`)**: Verifies the explicit auto-post idempotency notice on the Recurring tab.

## 3. Known Limitations
- `app/src/androidTest` on-device Espresso tests were **not** executed because no Android device or emulator was attached (`adb devices` empty).
- Real WindowInsets / hardware keyboard / One UI gesture interactions remain covered by manual Samsung Galaxy S24 validation (`NOT_RUN` for `v0.38` until post-release).
