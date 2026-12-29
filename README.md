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
