# Contributing to RoomTape

Thank you for helping improve RoomTape. The project is under active development, and focused bug reports, device testing, and code contributions are valuable.

## Before you start

- Search open and closed [issues](https://github.com/mattswymer/Room-Tape/issues) and pull requests to avoid duplicates.
- For larger changes, open an issue first to discuss the proposed behavior.
- Never include credentials, signing keys, private floor plans, or personal information in a commit.

## Development setup

1. Install Android Studio and a compatible Android SDK.
2. Install JDK 17.
3. Clone the repository and open it in Android Studio.
4. Build and run unit tests:

   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```

   On Windows, use `.gradlew.bat`.

See [README.md](README.md) for local build details.

## Contribution guidelines

- Keep pull requests focused and avoid unrelated refactors.
- Follow the existing Kotlin, Compose, and Gradle Kotlin DSL conventions.
- Keep geometry calculations deterministic and unit-testable.
- Add tests for geometry, calibration thresholds, state transitions, and export behavior when relevant.
- Distinguish AR-estimated dimensions from user-verified dimensions.
- Preserve local-first behavior and avoid adding network requirements without discussion.
- Update documentation when changing workflows, build instructions, or user-visible features.
- Do not commit `.env`, keystores, API credentials, local build output, or project backups.

## Pull requests

A pull request should explain:

- What changed and why.
- How it was tested (commands, test results, and device/model if applicable).
- Any user-facing changes, limitations, or follow-up work.

CI must pass before a change is considered ready. For AR/device behavior, automated tests alone are not sufficient; include physical-device observations where possible.
