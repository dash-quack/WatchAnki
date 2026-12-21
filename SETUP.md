# WatchAnki Setup & Sideloading Guide

This guide covers building, testing, and sideloading **WatchAnki** onto a Wear OS watch (tested on **Samsung Galaxy Watch 6**) and an optional Android companion phone.

---

## 1. Prerequisites

- **JDK 17** (e.g., [Eclipse Temurin 17](https://adoptium.net/))
- **Android SDK** with:
  - `platform-tools` (`adb`)
  - `platforms;android-36`
  - `build-tools;36.0.0`
- **Gradle 8.13** (included via `./gradlew` / `gradlew.bat`)

### Quick Toolchain Setup (Android Studio or CLI)

If you use **Android Studio**, open the project root and let it install the required SDK packages automatically.

If you prefer a **CLI-only setup**:
1. Install OpenJDK 17 and set `JAVA_HOME` to your JDK 17 directory.
2. Install the [Android Command-Line Tools](https://developer.android.com/studio#command-line-tools-only) and install the required SDK packages:
   ```bash
   sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0"
   ```
3. Set `ANDROID_HOME` (or `ANDROID_SDK_ROOT`), or create a git-ignored `local.properties` file in the project root:
   ```properties
   sdk.dir=/path/to/your/Android/Sdk
   ```
   *(On Windows, escape backslashes, e.g. `sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk`.)*

---

## 2. Building & Running Tests

From the project root:

```bash
# Run all unit tests (card/furigana/LaTeX parser + IMU gesture classifier & dispatcher)
./gradlew :shared:testDebugUnitTest :wear:testDebugUnitTest

# Assemble optimized Wear OS release APK (recommended for daily use)
./gradlew :wear:assembleRelease

# Assemble debug APKs (Wear OS + optional Android phone companion)
./gradlew :wear:assembleDebug :mobile:assembleDebug
```

*(On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.)*

Generated APK outputs:
- **Wear OS Watch App (Recommended — R8 minified)**: `wear/build/outputs/apk/release/wear-release.apk`
- **Wear OS Watch App (Debug)**: `wear/build/outputs/apk/debug/wear-debug.apk`
- **Android Phone Companion**: `mobile/build/outputs/apk/debug/mobile-debug.apk`

> **Performance Tip:** Install `wear-release.apk` for daily use. Release builds enable R8 shrinking, resource shrinking, and optimized Compose ART compilation for smoother scrolling, lower RAM usage, and better battery life. By default, the release build is signed with the debug keystore so sideloading and Wear OS Data Layer pairing with `mobile-debug.apk` work out of the box.

---

## 3. Installing on Your Watch & Phone

### 3.1 Enable Wireless Debugging on Wear OS
1. Open **Settings → About watch → Software information**.
2. Tap **Software version** 7 times to enable **Developer options**.
3. Go back to **Settings → Developer options**.
4. Enable **ADB debugging** and **Wireless debugging** (ensure the watch is on the same Wi-Fi network as your computer).
5. Tap **Wireless debugging → Pair new device** to get the pairing `IP:PORT` and 6-digit pairing code.

### 3.2 Pair & Install the Watch APK via `adb`

```bash
# Pair using the IP, pairing port, and 6-digit code shown on the watch
adb pair <WATCH_IP>:<PAIR_PORT> <PAIR_CODE>

# Connect using the main IP:PORT shown on the Wireless debugging screen
adb connect <WATCH_IP>:<CONNECT_PORT>

# Install WatchAnki (use wear-release.apk for daily use)
adb install -r wear/build/outputs/apk/release/wear-release.apk
```

### 3.3 Optional: Install the Android Phone Companion APK

Connect your Android phone via USB (with USB debugging enabled) or wireless debugging, then run:

```bash
adb install -r mobile/build/outputs/apk/debug/mobile-debug.apk
```

> Both `:wear` and `:mobile` share the same `applicationId` (`com.watchanki.app`) so Wear OS Data Layer communication works automatically.

---

## 4. First-Time App Configuration

### Option A: Standalone Mode (Default)
Uses Anki's official Rust backend (`anki-android-backend`) directly on the watch for offline storage, FSRS/SM-2 scheduling, and direct sync with AnkiWeb or a self-hosted Anki sync server.

1. Open **WatchAnki** on your watch and tap **Sign in to AnkiWeb**.
2. Enter your credentials (and optional custom sync server URL) directly on the watch, **or**:
   - Open **WatchAnki Companion** on your Android phone.
   - Enter your credentials under **Standalone Watch Sign-In Helper** and tap **Send to Watch**.
3. The watch signs in and runs an initial collection & media sync.

> **Note:** On first sync, if AnkiWeb requests a full sync, the watch prompts you to choose **Download** (from AnkiWeb) or **Upload** (to AnkiWeb) so your data is never silently overwritten.

### Option B: AnkiDroid Companion Mode
Routes all AnkiWeb syncing through the official [AnkiDroid](https://github.com/ankidroid/Anki-Android) app on your paired phone:

1. On your phone, open **WatchAnki Companion → AnkiDroid Bridge**.
2. Tap **Grant AnkiDroid Permission**.
3. Optionally tap **Pick `collection.media` Folder** so images and audio stream to your watch.
4. Tap **Push Due Cards Now**.
5. On your watch, go to **Settings & Gestures → Sync Mode** and switch to **AnkiDroid Companion**.

---

## 5. Gestures, Rating Buttons & Widgets

### Rating Buttons (Hard & Easy Toggle)
- Defaults to **Again** and **Good** only (`Remove Hard & Easy` is **ON** by default).
- Toggle **Settings → Remove Hard & Easy** OFF to restore the 4-button grid (`Again`, `Hard`, `Good`, `Easy`) and allow mapping `Hard`/`Easy` to gestures.

### One-Handed Gesture Calibration
Default mappings:
- **Card Front**: `Single Pinch` → Show Answer, `Wrist Turn` → Undo
- **Card Back**: `Single Pinch` → Good, `Double Pinch` → Again, `Wrist Turn` → Undo

To tune for your wrist and band fit:
1. Open **WatchAnki → Settings → Calibrate Gestures**.
2. Choose **Left Wrist** or **Right Wrist**.
3. Watch the live **Jerk** and **Roll** meters while performing a pinch, double pinch, and wrist turn.
4. Adjust **Pinch Threshold**, **Double-Pinch Window** (default `380 ms`), and **Wrist Turn Speed** as needed.

### Add Wear OS Tile & Watch Face Complication
- **Tile**: Swipe to the end of your watch's tile carousel → **Add tile (+)** → **WatchAnki Due**.
- **Complication**: Long-press your watch face → **Customize → Complications** → pick **Anki Due Count** (supports `SHORT_TEXT`, `LONG_TEXT`, `RANGED_VALUE`, and `MONOCHROMATIC_IMAGE`).

---

## 6. Troubleshooting

| Issue | Fix |
|---|---|
| `adb: device offline` or connection refused | Toggle **Wireless debugging** off/on on the watch and re-run `adb connect <WATCH_IP>:<CONNECT_PORT>`. |
| Gradle picks up the wrong Java version | Ensure `JAVA_HOME` points to JDK 17 (or set `org.gradle.java.home` in your local `gradle.properties` without committing it). |
| Phone companion says *No watch connected* | Confirm the watch is paired in your wearable companion app and both devices run builds signed with the same keystore and `com.watchanki.app` application ID. |
| False pinch triggers or missed pinches | Open **Settings → Calibrate Gestures** and adjust **Pinch Threshold** in `0.2 m/s²` steps. |
| Battery drain after sideloading | Disable **Wireless debugging** in watch Developer options when finished. |
