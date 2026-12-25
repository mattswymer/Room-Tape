# RoomTape

**RoomTape** is an Android application for quick AR measurements and building editable, multi-level floor plans. It combines camera-based measurement with a conventional 2D plan editor so captured geometry can be reviewed and corrected instead of treated as unquestionable output.

> **Status: active development / testing.** RoomTape is not a survey-grade measurement tool. AR accuracy varies with device support, lighting, tracking quality, surface texture, camera angle, and how carefully points are captured. Verify critical dimensions with a physical measuring tool.

## What it does

- **Quick Measure:** distance, open paths, polygon area/perimeter, height, and box-style measurements.
- **AR point capture:** crosshair capture with a confirmation control and a tap-to-place mode; captured points can be reviewed and adjusted.
- **Calibration checks:** compare AR readings against a known reference. Longer references generally provide a more reliable scale estimate; small references are more sensitive to endpoint placement.
- **Room capture:** capture room corners, ceiling height, and wall openings including doors and open passages.
- **Editable floor plans:** review and refine room geometry in a 2D editor, including wall dimensions and square-up tools.
- **Multi-room and multi-level projects:** join rooms through doorway/opening geometry and organize plans by floor.
- **Export and backup:** per-floor image exports (PNG, JPEG, WebP), multi-page PDF plans, and project backup/import workflows.

Feature availability and behavior can change while the project is under active development. See [the app specification](public/assets/aistudio/RoomTape_AR_measuring_and_floor_plan_app_spec__1__7d89a3d0.md) for the broader product intent.

## Download and install

The simplest way to obtain a test build is from GitHub Actions:

1. Open [Actions](https://github.com/mattswymer/Room-Tape/actions).
2. Select a successful **Android APK** workflow run.
3. In **Artifacts**, download `RoomTape-debug-apk`.
4. Extract the APK and install it on an Android device. Android may ask you to allow installation from the app used to open the file.

Debug APKs are test builds, not Play Store releases. A debug build is signed with a CI-generated debug key; it is not the same signing identity as a production release.

## Requirements

- Android 7.0 (API 24) or newer.
- ARCore-supported Android hardware for AR capture. AR availability is device-dependent; the app declares ARCore as optional.
- A camera and permission to use it for AR measurement.
- For local development: Android Studio with a compatible Android SDK and JDK 17 for the current CI build.

## Build locally

Clone the repository and open it in Android Studio, or build from a shell with the Gradle wrapper.

```bash
git clone https://github.com/mattswymer/Room-Tape.git
cd Room-Tape
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
git clone https://github.com/mattswymer/Room-Tape.git
Set-Location Room-Tape
.gradlew.bat assembleDebug
```

The APK is produced at:

```
app/build/outputs/apk/debug/app-debug.apk
```

### Debug signing

The Android Gradle configuration expects a debug keystore at the repository root named `debug.keystore`. This file is intentionally ignored by Git. For a local build, Android Studio/Gradle may create it automatically depending on the environment; if it is absent, generate a standard debug key:

```bash
keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

The CI workflow creates this key ephemerally for its build. Do not commit signing keys or passwords.

## Tests

Run unit tests:

```bash
./gradlew testDebugUnitTest
```

Run the debug build and unit tests together:

```bash
./gradlew assembleDebug testDebugUnitTest
```

GitHub Actions builds the debug APK, runs the unit tests, and uploads the APK artifact when the build succeeds. A failed signing/build/test step prevents artifact publication.

## Project structure

```
.
├── app/
│   └── src/
│       ├── main/
│       │   ├── java/com/example/roomtape/
│       │   │   ├── core/       # Geometry, models, units, design components
│       │   │   ├── feature/    # Measure, room capture, plan editor, projects, settings
│       │   │   └── export/     # Plan and project export
│       │   └── res/            # Android resources
│       ├── test/               # JVM unit tests
│       └── androidTest/         # Instrumented tests
├── gradle/                     # Wrapper and version catalog
├── .github/
│   ├── workflows/              # Android build and artifact workflow
│   ├── ISSUE_TEMPLATE/          # Issue forms/templates
│   └── PULL_REQUEST_TEMPLATE.md
└── public/assets/               # Product specification and project assets
```

## Technical overview

- Kotlin and Jetpack Compose for the Android UI.
- ARCore for camera-based spatial tracking and AR measurement.
- Room / DataStore for local persistence.
- Gradle Kotlin DSL and a version catalog for dependency/build configuration.
- Geometry and plan-editing logic separated into reusable core functions.

The app is designed around an important distinction: AR produces estimates; the plan editor and explicit user-entered dimensions provide the review and correction workflow.

## Reporting issues

Before opening an issue, check existing [issues](https://github.com/mattswymer/Room-Tape/issues). Include:

- Device model and Android version.
- App build/version or Actions run used to install it.
- Steps to reproduce and expected versus actual behavior.
- For measurement problems: mode, capture method (crosshair or tap), reference length if calibrated, and whether AR tracking was stable.
- Screenshots or a short screen recording when useful. Avoid sharing private floor plans or identifying details.

Use the issue templates for bug reports and feature requests.

## Contributing

Contributions and testing feedback are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request. Keep changes focused, add or update tests for geometry and state behavior, and verify both the debug build and unit tests.

## Security and privacy

Do not publish API keys, Firebase configuration secrets, signing material, private project backups, or personal floor-plan data in issues or pull requests. Report suspected security vulnerabilities privately to the repository owner rather than filing a public issue.

## License

No open-source license has been selected for this repository yet. Until a license is added, the source is provided without an express license to reuse, modify, or distribute it. Please contact the repository owner for permission.
