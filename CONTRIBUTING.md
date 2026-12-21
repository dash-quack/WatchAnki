# Contributing to WatchAnki

Thanks for your interest in contributing to WatchAnki!

## Development Setup

1. Install **JDK 17** and **Android SDK 36** (`platforms;android-36`, `build-tools;36.0.0`, `platform-tools`).
2. Clone the repository and create a local `local.properties` file pointing to your Android SDK (or set `ANDROID_HOME`).
3. Verify everything builds and passes tests:
   ```bash
   ./gradlew :shared:testDebugUnitTest :wear:testDebugUnitTest
   ./gradlew :wear:assembleDebug :mobile:assembleDebug
   ```

## Guidelines

- **Code style:** Follow the official Kotlin code style (`kotlin.code.style=official`).
- **Keep changes focused:** Submit one logical change per pull request.
- **Add tests:** Include unit tests in `:shared` or `:wear` when changing card parsing, gesture classification/dispatching, or review state logic.
- **Do not commit machine-local configs:** Keep `local.properties`, `org.gradle.java.home`, keystores, and build outputs out of commits.
- **License:** By contributing, you agree that your contributions will be licensed under the repository's [AGPL-3.0 License](LICENSE).

## Reporting Issues

- For bugs, include your watch model, Wear OS version, sync mode (Standalone vs. AnkiDroid Companion), and reproduction steps.
- For gesture-detection issues, include your wrist side, band fit, and calibration settings if relevant.
