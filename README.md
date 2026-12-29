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
