# HabitVault v0.38 — Device Compatibility Audit (Samsung Galaxy S24 / Android 14–16)

## 1. Target Platform Configuration
- `compileSdk = 36`, `targetSdk` / `minSdk` preserved unchanged.
- `applicationId = "com.habitvault.app"`.
- Permanent release signing certificate SHA-256: `aeda07345d7de96fbbb99e08cae848c3393d4197fd573b3532b6fcac605481b0`.

## 2. Android & One UI Behavior
- **Exact Alarms (`SCHEDULE_EXACT_ALARM`):** Checked via `AlarmManager.canScheduleExactAlarms()`; falls back safely to `setAndAllowWhileIdle()` on `SecurityException` or denied permission; reschedules on `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`, `BOOT_COMPLETED`, `TIMEZONE_CHANGED`, `TIME_SET`, and `MY_PACKAGE_REPLACED`.
- **Notifications (`POST_NOTIFICATIONS`):** Channel `habit_reminders_v2` uses `IMPORTANCE_HIGH` with `Mark Complete` and `Snooze 10m` actions; in-app completion cancels visible reminder notifications consistently.
- **Smart Transaction Detection:**
  - `NotificationListenerService` requires user-granted Notification Access (and on sideloaded APKs on Android 13+, "Allow restricted settings" in App Info).
  - `RECEIVE_SMS` is optional and runtime-requested; OTP/PIN/failed/promotional messages are filtered out; detected items remain `PENDING` until explicit user confirmation.
- **Process Recreation & Timers:** Active habit timer state persists across process/repository re-instantiation (`AdvancedHabitTrackingTest` PASS).
- **Physical Device Status:** `v0.37.1` baseline was physically validated on Samsung Galaxy S24; `v0.38` post-release physical smoke checks are `NOT_RUN` until the signed `v0.38` APK is installed on device.
