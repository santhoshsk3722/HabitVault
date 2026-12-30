# HabitVault — Automatic Update Notification Specification & Verification

## 1. Notification Specification
- **Channel Name:** `HabitVault App Updates` (`CHANNEL_ID = "app_updates"`)
- **Channel Importance:** `NotificationManager.IMPORTANCE_DEFAULT`
- **Title:** `New version available for update!`
- **Body:**
  ```text
  HabitVault v{LATEST_VERSION} is now available.
  Update to get the latest improvements and fixes.
  ```
- **Tap Destination:** Opens `MainActivity` with `UpdateNotificationHelper.EXTRA_OPEN_SETTINGS = true` directly to Settings → **App Updates**.

## 2. Lifecycle & Policy Behavior
1. **Triggers:**
   - Application launch (`HabitVaultApplication.onCreate` → `confirmInstalledVersionOnLaunch()` + `schedulePeriodicCheck()`).
   - Foreground return (`MainActivity.onResume` → `appUpdateManager.checkIfDue(autoDownload = true, showNotification = true)`, 6h throttle).
   - Periodic background check (`UpdateCheckWorker` via WorkManager every 6h on connected network).
2. **Version Comparison:**
   - Compares `SemanticVersion` and deterministic `versionCode` (`major * 1_000_000 + minor * 1_000 + patch`) against installed `versionCode` (rejects drafts, prereleases, untrusted URLs, equal/older versions).
   - A GitHub push to `main` is **not** a release; notifications fire only for published, non-draft, non-prerelease GitHub Releases with a valid APK asset.
3. **Deduplication & Later Policy:**
   - `UpdatePreferencesStore` persists `lastNotifiedTagName`, `dismissedTagName`, and `dismissedAtEpochMillis`.
   - Selecting **Remind later** cancels the active notification and suppresses re-notification for `72` hours (`REMINDER_COOLDOWN_MILLIS`) unless a newer release tag is published or the user triggers a manual check.
4. **Post-Update Cleanup:**
   - `confirmInstalledVersionOnLaunch()` detects when `installedVersion >= pendingTag` **or** `installedVersion >= lastNotifiedTagName`, cancels any leftover update notification, and clears prompt/download state.
5. **Network & Permission Resilience:**
   - Network/rate-limit errors never emit false update notifications; transient failures schedule a connectivity-constrained retry.
   - If `POST_NOTIFICATIONS` is denied, `showUpdateAvailableNotification` returns `false` safely while keeping `AppUpdateState.status == UPDATE_AVAILABLE` visible in Settings.
   - Android background execution limits (Doze, Samsung One UI battery optimization) mean background checks are best-effort rather than instant on tag push.

## 3. Automated Test Coverage (`AppUpdateManagerTest.kt`)
- `notificationHelperUsesExactChannelTitleBodyAndRespectsPermission`
- `laterDismissalRespectsCooldownVersionCodeGuardAndSuccessfulUpgradeClearsNotification`
- `preventsDuplicateSimultaneousChecksAndRespectsDismissalUntilManualOrNewTag`
- `autoDownloadsNewReleaseSkipsDismissedAndPreventsDuplicateDownloads`
- `offlineTransientCheckSchedulesConnectivityRetryAndReadyNotificationFiresWhenUndismissed`

## 4. Physical Samsung Galaxy S24 Validation Checklist (`NOT_RUN`)
| ID | Physical S24 Check | Expected Result | Status |
| :--- | :--- | :--- | :---: |
| UPD-S24-01 | New update notification delivery | Channel `HabitVault App Updates` (DEFAULT) delivers `"New version available for update!"` for newer release only. | NOT_RUN |
| UPD-S24-02 | Notification tap navigation | Tapping notification opens Settings → App Updates showing installed version, available version, release notes, Download, and Later. | NOT_RUN |
| UPD-S24-03 | APK download & verification | Download completes, SHA-256 + signing cert `aeda0734...` verify before installer handoff. | NOT_RUN |
| UPD-S24-04 | Android package installer handoff | System package installer prompts user for explicit approval (no silent install). | NOT_RUN |
| UPD-S24-05 | Notification cancellation after update | Launching updated app clears previous update notification and never re-notifies for the installed version. | NOT_RUN |
