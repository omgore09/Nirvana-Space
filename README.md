# Nirvana Space

[![Android CI](https://github.com/omgore09/Nirvana-Space/actions/workflows/android-ci.yml/badge.svg)](https://github.com/omgore09/Nirvana-Space/actions/workflows/android-ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-3BE0C4.svg)](LICENSE)

**Nirvana Space** is a native Android headphone companion and audio control hub built from scratch with **Kotlin**, **Jetpack Compose**, and **Material 3** (`com.omgore.nirvanaspace`).

Designed with a dark-first precision aesthetic inspired by Samsung One UI, Nothing OS, and minimalist audio hardware interfaces, Nirvana Space prioritizes **honest Android integrations**, strict privacy, local persistence, and smooth 60–120 Hz performance for Samsung Galaxy S25 and Android 10–17 devices.

---

## Features

- **Home Dashboard**: Real-time Bluetooth connection status, sculpted tilted-earbud radial dial visual with reactive waveform, battery rings (**Left / Headset / Right / Case** — displaying `N/A` whenever unavailable), active audio output route, ANC capability summary, and quick play/pause & mute controls.
- **Live Per-Bud & Case Battery (Google Fast Pair RFCOMM)**: Implements a real `FastPairBatteryProvider` targeting UUID `df21fe2c-2515-4fdb-8886-f12c4d67927c` (`0x03`/`0x03` Battery Updated frames) to read live Left, Right, and Charging Case percentages + charging flags from Fast Pair TWS earbuds (verified live on boAt Nirvana Space).
- **Read-Only Airoha RACE Diagnostics**: Detects vendor UUID `00000000-0000-0000-0099-aabbccddeeff` and offers a strictly read-only RFCOMM probe (`0x1E08 GET_BUILD_VERSION` + `0x2100 [0x0A]`) inside **Device Details** to inspect SoC/SDK build info with zero hardware writes.
- **Bluetooth Device Management**: Paired audio device list, active nearby discovery/scan, bonding request (`createBond()`), A2DP/HFP/LE Audio profile monitoring, `ACTION_BATTERY_LEVEL_CHANGED`, optional BLE GATT Battery Service (`0x180F`/`0x2A19`), and Device Details with capability diagnostics.
- **Audio Control Center**: Real `AudioManager` media volume slider with local drag smoothing, mute/unmute, real active route lookup via `getDevicesForAttributes(USAGE_MEDIA)` on API 33+ (with wired AUX vs Bluetooth priority fallback), and playback controls via `MediaSessionManager` or standard media key events.
- **Active Noise Control & Custom Gestures**: Capability-gated ANC UI (`ANC`, `Ambient`, `Adaptive`, `Off`) and left/right gesture profile configuration backed by DataStore and the pluggable `VendorCapabilityProvider` interface.
- **Voice, Assistant & Real Caller ID Announcements**:
  - Foreground-only Speech-to-Text (`SpeechRecognizer`) with main-thread generation guards and mic status pill.
  - Text-to-Speech (`TextToSpeech`) using `USAGE_ASSISTANCE_ACCESSIBILITY` with audio-focus media ducking and DND respect.
  - Official default digital assistant launch (`ACTION_ASSIST` / `ACTION_VOICE_COMMAND`).
  - **Real incoming caller name & spoken phone number announcements** using Android's official **`CallScreeningService`** (`RoleManager.ROLE_CALL_SCREENING`) — never blocks, silences, or delays calls — with clear digit-by-digit TTS pronunciation and `CallStateMonitor` deduplication.
  - Opt-in per-app notification announcements (`NotificationListenerService`).
- **Connection Automation**: Lightweight ACL `BroadcastReceiver` with timeout/exception guards for optional connection notifications, welcome/disconnect TTS announcements, remembered device tracking, and heads-up quick-open prompts.
- **Settings & Persistence**: Dark (default), Light, and System themes; 4 WCAG-calibrated accent palettes (Mint, Coral, Ice, Mono); Animation intensity (`Normal`, `Reduced`, `Off`); haptic feedback toggle; system shortcuts; version info; and full DataStore reset.

---

## Architecture

MVVM + Repository pattern with clean feature separation:

```text
app/src/main/java/com/omgore/nirvanaspace/
├── core/
│   ├── audio/          # AudioController, TtsAnnouncementEngine, CallStateMonitor, NirvanaCallScreeningService
│   ├── bluetooth/      # BluetoothController, FastPairBatteryProvider, FastPairMessageStream, AirohaRaceProbe, VendorCapabilityProvider
│   ├── common/         # AppContainer, ConnectionAutomationReceiver, DispatchersProvider
│   ├── database/       # PreferencesDataSource (DataStore), SettingsModels
│   ├── design/         # Theme, Color, Type, HeadphoneHeroVisual, BatteryRing, StatusPill, NirvanaCard
│   ├── notifications/  # NirvanaNotificationListenerService, NotificationHelper
│   ├── permissions/    # Version-aware runtime permissions & RoleManager helpers
│   └── voice/          # VoiceAssistantController (STT + default assistant launch)
├── data/repository/    # Repository implementations
├── domain/             # Models, repository interfaces, pure Kotlin use cases
├── feature/            # home, devices, audio, controls, voice, settings
└── navigation/         # NirvanaDestination & NirvanaNavHost
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/BLUETOOTH_INTEGRATION.md](docs/BLUETOOTH_INTEGRATION.md), and [docs/DEVICE_COMPATIBILITY.md](docs/DEVICE_COMPATIBILITY.md).

---

## Requirements & Setup

- **Android Studio**: Latest stable supporting AGP `9.1.1`, Gradle `9.6.0`, Kotlin `2.2.10`
- **JDK**: 17+ (compile target JVM 17)
- **Min SDK**: Android 10 (API 29)
- **Compile / Target SDK**: Android 17 (API 37)

### Local Setup
1. Clone this repository:
   ```bash
   git clone https://github.com/omgore09/Nirvana-Space.git
   ```
2. Open the folder in Android Studio. (`local.properties` is auto-generated; see `local.properties.example` if configuring manually.)
3. **Optional secrets / API keys**: Nirvana Space works **100% offline with zero API keys**. If you add future integrations or CI signing locally, copy `.env.example` to `.env` — `.env` and all keystores are gitignored.

### Build & Test Commands
```bash
# Run JVM unit tests (17 tests)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build R8-shrunk release APK (~2.7 MB)
./gradlew assembleRelease
```

---

## Permissions & System Roles

Permissions and roles are requested **only when you enable the feature requiring them**:

| Permission / Role | Android Version | Purpose |
| --- | --- | --- |
| `BLUETOOTH_CONNECT` | API 31+ | Read paired audio devices, connection states, battery, Fast Pair & RACE RFCOMM |
| `BLUETOOTH_SCAN` | API 31+ | Discover nearby audio devices (`neverForLocation`) |
| `ACCESS_FINE_LOCATION` | API 29–30 | Legacy requirement for Bluetooth discovery |
| `POST_NOTIFICATIONS` | API 33+ | Optional connection/disconnection notifications |
| `RECORD_AUDIO` | All | Foreground-only Speech-to-Text microphone input |
| `READ_PHONE_STATE` | All | Optional incoming call trigger fallback |
| `READ_CONTACTS` | All | Optional contact-name lookup (only when *Caller Name* mode is selected) |
| **Caller ID & Spam Role** (`ROLE_CALL_SCREENING`) | API 29+ | Read real incoming phone number for caller announcements (never blocks calls) |
| **Notification Access** (`NotificationListenerService`) | All | Optional per-app notification announcements & live media track metadata |

---

## Privacy & Security

- `android:allowBackup="false"` and `datastore/.` excluded from cloud backup/device transfer.
- No analytics, cloud sync, or personal data collection.
- See [SECURITY.md](SECURITY.md) for details (including read-only Airoha RACE safety notes).

## Contributing & License

Contributions are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md). Licensed under the [MIT License](LICENSE).
