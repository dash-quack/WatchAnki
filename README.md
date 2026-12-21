# WatchAnki

A native Wear OS Anki flashcard client built with Jetpack Compose for Wear OS, featuring one-handed pinch and wrist-turn gesture controls, native furigana/media/math rendering, and both standalone Rust-backed sync and AnkiDroid companion sync.

Tested on **Samsung Galaxy Watch 6** (Wear OS 5+, `minSdk 30`).

## Features

- **Hybrid Sync Modes**
  - **Standalone Mode (Default):** Bundles Anki's official Rust backend (`anki-android-backend`) directly on the watch for offline collection storage, native FSRS/SM-2 scheduling, and direct syncing with AnkiWeb or a self-hosted Anki sync server.
  - **AnkiDroid Companion Mode (`:mobile`):** Bridges [AnkiDroid](https://github.com/ankidroid/Anki-Android) on your Android phone over the Wear OS Data Layer (`FlashCardsContract`) so all AnkiWeb syncing goes through the official AnkiDroid client. The companion app also acts as a phone-side sign-in helper for Standalone mode.
- **One-Handed Gesture Controls**
  - Custom IMU sensor-fusion detector (`LINEAR_ACCELERATION` + `GYROSCOPE`) for **Single Pinch**, **Double Pinch**, and **Wrist Turn**, with an on-watch **Calibration & Live Test** screen.
  - Default mapping (fully remappable in Settings):
    - **Front:** `Single Pinch` → Show Answer, `Wrist Turn` → Undo
    - **Back:** `Single Pinch` → Good, `Double Pinch` → Again, `Wrist Turn` → Undo
  - Includes Wear OS 7+ native one-handed gesture hooks and rotary/bezel scroll support.
- **Focused Rating UI**
  - Defaults to 2-button review (**Again** / **Good**) with a Settings toggle (`Remove Hard & Easy`) to switch between 2-button and 4-button (**Again** / **Hard** / **Good** / **Easy**) modes.
- **Native Rich Card Renderer (No WebView)**
  - Native Compose rendering for Japanese Kanji + stacked Furigana (`<ruby><rt>` and `漢字[かんじ]`), embedded images, `[sound:...]` audio playback + TTS, cloze deletions, and lightweight LaTeX-to-Unicode math.
- **Wear OS Tile & Watch Face Complication**
  - ProtoLayout Material 3 **Tile** showing due counts, top decks, and quick Study/Sync actions.
  - **Watch Face Complication** (`SHORT_TEXT`, `LONG_TEXT`, `RANGED_VALUE`, `MONOCHROMATIC_IMAGE`) displaying due card count.

## Project Structure

| Module | Description |
| --- | --- |
| `:wear` | Wear OS application (`minSdk 30`, `targetSdk 35`) — Compose Wear M3 UI, Rust backend integration, IMU gesture engine, Tile, and Complication |
| `:mobile` | Optional Android companion app (`minSdk 26`, `targetSdk 35`) — AnkiDroid `FlashCardsContract` bridge and Standalone watch login helper |
| `:shared` | Shared Kotlin models, Wear Data Layer protocol paths, HTML/Furigana/Cloze/LaTeX card parser, and unit tests |

## Download APKs

Pre-built APKs for both the **Wear OS watch app** (`WatchAnki-wear-*.apk`) and the **Android phone companion app** (`WatchAnki-companion-*.apk`) are published on the [GitHub Releases](https://github.com/dash-quack/WatchAnki/releases/latest) page.

See [SETUP.md](SETUP.md) for wireless ADB sideloading, AnkiWeb/AnkiDroid configuration, and gesture calibration instructions.

## Quick Start

### Requirements
- **JDK 17**
- **Android SDK 36** (`platforms;android-36`, `build-tools;36.0.0`, `platform-tools`)

### Build & Test

```bash
# Run unit tests
./gradlew :shared:testDebugUnitTest :wear:testDebugUnitTest

# Build release APKs (watch + phone companion)
./gradlew :wear:assembleRelease :mobile:assembleRelease

# Build debug APKs (watch + optional phone companion)
./gradlew :wear:assembleDebug :mobile:assembleDebug
```

See [SETUP.md](SETUP.md) for full toolchain setup, wireless ADB sideloading, AnkiWeb/AnkiDroid configuration, and gesture calibration instructions.

## AnkiWeb Terms of Service Notice

- **Standalone Mode** communicates directly with AnkiWeb (or your own self-hosted Anki sync server) using Anki's Rust backend. AnkiWeb's Terms of Service restrict `sync.ankiweb.net` to officially approved clients; use a self-hosted sync server or **AnkiDroid Companion Mode** if you want to stay strictly within AnkiWeb's Terms of Service.
- **AnkiDroid Companion Mode** delegates all AnkiWeb syncing to the official AnkiDroid app on your paired Android phone.

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

## License

This project is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)** — see [LICENSE](LICENSE) for details.

## Acknowledgments

- [Anki](https://apps.ankiweb.net/) and [anki-android-backend](https://github.com/ankidroid/Anki-Android-Backend) for the Rust core backend.
- [AnkiDroid](https://github.com/ankidroid/Anki-Android) for `FlashCardsContract` and open-source Android Anki tooling.
